package com.example.client;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Composite leaf: one player, drawn as a {@link CharacterSprite} character
 * with a name tag above it.
 */
public class PlayerRenderer implements Renderable {
    private final CharacterSprite sprites;
    private final String spriteKey;
    private final int x;
    private final int y;
    private final Color color;
    private final boolean alive;
    private final String name;

    /**
     * @param sprites   shared sprite drawer; it remembers each character's facing and walk cycle
     * @param spriteKey stable id of this character across frames (e.g. "local", "p2")
     * @param name      label shown above the character (already includes the host star)
     */
    public PlayerRenderer(CharacterSprite sprites, String spriteKey, int x, int y, Color color, boolean alive, String name) {
        this.sprites = sprites;
        this.spriteKey = spriteKey;
        this.x = x;
        this.y = y;
        this.color = color;
        this.alive = alive;
        this.name = name;
    }

    @Override
    public void draw(Graphics g) {
        int tileSize = MapPanel.TILE_SIZE;
        sprites.drawPlayer(g, spriteKey, x, y, tileSize, color, alive);

        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        int w = g2.getFontMetrics().stringWidth(name);
        int tx = x + (tileSize - w) / 2;
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRoundRect(tx - 3, y - 12, w + 6, 12, 6, 6);
        g2.setColor(Color.WHITE);
        g2.drawString(name, tx, y - 3);
        g2.dispose();
    }
}
