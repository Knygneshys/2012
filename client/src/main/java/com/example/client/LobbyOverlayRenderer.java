package com.example.client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

/** Composite leaf: the lobby screen drawn over the frozen map. */
public class LobbyOverlayRenderer implements Renderable {
    private final int width;
    private final int height;
    private final List<String> players;
    private final boolean localIsHost;

    public LobbyOverlayRenderer(int width, int height, List<String> players, boolean localIsHost) {
        this.width = width;
        this.height = height;
        this.players = players;
        this.localIsHost = localIsHost;
    }

    @Override
    public void draw(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(0, 0, width, height);

        int cx = width / 2;
        int y = height / 2 - 90;
        int panelW = 280, panelTop = y - 44;
        int panelH = Math.max(y + 34 + players.size() * 24 + 44, height / 2 + 70) + 26 - panelTop;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setColor(new Color(24, 26, 32, 235));
        g2.fillRoundRect(cx - panelW / 2, panelTop, panelW, panelH, 18, 18);
        g2.setColor(new Color(255, 205, 70));
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(cx - panelW / 2, panelTop, panelW, panelH, 18, 18);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 30));
        centered(g2, "LOBBY", cx, y);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 14));
        centered(g2, "Players (" + players.size() + "/4)", cx, y += 34);
        g2.setFont(new Font("SansSerif", Font.BOLD, 16));
        for (String name : players) {
            centered(g2, name, cx, y += 24);
        }

        g2.setFont(new Font("SansSerif", Font.BOLD, 18));
        g2.setColor(new Color(255, 220, 90));
        centered(g2, localIsHost ? "Press ENTER to start" : "Waiting for the host to start...",
                cx, Math.max(y + 44, height / 2 + 70));
        g2.dispose();
    }

    private static void centered(Graphics2D g2, String text, int cx, int y) {
        g2.drawString(text, cx - g2.getFontMetrics().stringWidth(text) / 2, y);
    }
}
