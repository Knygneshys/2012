package com.example.server.interpreter;

import com.example.server.GameLogger;

/**
 * Terminal expression: shows the current map's seed, or switches to the map for
 * a given seed (to replay a map).
 * Grammar: "seed" [ number ]
 */
public class SeedExpression implements ConsoleExpression {
    private static final GameLogger log = GameLogger.getInstance();

    @Override
    public void interpret(ConsoleContext ctx) {
        String arg = ctx.arg(1);
        if (arg == null) {
            log.info("[Console] Current map seed: " + ctx.server.getMapSeed());
            return;
        }
        try {
            ctx.server.useSeed(Long.parseLong(arg));
            log.info("[Console] Now playing map seed " + ctx.server.getMapSeed() + ".");
        } catch (NumberFormatException e) {
            log.info("[Console] Seed must be a number, e.g. 'seed 482913'.");
        }
    }
}
