package com.example.client;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;

/** Composite leaf: short banner at the top of the map, e.g. "Only the host can restart the round". */
public class NoticeRenderer implements Renderable {
    private final String text;
    private final int width;

    public NoticeRenderer(String text, int width) {
        this.text = text;
        this.width = width;
    }

    @Override
    public void draw(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        int w = g2.getFontMetrics().stringWidth(text) + 24;
        int x = (width - w) / 2;
        g2.setColor(new Color(0, 0, 0, 190));
        g2.fillRoundRect(x, 8, w, 28, 12, 12);
        g2.setColor(new Color(255, 220, 90));
        g2.drawString(text, x + 12, 27);
        g2.dispose();
    }
}
