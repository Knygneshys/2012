package com.example.server.model;

import java.util.Map;
import java.util.NoSuchElementException;

public final class PlayerIterator extends GameIterator<ServerPlayer> {
    private final Map<Integer, ServerPlayer> players;
    private int index;

    public PlayerIterator(Map<Integer, ServerPlayer> players) {
        this.players = players;
    }

    @Override
    public boolean hasNext() {
        return index < players.size();
    }

    @Override
    public ServerPlayer next() {
        if (!hasNext()) throw new NoSuchElementException();
        // shortcut: rescans values to preserve map order, upgrade if player counts grow beyond four.
        int position = 0;
        for (ServerPlayer player : players.values()) {
            if (position++ == index) {
                index++;
                return player;
            }
        }
        throw new NoSuchElementException();
    }
}
