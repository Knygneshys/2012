package com.example.server.interpreter;

import com.example.server.GameLogger;

/**
 * Terminal expression: saves the current moment as a checkpoint (Memento).
 * Grammar: "save" [ name ]
 */
public class SaveExpression implements ConsoleExpression {
    private static final GameLogger log = GameLogger.getInstance();

    @Override
    public void interpret(ConsoleContext ctx) {
        String name = ctx.tokens.length > 1
                ? String.join(" ", java.util.Arrays.copyOfRange(ctx.tokens, 1, ctx.tokens.length))
                : null;
        String saved = ctx.server.saveCheckpoint(name);
        log.info("[Console] Saved checkpoint \"" + saved + "\".");
    }
}
