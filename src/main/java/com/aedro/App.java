package com.aedro;

import javax.swing.*;

public class App {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame ventana = new JFrame("Cubo Rubik");
            ventana.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            ventana.add(new PanelCubo());
            ventana.setSize(1000, 700);
            ventana.setLocationRelativeTo(null);
            ventana.setVisible(true);
        });
    }
}
