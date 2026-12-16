package ui;

import javax.swing.*;
import java.awt.*;
import main.Main;
import board.BG_Board;

public class GamePanel extends JPanel {

    public GamePanel(Main window, String mode) {
        setLayout(new BorderLayout());

        BG_Board bg = new BG_Board(mode);       

        JButton retour = new JButton("← Menu");
        retour.addActionListener(e -> window.showScreen("menu"));

        JButton rejouer = new JButton("Rejouer");
        rejouer.addActionListener(e -> bg.restart());

        JPanel barre = new JPanel(new FlowLayout(FlowLayout.LEFT));
        barre.add(retour);
        barre.add(rejouer);

        if (bg.isVsBot()) {
            JButton camp = new JButton("Changer de camp");
            camp.addActionListener(e -> bg.swapSides());
            barre.add(camp);
        }
        add(barre, BorderLayout.NORTH);

        add(bg.getBoard(), BorderLayout.CENTER);
    }
}
