package com.example.server.chainofresponsibility;

import com.example.server.model.ServerPlayer;
import com.example.server.model.ServerBomb;
import com.example.server.mediator.GameEventMediator;

import java.util.List;

public class BombPlacementRequest
{
    private final ServerPlayer player;
    private final int tileX;
    private final int tileY;
    private final List<ServerBomb> bombs;
    private final GameEventMediator mediator;

    public BombPlacementRequest(ServerPlayer player, int tileX, int tileY, List<ServerBomb> bombs, GameEventMediator mediator)
    {
        this.player = player;
        this.tileX = tileX;
        this.tileY = tileY;
        this.bombs = bombs;
        this.mediator = mediator;
    }

    public ServerPlayer getPlayer()
    {
        return player;
    }

    public int getTileX()
    {
        return tileX;
    }

    public int getTileY()
    {
        return tileY;
    }

    public List<ServerBomb> getBombs()
    {
        return bombs;
    }

    public GameEventMediator getMediator()
    {
        return mediator;
    }
}