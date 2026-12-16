package main;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;


public class MakeUnmakeCheck {

    
    static String snapshot(Board b) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < Board.SIZE; r++)
            for (int c = 0; c < Board.SIZE; c++)
                sb.append(b.get(r, c));
        sb.append(b.isAttackersTurn()).append(b.getResult());
        return sb.toString();
    }

    static void fail(String message) {
        System.out.println("ECHEC : " + message);
        System.exit(1);
    }

    public static void main(String[] args) {
        Random rnd = new Random(42);
        int[] moves = new int[Board.MAX_MOVES];
        int totalPositions = 0;
        int maxMoves = 0;

        for (int game = 0; game < 500; game++) {
            Board b = new Board();
            List<String> before = new ArrayList<>();
            int played = 0;

            while (b.getResult() == Board.Result.ONGOING && played < 300) {
                int n = b.generateMoves(moves);
                if (n == 0) fail("partie en cours mais aucun coup généré");
                maxMoves = Math.max(maxMoves, n);

                
                Set<Integer> expected = new HashSet<>();
                for (int r = 0; r < Board.SIZE; r++)
                    for (int c = 0; c < Board.SIZE; c++)
                        for (int[] t : b.legalMovesFrom(r, c))
                            expected.add(Board.encode(r, c, t[0], t[1]));
                Set<Integer> generated = new HashSet<>();
                for (int i = 0; i < n; i++) generated.add(moves[i]);
                if (!expected.equals(generated) || generated.size() != n)
                    fail("generateMoves différent de legalMovesFrom (partie " + game + ", coup " + played + ")");

                before.add(snapshot(b));
                b.make(moves[rnd.nextInt(n)]);
                played++;
                totalPositions++;
            }

            
            for (int i = played - 1; i >= 0; i--) {
                b.unmake();
                if (!snapshot(b).equals(before.get(i)))
                    fail("unmake ne restaure pas la position (partie " + game + ", coup " + i + ")");
            }
        }
        System.out.println("OK : " + totalPositions + " positions testées, "
                + "maximum de coups dans une position = " + maxMoves);
    }
}