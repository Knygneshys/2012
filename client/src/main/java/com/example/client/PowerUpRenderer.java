package com.example.client;
import java.awt.Color;
import java.awt.Graphics;

public class PowerUpRenderer implements Renderable{
    private final Powerup powerup;

    public PowerUpRenderer(Powerup powerup){
        this.powerup = powerup;
    }

    @Override
    public void draw(Graphics g){
        int tileSize = MapPanel.TILE_SIZE;
        int pad = tileSize / 4;
        g.setColor(powerup.kind.color());

        g.fillRoundRect(powerup.getX() + pad, powerup.getY() + pad, tileSize - pad * 2, tileSize - pad * 2, 8, 8);
        g.setColor(Color.WHITE);
        g.drawString(powerup.kind.label(), powerup.getX() + pad + 2, powerup.getY() + tileSize - pad - 3);
    }
}
