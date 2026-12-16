package board;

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
        sb.append(b.isAttackersTurn()).append(b.getResult()).append(b.getHash());
        return sb.toString();
    }

    static void fail(String message) {
        System.out.println("ECHEC : " + message);
        System.exit(1);
    }

    static void checkHash(Board b, String where) {
        if (b.getHash() != b.computeHash()) fail("hash incrémental faux " + where);
    }

    public static void main(String[] args) {
        randomGames();
        repetitionRule();
        System.out.println("TOUS LES TESTS OK");
    }

    static void randomGames() {
        Random rnd = new Random(42);
        int[] moves = new int[Board.MAX_MOVES];
        int totalPositions = 0;
        int maxMoves = 0;

        for (int game = 0; game < 500; game++) {
            Board b = new Board();
            checkHash(b, "au départ");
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


                int m = moves[rnd.nextInt(n)];
                Board copy = b.copy();
                if (!snapshot(copy).equals(snapshot(b))) fail("copy() différente de l'original");
                b.make(m);
                copy.make(m);
                if (!snapshot(copy).equals(snapshot(b))) fail("copy() diverge après un coup");

                checkHash(b, "après make (partie " + game + ", coup " + played + ")");
                played++;
                totalPositions++;
            }


            for (int i = played - 1; i >= 0; i--) {
                b.unmake();
                if (!snapshot(b).equals(before.get(i)))
                    fail("unmake ne restaure pas la position (partie " + game + ", coup " + i + ")");
                checkHash(b, "après unmake (partie " + game + ", coup " + i + ")");
            }
        }
        System.out.println("OK  make/unmake + hash + copy : " + totalPositions + " positions, "
                + "maximum de coups dans une position = " + maxMoves);
    }


    static void repetitionRule() {
        Board b = new Board();
        
        int[][] cycle = {
            {3, 0, 2, 0},    
            {3, 5, 2, 5},    
            {2, 0, 3, 0},    
            {2, 5, 3, 5},            };
        long start = b.getHash();
        for (int i = 0; i < 4; i++)
            if (!b.move(cycle[i][0], cycle[i][1], cycle[i][2], cycle[i][3])) fail("coup du cycle refusé");
        if (b.getHash() != start) fail("la position aurait dû se reproduire");
        if (b.getResult() != Board.Result.ONGOING) fail("une seule répétition ne doit pas finir la partie");
        for (int i = 0; i < 4; i++) {
            if (b.getResult() != Board.Result.ONGOING) fail("la partie s'arrête trop tôt (coup " + i + ")");
            if (!b.move(cycle[i][0], cycle[i][1], cycle[i][2], cycle[i][3])) fail("coup du cycle refusé");
        }
        if (b.getResult() != Board.Result.ATTACKERS_WIN) fail("la 3e répétition doit faire perdre les défenseurs");
        System.out.println("OK  répétition : 3e fois = victoire des attaquants");

        // même chose avec make/unmake : l'historique doit se défaire proprement
        Board c = new Board();
        int[] moves = new int[Board.MAX_MOVES];
        for (int i = 0; i < 8; i++) c.make(Board.encode(cycle[i % 4][0], cycle[i % 4][1], cycle[i % 4][2], cycle[i % 4][3]));
        if (c.getResult() != Board.Result.ATTACKERS_WIN) fail("répétition non détectée avec make()");
        c.unmake();
        if (c.getResult() != Board.Result.ONGOING) fail("unmake n'a pas annulé la fin de partie par répétition");
        c.make(Board.encode(cycle[3][0], cycle[3][1], cycle[3][2], cycle[3][3]));
        if (c.getResult() != Board.Result.ATTACKERS_WIN) fail("répétition non redétectée après unmake puis make");
        if (c.generateMoves(moves) != 0) fail("aucun coup ne doit être généré après la fin de partie");
        System.out.println("OK  répétition avec make/unmake");
    }
}
