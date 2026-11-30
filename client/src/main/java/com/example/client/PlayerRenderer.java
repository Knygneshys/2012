package com.example.client;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Font;

public class PlayerRenderer implements Renderable {
    private final int x;
    private final int y;
    private final Color color;
    private final boolean alive;
    private final String name;

    public PlayerRenderer(int x, int y, Color color, boolean alive, String name){
        this.x = x;
        this.y = y;
        this.color = color;
        this.alive = alive;
        this.name = name;
    }

    @Override
    public void draw(Graphics g){
        int tileSize = MapPanel.TILE_SIZE;
        g.setColor(alive ? color : Character.DEAD_COLOR);
        g.fillOval(x, y, tileSize, tileSize);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        g2.drawString(name, x, y - 2);
        g2.dispose();
    }
}
