package com.example.server.model.state;
import com.example.server.model.ServerPlayer;

public class DeadState implements PlayerState {
    @Override
    public boolean isAlive()
    {
        return false;
    }
    @Override
    public void takeDamage(ServerPlayer player, String cause)
    {

    }
    @Override
    public boolean collectShield(ServerPlayer player)
    {
        return false;
    }
    @Override
    public void update(ServerPlayer player, int deltaMs)
    {

    }
}
