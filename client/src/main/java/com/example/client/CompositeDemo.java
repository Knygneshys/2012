package com.example.client;

import javax.swing.*;
import java.awt.Graphics;

public class CompositeDemo {

    public static void main(String[] args) {

        RenderCollection scene = new RenderCollection();
        RenderCollection bombGroup = new RenderCollection();

        Renderable bomb1 = new BombRenderer(1, 1);
        Renderable bomb2 = new BombRenderer(3, 1);
        Renderable bomb3 = new BombRenderer(3, 3);

        bombGroup.add(bomb2);
        bombGroup.add(bomb3);

        scene.add(bomb1);
        scene.add(bombGroup);

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Composite Demo");

            JPanel panel = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);

                    scene.draw(g);
                }
            };

            frame.add(panel);
            frame.setSize(300, 300);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}