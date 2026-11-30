package com.example.client;
import java.awt.Color;
import java.awt.Graphics;

public class DecorationRenderer implements Renderable {
    private final Decoration decoration;
    public DecorationRenderer(Decoration decoration){
        this.decoration = decoration;
    }
    @Override
    public void draw(Graphics g){
        int tileSize = MapPanel.TILE_SIZE;

        int x = decoration.getX() * tileSize;
        int y = decoration.getY() * tileSize;
        DecorationStyle style = decoration.getStyle();
        if (style.getName().equals("BARREL")) {
            // Barrel body
            g.setColor(style.getColor());
            g.fillRect(x + 10, y + 7, 20, 26);

            // Metal bands
            g.setColor(Color.DARK_GRAY);
            g.fillRect(x + 10, y + 11, 20, 4);
            g.fillRect(x + 10, y + 25, 20, 4);

            // Outline
            g.setColor(Color.BLACK);
            g.drawRect(x + 10, y + 7, 20, 26);

        } else if (style.getName().equals("CACTUS")) {
            g.setColor(style.getColor());
            g.fillRoundRect(x + 16, y + 6, 8, 30, 8, 8);      // trunk
            g.fillRoundRect(x + 8, y + 14, 6, 12, 6, 6);      // left arm
            g.fillRect(x + 8, y + 22, 10, 4);
            g.fillRoundRect(x + 26, y + 10, 6, 12, 6, 6);     // right arm
            g.fillRect(x + 22, y + 18, 10, 4);
            g.setColor(style.getColor().darker());
            g.drawLine(x + 20, y + 9, x + 20, y + 33);

        } else if (style.getName().equals("SNOWMAN")) {
            // Body
            g.setColor(style.getColor());
            g.fillOval(x + 10, y + 18, 20, 20);

            // Head
            g.fillOval(x + 14, y + 7, 12, 14);

            // Eyes
            g.setColor(Color.BLACK);
            g.fillOval(x + 17, y + 12, 2, 2);
            g.fillOval(x + 22, y + 12, 2, 2);

            // Hat
            g.fillRect(x + 13, y + 7, 14, 3);
            g.fillRect(x + 17, y + 3, 6, 5);

            // Nose
            g.setColor(Color.ORANGE);
            g.fillRect(x + 20, y + 16, 5, 2);
        }
    }
}
