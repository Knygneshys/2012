package com.example.server.model;

import com.example.server.GameConstants;

import java.util.Random;
import java.util.SplittableRandom;

/**
 * The number a map is generated from. The same seed always gives the same map:
 * the same soft blocks, the same NPC spawn points and the same powerup hidden
 * under each breakable wall.
 * <p>
 * Powerups are decided per tile from (seed, x, y) rather than drawn from one
 * shared random stream, so the order walls are blown up in does not matter:
 * the wall at (5,3) hides the same thing every time this map is played.
 */
public record MapSeed(long value) {

    /** A fresh seed for a new map. Six digits, so it is easy to read out and type in. */
    public static MapSeed random() {
        return new MapSeed(100_000 + new Random().nextInt(900_000));
    }

    /** Random source for the map layout (which floor tiles get a soft block). */
    public Random layoutRandom() {
        return new Random(mix(value, 0x4C41594FL));      // "LAYO"
    }

    /** Random source for choosing NPC spawn points. */
    public Random npcSpawnRandom() {
        return new Random(mix(value, 0x4E504353L));      // "NPCS"
    }

    /**
     * The powerup kind id hidden under the breakable wall at (tileX, tileY), or
     * -1 for none. Kind ids are the ones sent to clients (0 bomb, 1 range,
     * 2 speed, 3 portal, 4 shield).
     */
    public int powerUpKindAt(int tileX, int tileY) {
        SplittableRandom r = new SplittableRandom(mix(value, tileX * 0x9E3779B97F4A7C15L + tileY * 0xC2B2AE3D27D4EB4FL));
        if (r.nextDouble() >= GameConstants.POWERUP_DROP_CHANCE) return -1;
        return r.nextInt(5);
    }

    /** Murmur3-style finaliser: spreads nearby inputs (adjacent tiles, seeds) far apart. */
    private static long mix(long seed, long salt) {
        long h = seed ^ salt;
        h = (h ^ (h >>> 33)) * 0xFF51AFD7ED558CCDL;
        h = (h ^ (h >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return h ^ (h >>> 33);
    }

    @Override
    public String toString() {
        return Long.toString(value);
    }
}
