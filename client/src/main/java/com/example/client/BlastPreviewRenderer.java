package com.example.client;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;

/**
 * Composite leaf: tints every tile a live bomb will hit, stronger as its fuse
 * runs out, so it is obvious where it is safe to stand. Follows the server's
 * blast rule: hard walls stop it, a soft block is hit and stops it.
 */
public class BlastPreviewRenderer implements Renderable {
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final List<int[]> bombs;   // {tileX, tileY, radius, remainingMs}
    private final TileType[][] map;
    private final int fuseMs;

    public BlastPreviewRenderer(List<int[]> bombs, TileType[][] map, int fuseMs) {
        this.bombs = bombs;
        this.map = map;
        this.fuseMs = fuseMs;
    }

    @Override
    public void draw(Graphics g) {
        int size = MapPanel.TILE_SIZE;
        Graphics2D g2 = (Graphics2D) g.create();
        for (int[] bomb : bombs) {
            if (bomb.length < 4) continue;
            int bx = bomb[0], by = bomb[1], radius = bomb[2], remainingMs = bomb[3];
            float urgency = 1f - Math.max(0, Math.min(remainingMs, fuseMs)) / (float) fuseMs;
            g2.setColor(new Color(255, 40, 20, (int) (45 + urgency * 110)));
            g2.fillRect(bx * size, by * size, size, size);
            for (int[] d : DIRS) {
                for (int step = 1; step <= radius; step++) {
                    int tx = bx + d[0] * step, ty = by + d[1] * step;
                    if (ty < 0 || tx < 0 || ty >= map.length || tx >= map[0].length) break;
                    if (map[ty][tx] == TileType.HARD_WALL) break;
                    g2.fillRect(tx * size, ty * size, size, size);
                    if (map[ty][tx] == TileType.SOFT_BLOCK) break;
                }
            }
        }
        g2.dispose();
    }
}
