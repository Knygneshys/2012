package com.example.client;

import java.awt.Graphics;

/** Composite leaf: one NPC, drawn as a {@link CharacterSprite} slime. */
public class NPCRenderer implements Renderable {
    private final NPC npc;
    private final CharacterSprite sprites;

    public NPCRenderer(NPC npc, CharacterSprite sprites) {
        this.npc = npc;
        this.sprites = sprites;
    }

    /** Stable id of this NPC across frames, for its animation state. */
    public static String spriteKey(NPC npc) {
        return "n" + npc.id;
    }

    @Override
    public void draw(Graphics g) {
        if (!npc.alive) {
            return;
        }
        sprites.drawNpc(g, spriteKey(npc), npc.getX(), npc.getY(), MapPanel.TILE_SIZE, npc.color);
    }
}
