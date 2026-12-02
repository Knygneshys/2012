package com.example.server.model;

import java.util.List;
import java.util.NoSuchElementException;

public final class BombIterator extends GameIterator<ServerBomb> {
    private final List<ServerBomb> bombs;
    private int index;

    public BombIterator(List<ServerBomb> bombs) {
        this.bombs = bombs;
    }

    @Override
    public boolean hasNext() {
        return index < bombs.size();
    }

    @Override
    public ServerBomb next() {
        if (!hasNext()) throw new NoSuchElementException();
        return bombs.get(index++);
    }
}
