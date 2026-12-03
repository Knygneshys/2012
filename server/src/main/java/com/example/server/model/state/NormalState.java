package com.example.server.model.state;
import com.example.server.model.ServerPlayer;

public class NormalState implements  PlayerState
{
    @Override
    public boolean isAlive()
    {
        return true;
    }
    @Override
    public void takeDamage(ServerPlayer player, String cause)
    {
        player.killedBy(cause);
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

    }
}
