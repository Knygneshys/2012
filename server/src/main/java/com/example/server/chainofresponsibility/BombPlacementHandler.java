package com.example.server.chainofresponsibility;

public abstract class BombPlacementHandler
{
    private BombPlacementHandler next;

    public void setNext(BombPlacementHandler next)
    {
        this.next = next;
    }

    public abstract boolean handle(BombPlacementRequest request);

    protected boolean forward(BombPlacementRequest request)
    {
        if (next != null)
        {
            return next.handle(request);
        }
        return false;
    }
}