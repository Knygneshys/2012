package com.example.server.memento;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Memento pattern — Caretaker.
 * <p>
 * Keeps the snapshots of the current round: the one taken when the round
 * started (what "Restart round" goes back to) and the last few checkpoints the
 * host saved. It only ever sees {@link GameMemento}, the narrow interface, so it
 * stores and returns snapshots without knowing or touching what is inside them.
 */
public class CheckpointHistory {

    /** Oldest checkpoints are dropped beyond this. */
    public static final int MAX_CHECKPOINTS = 5;

    private GameMemento roundStart;
    /** Newest first. */
    private final Deque<GameMemento> checkpoints = new ArrayDeque<>();
    /** Numbers checkpoints within a round: "Checkpoint 1", "Checkpoint 2", ... */
    private int nextNumber = 1;

    public synchronized void setRoundStart(GameMemento memento) {
        this.roundStart = memento;
    }

    public synchronized Optional<GameMemento> roundStart() {
        return Optional.ofNullable(roundStart);
    }

    /** Hands out the next default name, "Checkpoint N". Named saves don't use up a number. */
    public synchronized String takeNextCheckpointLabel() {
        return "Checkpoint " + nextNumber++;
    }

    /** Stores a checkpoint, dropping the oldest when there are more than {@link #MAX_CHECKPOINTS}. */
    public synchronized void push(GameMemento memento) {
        checkpoints.addFirst(memento);
        while (checkpoints.size() > MAX_CHECKPOINTS) {
            checkpoints.removeLast();
        }
    }

    public synchronized Optional<GameMemento> latest() {
        return Optional.ofNullable(checkpoints.peekFirst());
    }

    /**
     * Finds a checkpoint by its number ("2") or full label ("Checkpoint 2"),
     * ignoring case.
     */
    public synchronized Optional<GameMemento> find(String selector) {
        String wanted = selector.trim();
        for (GameMemento m : checkpoints) {
            if (m.label().equalsIgnoreCase(wanted) || m.label().equalsIgnoreCase("Checkpoint " + wanted)) {
                return Optional.of(m);
            }
        }
        return Optional.empty();
    }

    /** All checkpoints, newest first. */
    public synchronized List<GameMemento> checkpoints() {
        return new ArrayList<>(checkpoints);
    }

    /** Forgets everything; used when a brand new round (new map) begins. */
    public synchronized void clear() {
        roundStart = null;
        checkpoints.clear();
        nextNumber = 1;
    }
}
