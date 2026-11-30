package com.example.client;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Font;

public class NPCRenderer implements Renderable {
    private final NPC npc;

    public NPCRenderer(NPC npc){
        this.npc = npc;
    }

    @Override
    public void draw(Graphics g){
        if (!npc.alive){
            return;
        }
        int tileSize = MapPanel.TILE_SIZE;

        int nx = npc.getX();
        int ny = npc.getY();
        int pad = tileSize / 6;
        g.setColor(npc.color);
        g.fillOval(nx + pad, ny + pad, tileSize - pad * 2, tileSize - pad * 2);
        g.setColor(Color.BLACK);
        g.fillRect(nx + tileSize / 3, ny + tileSize / 3, 4, 4);
        g.fillRect(nx + tileSize / 2 + 2, ny + tileSize / 3, 4, 4);

        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        g2.drawString(npc.name, nx, ny - 2);
        g2.dispose();
    }
}
