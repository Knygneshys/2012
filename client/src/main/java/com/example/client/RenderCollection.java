package com.example.client;

import java.awt.Graphics;
import java.util.ArrayList;
import java.util.List;

public class RenderCollection implements  Renderable {
    private final List<Renderable> renderItems = new ArrayList<>();
    public void add(Renderable item){
        renderItems.add(item);
    }
    public void remove(Renderable item){
        renderItems.remove(item);
    }
    @Override
    public void draw(Graphics g){
        for (Renderable item : renderItems){
            item.draw(g);
        }
    }
}
