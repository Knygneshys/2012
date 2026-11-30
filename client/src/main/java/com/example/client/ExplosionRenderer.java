package com.example.client;
import java.awt.Color;
import java.awt.Graphics;

public class ExplosionRenderer implements Renderable {
    private final Explosion explosion;
    public ExplosionRenderer(Explosion explosion){
        this.explosion = explosion;
    }
    @Override
    public void draw(Graphics g){
        int tileSize = MapPanel.TILE_SIZE;
        g.setColor(new Color(255, 140, 0));
        for(int[] t : explosion.tiles){
            int tx = t[0] * tileSize;
            int ty = t[1] * tileSize;
            g.fillRect(tx, ty, tileSize, tileSize);
        }
    }
}
