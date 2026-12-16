package ai;

import board.Board;


public final class Evaluator {

    public static final int MATE = 1_000_000;

    public static final int W_DEF    = 0;  
    public static final int W_ATT    = 1;  
    public static final int W_KDIST  = 2;  
    public static final int W_KMOB   = 3;  
    public static final int W_THREAT = 4;  
    public static final int W_KADJ   = 5; 
    public static final int W_GUARD  = 6;  
    public static final int W_EDGE   = 7;  
    public static final int NB_WEIGHTS = 8;

    public static final String[] NAMES = {
        "defenseur", "attaquant", "distance_roi_coin", "mobilite_roi",
        "menace_coin", "attaquants_autour_roi", "garde_des_coins", "roi_au_bord"
    };

    
    public static final int[] DEFAULT = { 3000, 43659, 11, 269, 1961, 639, 615, 277 };

    
    public static final int[] HAND_WRITTEN = { 3000, 1000, 120, 60, 4000, 600, 250, 300 };

    private static final boolean[] GUARD = new boolean[Board.SIZE * Board.SIZE];
    static {
        int last = Board.SIZE - 1;
        int[][] corners = { {0, 0}, {0, last}, {last, 0}, {last, last} };
        for (int[] k : corners) {
            int dr = k[0] == 0 ? 1 : -1;
            int dc = k[1] == 0 ? 1 : -1;
            GUARD[k[0] * Board.SIZE + (k[1] + 2 * dc)] = true;
            GUARD[(k[0] + dr) * Board.SIZE + (k[1] + dc)] = true;
            GUARD[(k[0] + 2 * dr) * Board.SIZE + k[1]] = true;
        }
    }

    private static final int[] DR = {-1, 1, 0, 0};
    private static final int[] DC = {0, 0, -1, 1};

    private final int[] w;

    public Evaluator() { this(DEFAULT); }

    public Evaluator(int[] weights) { this.w = weights.clone(); }

    public int[] weights() { return w.clone(); }

    
    public int evaluate(Board b, int ply) {
        final int S = Board.SIZE;
        int att = 0, def = 0, guard = 0;
        int kr = -1, kc = -1;

        for (int r = 0; r < S; r++) {
            for (int c = 0; c < S; c++) {
                char p = b.get(r, c);
                if (p == Board.EMPTY) continue;
                if (p == Board.ATTACKER) {
                    att++;
                    if (GUARD[r * S + c]) guard++;
                } else if (p == Board.DEFENDER) {
                    def++;
                } else {
                    kr = r; kc = c;
                }
            }
        }

        int score = w[W_DEF] * def - w[W_ATT] * att - w[W_GUARD] * guard;

        if (kr >= 0) {
            int last = S - 1;
            int dist = Math.min(
                Math.min(kr + kc, kr + (last - kc)),
                Math.min((last - kr) + kc, (last - kr) + (last - kc)));

            int mobility = 0, threats = 0, adjacent = 0;
            for (int d = 0; d < 4; d++) {
                int nr = kr + DR[d], nc = kc + DC[d];

                if (Board.inBounds(nr, nc)) {
                    char q = b.get(nr, nc);
                    if (q == Board.ATTACKER || (q == Board.EMPTY && Board.isThrone(nr, nc))) adjacent++;
                }
                while (Board.inBounds(nr, nc) && b.get(nr, nc) == Board.EMPTY) {
                    mobility++;
                    if (Board.isCorner(nr, nc)) threats++;
                    nr += DR[d]; nc += DC[d];
                }
            }

            if (threats > 0 && !b.isAttackersTurn()) return Evaluator.MATE - ply - 1;

            boolean onEdge = kr == 0 || kc == 0 || kr == last || kc == last;
            score += -w[W_KDIST] * dist
                   + w[W_KMOB] * mobility
                   + w[W_THREAT] * (threats >= 2 ? 6 : threats)   
                   - w[W_KADJ] * adjacent
                   + (onEdge ? w[W_EDGE] : 0);
        }

        final int limit = MATE - 2000;
        if (score > limit) score = limit;
        if (score < -limit) score = -limit;

        return b.isAttackersTurn() ? -score : score;
    }
}
