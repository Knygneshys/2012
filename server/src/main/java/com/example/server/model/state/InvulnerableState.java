package com.example.server.model.state;
import com.example.server.model.ServerPlayer;

public class InvulnerableState implements PlayerState {
    private int remainingMs;
    public InvulnerableState(int durationMs)
    {
        remainingMs = durationMs;
    }
    @Override
    public boolean isAlive()
    {
        return true;
    }
    @Override
    public void takeDamage(ServerPlayer player, String cause)
    {

    }
    @Override
    public boolean collectShield(ServerPlayer player)
    {
        player.setState(new ShieldedState());
        return true;
    }
    @Override
    public void update(ServerPlayer player, int deltaMs)
    {
        remainingMs -= deltaMs;
        if (remainingMs <= 0)
        {
            player.setState(new NormalState());
        }
    }
    public int getRemainingMs()
    {
        return remainingMs;
    }
}
