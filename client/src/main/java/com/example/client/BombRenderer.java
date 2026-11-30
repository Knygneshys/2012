package com.example.client;
import java.awt.Color;
import java.awt.Graphics;

public class BombRenderer implements Renderable {
    private final int tileX;
    private final int tileY;

    public BombRenderer(int tileX, int tileY){
        this.tileX = tileX;
        this.tileY = tileY;
    }
    @Override
    public void draw(Graphics g){
        int tileSize = MapPanel.TILE_SIZE;
        int bx = tileX * tileSize;
        int by = tileY * tileSize;
        g.setColor(Color.BLACK);
        int pad = tileSize / 6;
        g.fillOval(bx + pad, by + pad, tileSize - pad * 2, tileSize - pad * 2);
    }
}
