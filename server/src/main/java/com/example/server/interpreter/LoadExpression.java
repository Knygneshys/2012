package com.example.server.interpreter;

import com.example.server.GameLogger;

/**
 * Terminal expression: restores a checkpoint (Memento).
 * Grammar: "load" [ number | name ]   (no argument = the latest one)
 */
public class LoadExpression implements ConsoleExpression {
    private static final GameLogger log = GameLogger.getInstance();

    @Override
    public void interpret(ConsoleContext ctx) {
        String selector = ctx.tokens.length > 1
                ? String.join(" ", java.util.Arrays.copyOfRange(ctx.tokens, 1, ctx.tokens.length))
                : null;
        if (ctx.server.loadCheckpoint(selector)) {
            log.info("[Console] Checkpoint loaded.");
        } else {
            log.info("[Console] No such checkpoint" + (selector == null ? " (none saved yet)" : ": " + selector)
                    + ". Type 'saves' to list them.");
        }
    }
}
