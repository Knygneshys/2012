package com.example.client;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Font;

public class DeathOverlayRenderer implements Renderable {
    private final int width;
    private final int height;
    private final String hint;

    public DeathOverlayRenderer(int width, int height){
        this(width, height, "Press R to Retry");
    }

    /** @param hint second line, e.g. "Press R to restart the round" for the host or a spectating note for others */
    public DeathOverlayRenderer(int width, int height, String hint){
        this.width = width;
        this.height = height;
        this.hint = hint;
    }
    @Override
    public void draw(Graphics g){
        Graphics2D g2d = (Graphics2D) g.create();
        g2d.setColor(new Color(0, 0, 0, 160));
        g2d.fillRect(0, 0, width, height);
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font("SansSerif", Font.BOLD, 28));
        String msg = "You Died";
        int mw = g2d.getFontMetrics().stringWidth(msg);
        int hw = g2d.getFontMetrics().stringWidth(hint);
        g2d.drawString(msg, (width - mw) / 2, height / 2 - 10);
        g2d.drawString(hint, (width - hw) / 2, height / 2 + 30);
        g2d.dispose();
    }
}
