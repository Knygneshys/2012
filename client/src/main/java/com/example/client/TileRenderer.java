package com.example.client;
import java.awt.Color;
import java.awt.Graphics;

public class TileRenderer implements Renderable {
    private final Block block;
    private final int x;
    private final int y;
    private final TileAppearanceFactory tileAppearances;

    private static final Color GRID_COLOR = new Color(30, 30, 30);

    public TileRenderer(Block block, int x, int y, TileAppearanceFactory tileAppearances) {
        this.block = block;
        this.x = x;
        this.y = y;
        this.tileAppearances = tileAppearances;
    }

    @Override
    public void draw(Graphics g) {
        int tileSize = MapPanel.TILE_SIZE;
        tileAppearances.get(block.getTileType()).draw(g, x, y, tileSize);
        g.setColor(GRID_COLOR);
        g.drawRect(x * tileSize, y * tileSize, tileSize, tileSize);
    }

}
