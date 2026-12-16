package board;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;


public class Board {

    public static final int SIZE = 11;
    public static final int CENTER = SIZE / 2;
    public static final char EMPTY = '.', ATTACKER = 'a', DEFENDER = 'D', KING = 'K';

    public enum Result { ONGOING, ATTACKERS_WIN, DEFENDERS_WIN }

    private static final int[] DR = {-1, 1, 0, 0};
    private static final int[] DC = {0, 0, -1, 1};

    public static final int MAX_MOVES = 512;

    private static final int MAX_PLY = 1024;

    
    private static final int MAX_HIST = 16384;
    private static final long[][] Z = new long[SIZE * SIZE][3];
    private static final long Z_TURN;

    static {
        Random rnd = new Random(12345);        
        for (int sq = 0; sq < SIZE * SIZE; sq++)
            for (int t = 0; t < 3; t++)
                Z[sq][t] = rnd.nextLong();
        Z_TURN = rnd.nextLong();
    }

    private static int typeIndex(char p) {
        return p == ATTACKER ? 0 : (p == DEFENDER ? 1 : 2);   
    }

    private final char[][] grid = new char[SIZE][SIZE];
    private boolean attackersTurn = true;
    private Result result = Result.ONGOING;
    private long hash;


    private int ply = 0;                                       
    private final int[] undoMove = new int[MAX_PLY];           
    private final int[][] undoCaptured = new int[MAX_PLY][4];  
    private final int[] undoCount = new int[MAX_PLY];          
    private final boolean[] undoTurn = new boolean[MAX_PLY];   
    private final Result[] undoResult = new Result[MAX_PLY];   
    private final long[] undoHash = new long[MAX_PLY];         
    private final int[] undoRepStart = new int[MAX_PLY];       

   
    private final long[] hist = new long[MAX_HIST];
    private int histCount = 0;
    private int repStart = 0;

    private final int[] played = new int[MAX_HIST];
    private int playedCount = 0;

    public Board() {
        this(new String[] {
            "...aaaaa...",
            ".....a.....",
            "...........",
            "a....D....a",
            "a...DDD...a",
            "aa.DDKDD.aa",
            "a...DDD...a",
            "a....D....a",
            "...........",
            ".....a.....",
            "...aaaaa..."
        }, true);
    }


    public Board(String[] rows, boolean attackersTurn) {
        for (int r = 0; r < SIZE; r++) grid[r] = rows[r].toCharArray();
        this.attackersTurn = attackersTurn;
        hash = computeHash();
        hist[0] = hash;
        histCount = 1;
        repStart = 0;
    }

    private Board(Board o) {
        for (int r = 0; r < SIZE; r++) grid[r] = o.grid[r].clone();
        attackersTurn = o.attackersTurn;
        result = o.result;
        hash = o.hash;
        System.arraycopy(o.hist, 0, hist, 0, Math.min(o.histCount, MAX_HIST));
        histCount = o.histCount;
        repStart = o.repStart;
        System.arraycopy(o.played, 0, played, 0, o.playedCount);
        playedCount = o.playedCount;
    }

   
    public Board copy() {
        return new Board(this);
    }

    public int playedMove(int n) { return n <= playedCount ? played[playedCount - n] : 0; }

    public char get(int r, int c)          { return grid[r][c]; }
    public boolean isAttackersTurn()       { return attackersTurn; }
    public Result getResult()              { return result; }
    public long getHash()                  { return hash; }

    long computeHash() {
        long h = 0;
        for (int r = 0; r < SIZE; r++)
            for (int c = 0; c < SIZE; c++)
                if (grid[r][c] != EMPTY) h ^= Z[r * SIZE + c][typeIndex(grid[r][c])];
        if (attackersTurn) h ^= Z_TURN;
        return h;
    }

    public static boolean inBounds(int r, int c) { return r >= 0 && r < SIZE && c >= 0 && c < SIZE; }
    public static boolean isCorner(int r, int c) {
        return (r == 0 || r == SIZE - 1) && (c == 0 || c == SIZE - 1);
    }
    public static boolean isThrone(int r, int c)     { return r == CENTER && c == CENTER; }
    public static boolean isRestricted(int r, int c) { return isCorner(r, c) || isThrone(r, c); }

    private static boolean isAttacker(char p) { return p == ATTACKER; }
    private static boolean sameSide(char a, char b) { return isAttacker(a) == isAttacker(b); }

    public boolean isCurrentPlayersPiece(int r, int c) {
        char p = grid[r][c];
        if (p == EMPTY) return false;
        return attackersTurn == isAttacker(p);
    }

    public static int encode(int fr, int fc, int tr, int tc) {
        return (fr * SIZE + fc) | ((tr * SIZE + tc) << 8);
    }
    public static int fromRow(int m) { return (m & 0xFF) / SIZE; }
    public static int fromCol(int m) { return (m & 0xFF) % SIZE; }
    public static int toRow(int m)   { return ((m >> 8) & 0xFF) / SIZE; }
    public static int toCol(int m)   { return ((m >> 8) & 0xFF) % SIZE; }

    public int generateMoves(int[] out) {
        if (result != Result.ONGOING) return 0;
        int n = 0;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (!isCurrentPlayersPiece(r, c)) continue;
                char piece = grid[r][c];
                for (int d = 0; d < 4; d++) {
                    int nr = r + DR[d], nc = c + DC[d];
                    while (inBounds(nr, nc) && grid[nr][nc] == EMPTY) {
                        if (!isRestricted(nr, nc) || piece == KING) out[n++] = encode(r, c, nr, nc);
                        nr += DR[d]; nc += DC[d];
                    }
                }
            }
        }
        return n;
    }

    public void make(int m) {
        int fr = fromRow(m), fc = fromCol(m), tr = toRow(m), tc = toCol(m);
        char piece = grid[fr][fc];

        undoMove[ply] = m;
        undoTurn[ply] = attackersTurn;
        undoResult[ply] = result;
        undoHash[ply] = hash;
        undoRepStart[ply] = repStart;

        int t = typeIndex(piece);
        grid[fr][fc] = EMPTY;
        grid[tr][tc] = piece;
        hash ^= Z[fr * SIZE + fc][t] ^ Z[tr * SIZE + tc][t];

        int captured = applyCaptures(tr, tc, undoCaptured[ply]);
        undoCount[ply] = captured;
        for (int i = 0; i < captured; i++) {
            int rec = undoCaptured[ply][i];
            hash ^= Z[rec & 0xFF][typeIndex((char) (rec >> 8))];
        }
        ply++;

        int idx = histCount;               
        if (captured > 0) repStart = idx;  

        if (piece == KING && isCorner(tr, tc)) {
            result = Result.DEFENDERS_WIN;
        } else if (isAttacker(piece) && kingCaptured()) {
            result = Result.ATTACKERS_WIN;
        } else {
            attackersTurn = !attackersTurn;
            hash ^= Z_TURN;
            if (!hasLegalMove(attackersTurn))
                result = attackersTurn ? Result.DEFENDERS_WIN : Result.ATTACKERS_WIN;
        }

        if (idx < MAX_HIST) hist[idx] = hash;
        histCount++;
        if (result == Result.ONGOING) {
            int seen = 0;
            for (int i = idx - 2; i >= repStart; i -= 2)
                if (i < MAX_HIST && hist[i] == hash) seen++;
            if (seen >= 2) result = Result.ATTACKERS_WIN;   
        }
    }

    public void unmake() {
        ply--;
        int m = undoMove[ply];
        int fr = fromRow(m), fc = fromCol(m), tr = toRow(m), tc = toCol(m);

        char piece = grid[tr][tc];
        grid[tr][tc] = EMPTY;
        grid[fr][fc] = piece;

        for (int i = 0; i < undoCount[ply]; i++) {
            int rec = undoCaptured[ply][i];
            int square = rec & 0xFF;
            grid[square / SIZE][square % SIZE] = (char) (rec >> 8);
        }

        attackersTurn = undoTurn[ply];
        result = undoResult[ply];
        hash = undoHash[ply];          
        repStart = undoRepStart[ply];
        histCount--;
    }

    public List<int[]> legalMovesFrom(int r, int c) {
        List<int[]> moves = new ArrayList<>();
        if (result != Result.ONGOING || !inBounds(r, c) || !isCurrentPlayersPiece(r, c)) return moves;
        char piece = grid[r][c];
        for (int d = 0; d < 4; d++) {
            int nr = r + DR[d], nc = c + DC[d];
            while (inBounds(nr, nc) && grid[nr][nc] == EMPTY) {
                if (!isRestricted(nr, nc) || piece == KING) moves.add(new int[] {nr, nc});
                nr += DR[d]; nc += DC[d];
            }
        }
        return moves;
    }

    public boolean isLegalMove(int fr, int fc, int tr, int tc) {
        for (int[] m : legalMovesFrom(fr, fc))
            if (m[0] == tr && m[1] == tc) return true;
        return false;
    }

    public boolean move(int fr, int fc, int tr, int tc) {
        if (!isLegalMove(fr, fc, tr, tc)) return false;
        make(encode(fr, fc, tr, tc));
        if (playedCount < MAX_HIST) played[playedCount++] = encode(fr, fc, tr, tc);
        ply--;  
        return true;
    }

    private boolean hasLegalMove(boolean attackers) {
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                char p = grid[r][c];
                if (p == EMPTY || isAttacker(p) != attackers) continue;
                for (int d = 0; d < 4; d++) {
                    int nr = r + DR[d], nc = c + DC[d];
                    while (inBounds(nr, nc) && grid[nr][nc] == EMPTY) {
                        if (!isRestricted(nr, nc) || p == KING) return true;
                        nr += DR[d]; nc += DC[d];
                    }
                }
            }
        }
        return false;
    }

    private int applyCaptures(int r, int c, int[] rec) {
        char mover = grid[r][c];
        int n = 0;
        for (int d = 0; d < 4; d++) {
            int vr = r + DR[d], vc = c + DC[d];
            int br = vr + DR[d], bc = vc + DC[d];
            if (!inBounds(vr, vc) || !inBounds(br, bc)) continue;
            char victim = grid[vr][vc];
            if (victim == EMPTY || victim == KING || sameSide(victim, mover)) continue;
            if (isHostileTo(victim, br, bc)) rec[n++] = (vr * SIZE + vc) | (victim << 8);
        }
        for (int i = 0; i < n; i++) {
            int square = rec[i] & 0xFF;
            grid[square / SIZE][square % SIZE] = EMPTY;
        }
        return n;
    }


    private boolean isHostileTo(char victim, int r, int c) {
        if (isCorner(r, c)) return true;
        char p = grid[r][c];
        if (isThrone(r, c) && p == EMPTY) return true;
        return p != EMPTY && !sameSide(p, victim);
    }


    private boolean kingCaptured() {
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (grid[r][c] != KING) continue;
                if (r == 0 || c == 0 || r == SIZE - 1 || c == SIZE - 1) return false;
                for (int d = 0; d < 4; d++) {
                    int nr = r + DR[d], nc = c + DC[d];
                    boolean hostile = grid[nr][nc] == ATTACKER
                                   || (isThrone(nr, nc) && grid[nr][nc] == EMPTY);
                    if (!hostile) return false;
                }
                return true;
            }
        }
        return false;
    }
}
