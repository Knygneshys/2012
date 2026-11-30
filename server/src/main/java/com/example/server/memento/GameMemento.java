package com.example.server.memento;

/**
 * Memento pattern — Memento, <b>narrow interface</b>.
 * <p>
 * This is all anyone except the originator ({@link com.example.server.GameServer})
 * can see of a saved game state: a name and when it was taken. The actual data
 * lives in a private class inside {@code GameServer}, so the caretaker
 * ({@link CheckpointHistory}) can store and hand back mementos but can never
 * read or change what is in them. That is the encapsulation GoF asks of the
 * pattern.
 */
public interface GameMemento {

    /** Human readable name, e.g. "Round start" or "Checkpoint 2". */
    String label();

    /** When the snapshot was taken (System.currentTimeMillis()). */
    long createdAt();
}
