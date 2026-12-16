package ai;

import board.Board;



public final class AlphaBetaBot implements Bot {

    private static final int INF = 10_000_000;
    private static final int MATE_BOUND = Evaluator.MATE - 1000;   
    private static final int MAX_DEPTH = 60;

    private static final int BACKTRACK_PENALTY = 1500;

    private static final int SQUARES = Board.SIZE * Board.SIZE;

    private static final int FLAG_EXACT = 0, FLAG_LOWER = 1, FLAG_UPPER = 2;

    private final Evaluator eval;
    private final long timeMs;
    private final int fixedDepth;     

    private final int ttMask;
    private final long[] ttKeys;
    private final long[] ttData;

    private final int[][] moveStack  = new int[MAX_DEPTH + 2][Board.MAX_MOVES];
    private final int[][] scoreStack = new int[MAX_DEPTH + 2][Board.MAX_MOVES];
    private final int[][] killers    = new int[MAX_DEPTH + 2][2];
    private final int[][] history    = new int[SQUARES][SQUARES];
    private final int[] rootMoves    = new int[Board.MAX_MOVES];

    // état de la recherche en cours
    private Board b;
    private long deadline;
    private boolean timed;
    private boolean stop;
    private long nodes;
    private int rootBest;

    private int lastDepth, lastScore;
    private long lastNodes, lastMs;

    public AlphaBetaBot(long timeMs) {
        this(new Evaluator(), timeMs, 0, 20);
    }

    public static AlphaBetaBot timed(long timeMs, int[] weights, int ttBits) {
        return new AlphaBetaBot(new Evaluator(weights), timeMs, 0, ttBits);
    }

    public static AlphaBetaBot fixedDepth(int depth, int[] weights, int ttBits) {
        return new AlphaBetaBot(new Evaluator(weights), 0, depth, ttBits);
    }

    private AlphaBetaBot(Evaluator eval, long timeMs, int fixedDepth, int ttBits) {
        this.eval = eval;
        this.timeMs = timeMs;
        this.fixedDepth = fixedDepth;
        int size = 1 << ttBits;
        this.ttMask = size - 1;
        this.ttKeys = new long[size];
        this.ttData = new long[size];
    }

    public int lastDepth()  { return lastDepth; }
    public int lastScore()  { return lastScore; }
    public long lastNodes() { return lastNodes; }
    public long lastMs()    { return lastMs; }

    @Override
    public int chooseMove(Board board) {
        long t0 = System.nanoTime();
        b = board.copy();                      

        int n = b.generateMoves(rootMoves);
        if (n == 0) return 0;
        if (n == 1) { lastDepth = 0; lastScore = 0; lastNodes = 0; lastMs = 0; return rootMoves[0]; }

        for (int i = 0; i < killers.length; i++) { killers[i][0] = 0; killers[i][1] = 0; }
        for (int i = 0; i < SQUARES; i++) java.util.Arrays.fill(history[i], 0);

        stop = false;
        nodes = 0;
        timed = fixedDepth <= 0;
        deadline = t0 + timeMs * 1_000_000L;

        int best = rootMoves[0];
        lastDepth = 0;
        lastScore = 0;
        int maxDepth = timed ? MAX_DEPTH : fixedDepth;

        for (int depth = 1; depth <= maxDepth; depth++) {
            rootBest = 0;
            int score = search(depth, -INF, INF, 0);
            if (stop) break;                    
            if (rootBest != 0) best = rootBest;
            lastDepth = depth;
            lastScore = score;
            if (Math.abs(score) >= MATE_BOUND) break;
            if (timed && System.nanoTime() - t0 > timeMs * 500_000L) break;
        }

        lastNodes = nodes;
        lastMs = (System.nanoTime() - t0) / 1_000_000L;
        return best;
    }

    private int search(int depth, int alpha, int beta, int ply) {
        if ((++nodes & 1023) == 0 && timed && System.nanoTime() > deadline) stop = true;
        if (stop) return 0;

        if (depth <= 0) return eval.evaluate(b, ply);

        long key = b.getHash();
        int slot = (int) (key & ttMask);
        int ttMove = 0;
        if (ttKeys[slot] == key) {
            long d = ttData[slot];
            ttMove = (int) (d >>> 48) & 0xFFFF;
            int tdepth = (int) ((d >>> 32) & 0xFF);
            int flag = (int) ((d >>> 40) & 0x3);
            if (ply > 0 && tdepth >= depth) {
                int s = fromTT((int) d, ply);
                if (flag == FLAG_EXACT) return s;
                if (flag == FLAG_LOWER && s >= beta) return s;
                if (flag == FLAG_UPPER && s <= alpha) return s;
            }
        }

        int[] moves = moveStack[ply];
        int[] sc = scoreStack[ply];
        int n = b.generateMoves(moves);
        for (int i = 0; i < n; i++) sc[i] = orderScore(moves[i], ttMove, ply);

        boolean moverIsAttacker = b.isAttackersTurn();
        int origAlpha = alpha;
        int bestScore = -INF;
        int bestMove = 0;

        for (int i = 0; i < n; i++) {
            int bi = i;
            for (int j = i + 1; j < n; j++) if (sc[j] > sc[bi]) bi = j;
            int m = moves[bi];
            moves[bi] = moves[i]; moves[i] = m;
            sc[bi] = sc[i];       sc[i] = 0;

            int penalty = ply == 0 && undoesRecentMove(m) ? BACKTRACK_PENALTY : 0;
            b.make(m);
            int score;
            Board.Result res = b.getResult();
            if (res != Board.Result.ONGOING) {
                // partie finie par ce coup : victoire pour celui qui vient de jouer, ou défaite
                boolean attackersWin = res == Board.Result.ATTACKERS_WIN;
                score = (attackersWin == moverIsAttacker) ? Evaluator.MATE - ply - 1
                                                          : -(Evaluator.MATE - ply - 1);
            } else {
                score = -search(depth - 1, -(beta + penalty), -(alpha + penalty), ply + 1);
                if (Math.abs(score) < MATE_BOUND) score -= penalty;   // jamais sur une victoire ou une défaite
            }
            b.unmake();
            if (stop) return 0;

            if (score > bestScore) {
                bestScore = score;
                bestMove = m;
                if (ply == 0) rootBest = m;
                if (score > alpha) {
                    alpha = score;
                    if (alpha >= beta) {                 // coupure : l'adversaire n'autorisera jamais cette position
                        if (m != killers[ply][0]) { killers[ply][1] = killers[ply][0]; killers[ply][0] = m; }
                        int h = history[m & 0xFF][(m >> 8) & 0xFF] + depth * depth;
                        history[m & 0xFF][(m >> 8) & 0xFF] = Math.min(h, 500_000);
                        break;
                    }
                }
            }
        }

        
        int flag = bestScore >= beta ? FLAG_LOWER : (bestScore > origAlpha ? FLAG_EXACT : FLAG_UPPER);
        ttKeys[slot] = key;
        ttData[slot] = (toTT(bestScore, ply) & 0xFFFFFFFFL)
                     | ((long) (ply == 0 ? 0 : depth) << 32)
                     | ((long) flag << 40)
                     | ((long) bestMove << 48);
        return bestScore;
    }

    private boolean undoesRecentMove(int m) {
        int reverse = ((m & 0xFF) << 8) | ((m >> 8) & 0xFF);
        for (int n = 2; n <= 8; n += 2)
            if (b.playedMove(n) == reverse) return true;    
        return false;
    }

    private int orderScore(int m, int ttMove, int ply) {
        if (m == ttMove) return 1 << 30;
        int from = m & 0xFF, to = (m >> 8) & 0xFF;
        char piece = b.get(from / Board.SIZE, from % Board.SIZE);
        if (piece == Board.KING) {
            if (Board.isCorner(to / Board.SIZE, to % Board.SIZE)) return 1 << 29;   
            return history[from][to] + 2000;                                       
        }
        int s = history[from][to];
        if (m == killers[ply][0]) s += 1 << 20;
        else if (m == killers[ply][1]) s += (1 << 20) - 1;
        return s;
    }

    private static int toTT(int s, int ply) {
        if (s >= MATE_BOUND) return s + ply;
        if (s <= -MATE_BOUND) return s - ply;
        return s;
    }

    private static int fromTT(int s, int ply) {
        if (s >= MATE_BOUND) return s - ply;
        if (s <= -MATE_BOUND) return s + ply;
        return s;
    }
}
