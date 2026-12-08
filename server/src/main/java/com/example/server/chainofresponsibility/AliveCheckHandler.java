package com.example.server.chainofresponsibility;

public class AliveCheckHandler extends BombPlacementHandler
{
    @Override
    public boolean handle(BombPlacementRequest request)
    {
        if (!request.getPlayer().isAlive())
        {
            return false;
        }

        return forward(request);
    }
}