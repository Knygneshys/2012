package com.example.server.model.state;

import com.example.server.model.ServerPlayer;

public class StateDemo
{
    public static void main(String[] args)
    {
        ServerPlayer player =
                new ServerPlayer(1, "TestPlayer", 0, 0, "#FF0000");

        System.out.println("Initial state: " + player.getStateName());

        player.collectShield();
        System.out.println("After collecting shield: "
                + player.getStateName());

        player.takeDamage("Explosion");
        System.out.println("After taking damage: "
                + player.getStateName());

        player.takeDamage("NPC contact");
        System.out.println("After repeated damage: "
                + player.getStateName());

        player.update(1000);
        System.out.println("After 1000 ms: "
                + player.getStateName());

        player.update(1000);
        System.out.println("After 2000 ms: "
                + player.getStateName());

        player.takeDamage("Explosion");
        System.out.println("After lethal damage: "
                + player.getStateName());

        player.reset();
        System.out.println("After reset: "
                + player.getStateName());
    }
}