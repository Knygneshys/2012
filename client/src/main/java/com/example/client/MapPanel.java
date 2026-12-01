package com.example.client;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.Timer;
import com.example.client.factories.MapElementFactory;
import com.example.client.bridge.MapElementFactoryBridge;
import com.example.client.bridge.Theme;

public class MapPanel extends JPanel {
    private MapElementFactory mapElementFactory;
    private TileAppearanceFactory tileAppearances;
    private Theme theme;
    public static final int TILE_SIZE = 40;

    private TileType[][] map;
    private Block[][] blocks;
    private final Player player; // Local player

    // Multiplayer support
    public final Map<Integer, RemotePlayer> remotePlayers = Collections.synchronizedMap(new HashMap<>());
    private final Map<Integer, NPC> npcs = new LinkedHashMap<>();
    private final List<Powerup> powerups = new ArrayList<>();
    private final Set<String> collectedPowerups = new HashSet<>();

    private final List<Bomb> bombs = new ArrayList<>();
    private final List<Explosion> explosions = new ArrayList<>();
    private final List<Decoration> decorations = new ArrayList<>();
    private List<int[]> serverBombs = new ArrayList<>(); // Bombs from server
    private final Timer timer;

    private static final int TICK_MS = 100;
    private static final int NOTICE_MS = 2500;
    /** Server bomb fuse, used to scale the blast preview's urgency. */
    private static final int FUSE_MS = 2000;

    // Host / access-control info from the server's protection proxy
    private volatile int hostPlayerId = -1;
    private volatile int localPlayerId = -1;
    private volatile String notice;
    private volatile long noticeUntil;

    // Lobby (set by HudStateObserver)
    private volatile boolean lobby;
    private volatile List<String> lobbyPlayers = List.of();

    private final CharacterSprite sprites = new CharacterSprite();
    private InGameMenu menu;

    public MapPanel(TileType[][] map, Player player) {
        this.player = player;
        this.map = map;
        applyTheme(Theme.loadSaved());
        setPreferredSize(new Dimension(
                DemoMapFactory.MAP_WIDTH * TILE_SIZE,
                DemoMapFactory.MAP_HEIGHT * TILE_SIZE
        ));

        // Timer to update bombs/explosions
        timer = new Timer(TICK_MS, e -> {
            tick(TICK_MS);
            repaint();
        });
        timer.start();
    }

    /**
     * Adopts a new authoritative map and rebuilds the {@link Block} view of it.
     */
    private void setMap(TileType[][] map) {
        this.map = map;
        this.blocks = Block.fromMap(map, TILE_SIZE, mapElementFactory);
    }

    private void generateDecorations() {
        decorations.clear();

        Decoration prototype = mapElementFactory.createDecoration();

        for (int y = 1; y < map.length - 1; y++) {
            for (int x = 1; x < map[y].length - 1; x++) {

                if (map[y][x] != TileType.FLOOR) {
                    continue;
                }

                if ((x * 17 + y * 11) % 13 != 0) {
                    continue;
                }

                Decoration decoration = prototype.clone(false);
                decoration.setPosition(x, y);
                decorations.add(decoration);
            }
        }
    }


    /** Updates who the host is, so the host's name gets a star and the death overlay shows the right hint. */
    public void setHostInfo(int hostPlayerId, int localPlayerId) {
        this.hostPlayerId = hostPlayerId;
        this.localPlayerId = localPlayerId;
        repaint();
    }

    /** Shows a short banner at the top of the map, e.g. when the server refuses an action. */
    public void showNotice(String text) {
        this.notice = text;
        this.noticeUntil = System.currentTimeMillis() + NOTICE_MS;
        repaint();
    }

    /** Switches the lobby overlay on or off; {@code playerLabels} are the names listed in it. */
    public void setLobby(boolean lobby, List<String> playerLabels) {
        this.lobby = lobby;
        this.lobbyPlayers = List.copyOf(playerLabels);
    }

    public boolean isLobby() {
        return lobby;
    }

    /** The Esc menu to draw on top of everything else. */
    public void setMenu(InGameMenu menu) {
        this.menu = menu;
    }

    public Theme getTheme() {
        return theme;
    }

    /** Switches to the next (dir = 1) or previous (dir = -1) theme and remembers it. */
    public void cycleTheme(int dir) {
        applyTheme(theme.step(dir));
        theme.save();
        repaint();
    }

    /**
     * Bridge pattern: swapping the {@link com.example.client.bridge.TileTheme}
     * behind the bridge re-skins the whole map; walls, floor, decorations and
     * the cached tile colours are rebuilt from it.
     */
    private void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        this.mapElementFactory = new MapElementFactoryBridge(newTheme.create());
        this.tileAppearances = new TileAppearanceFactory(mapElementFactory);
        setMap(map);
        generateDecorations();
    }

    /** Stops the repaint timer once this panel is no longer shown. */
    public void stop() {
        timer.stop();
    }

    private boolean isLocalHost() {
        return localPlayerId != -1 && localPlayerId == hostPlayerId;
    }

    private String labelFor(String name, int playerId) {
        return playerId != -1 && playerId == hostPlayerId ? "\u2605 " + name : name;
    }

    public TileType[][] getMap() {
        return map;
    }

    public Block[][] getBlocks() {
        return blocks;
    }

    public void addRemotePlayer(int playerId, String name, Color color) {
        RemotePlayer rp = new RemotePlayer(playerId, name, color);
        remotePlayers.put(playerId, rp);
    }

    public void updateRemotePlayer(int playerId, int x, int y, boolean alive) {
        RemotePlayer rp = remotePlayers.get(playerId);
        if (rp != null) {
            rp.x = x;
            rp.y = y;
            rp.alive = alive;
        }
    }

    /**
     * Replaces the known NPCs with the ones the server currently simulates.
     */
    public void updateNpcs(List<NPC> snapshot) {
        Set<Integer> present = new HashSet<>();
        for (NPC incoming : snapshot) {
            present.add(incoming.id);
            NPC npc = npcs.get(incoming.id);
            if (npc == null) {
                npcs.put(incoming.id, incoming);
            } else {
                // keep the same instance so references stay valid between ticks
                npc.updateFromServer(incoming.getX(), incoming.getY(), incoming.alive);
            }
        }
        npcs.keySet().removeIf(id -> !present.contains(id));
    }

    /**
     * Replaces the visible powerups with the ones the server currently holds.
     */
    public void updatePowerups(List<Powerup> snapshot) {
        powerups.clear();
        powerups.addAll(snapshot);
    }

    public void updateGameState(TileType[][] newMap, List<int[][]> explosionTiles, List<int[]> bombTiles) {
        setMap(newMap);
        this.explosions.clear();
        this.serverBombs = bombTiles;
        for (int[][] tiles : explosionTiles) {
            Explosion ex = new Explosion();
            for (int[] tile : tiles) {
                ex.addTile(tile[0], tile[1]);
            }
            this.explosions.add(ex);
        }
    }

    public void resetGame() {
        // regenerate map
        setMap(DemoMapFactory.createDefaultMap());
        generateDecorations();
        bombs.clear();
        explosions.clear();
        remotePlayers.clear();
        npcs.clear();
        powerups.clear();
        collectedPowerups.clear();
        // reset player to spawn
        player.reset(1 * TILE_SIZE, 1 * TILE_SIZE);
    }

    public void placeBomb(Player p) {
        if (!p.alive) return; // don't allow placing when dead
        int px = p.getX();
        int py = p.getY();
        int tileX = (px + TILE_SIZE / 2) / TILE_SIZE;
        int tileY = (py + TILE_SIZE / 2) / TILE_SIZE;
        // can't place a bomb inside a wall
        if (!blocks[tileY][tileX].isPassable()) return;
        // don't place if a bomb already exists on that tile
        for (Bomb b : bombs) {
            if (b.tileX == tileX && b.tileY == tileY) return;
        }
        // respect the bomb limit the player currently has
        if (countBombsOf(p) >= p.maxBombs) return;
        bombs.add(new Bomb(tileX, tileY, Bomb.DEFAULT_FUSE_MS, p.bombRadius, p.id, TILE_SIZE));
    }

    private int countBombsOf(Player p) {
        int count = 0;
        for (Bomb b : bombs) {
            if (b.ownerId == p.id) {
                count++;
            }
        }
        return count;
    }

    private void tick(int deltaMs) {
        // bombs
        List<Bomb> detonated = new ArrayList<>();
        for (Bomb b : bombs) {
            if (b.tick(deltaMs)) {
                detonated.add(b);
            }
        }
        for (Bomb b : detonated) {
            detonate(b);
            bombs.remove(b);
        }

        // explosions
        Iterator<Explosion> it = explosions.iterator();
        while (it.hasNext()) {
            Explosion ex = it.next();
            ex.tick(deltaMs);
            if (ex.isExpired()) {
                it.remove();
            }
        }

        collectPowerups();
    }

    private void detonate(Bomb b) {
        Explosion ex = new Explosion();
        int bx = b.tileX;
        int by = b.tileY;
        // center
        ex.addTile(bx, by);
        // check player on center
        checkKills(bx, by);

        // four directions
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            for (int step = 1; step <= b.radius; step++) {
                int nx = bx + d[0] * step;
                int ny = by + d[1] * step;
                if (nx < 0 || ny < 0 || ny >= blocks.length || nx >= blocks[0].length) break;

                Block block = blocks[ny][nx];
                if (!block.isPassable()) {
                    // The blast stops at any wall. A breakable wall is destroyed
                    // and leaves a passage behind, a solid wall just survives.
                    if (block.isDestructible()) {
                        ex.addTile(nx, ny);
                        destroyBlock(nx, ny, block);
                    }
                    break;
                }

                ex.addTile(nx, ny);
                // check characters caught by the blast
                checkKills(nx, ny);
            }
        }
        explosions.add(ex);
    }

    private void destroyBlock(int tileX, int tileY, Block block) {
        Block after = block.destroyed();
        blocks[tileY][tileX] = after;
        map[tileY][tileX] = after.getTileType();
    }

    private void checkKills(int tileX, int tileY) {
        if (player.alive && player.intersectsTile(tileX, tileY, TILE_SIZE)) {
            player.kill();
        }
        for (NPC npc : npcs.values()) {
            if (npc.alive && npc.intersectsTile(tileX, tileY, TILE_SIZE)) {
                npc.kill();
            }
        }
    }

    /**
     * Applies the bonus of every powerup the local player is standing on. The
     * server does the same for the authoritative stats, this keeps the client
     * side player in sync without waiting for the next state broadcast.
     */
    private void collectPowerups() {
        if (!player.alive) return;
        for (Powerup p : powerups) {
            String key = p.key();
            if (collectedPowerups.contains(key)) continue;
            if (player.overlaps(p)) {
                p.applyTo(player);
                collectedPowerups.add(key);
            }
        }
    }


    /**
     * Builds this frame's scene as a Composite tree of {@link Renderable}s and
     * draws it with one call. Tree, back to front:
     * <pre>
     * gameScene
     *  ├─ environment ── tiles, decorations, blast preview
     *  ├─ bombs
     *  ├─ powerups
     *  ├─ explosions
     *  ├─ characters ─── NPCs, then players (local player last, on top)
     *  └─ overlays ───── lobby | death screen, notice banner, Esc menu
     * </pre>
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        // Take stable copies of everything the network updates. State arrives
        // on the socket thread while this runs on the event dispatch thread,
        // and iterating a collection that changes mid paint aborts the frame.
        Block[][] frameBlocks = blocks;
        TileType[][] frameMap = map;
        List<int[]> frameServerBombs = serverBombs;
        List<Explosion> frameExplosions = new ArrayList<>(explosions);
        List<Powerup> framePowerups = new ArrayList<>(powerups);
        List<NPC> frameNpcs = new ArrayList<>(npcs.values());
        List<Bomb> frameBombs = new ArrayList<>(bombs);
        List<RemotePlayer> frameRemotePlayers = new ArrayList<>(remotePlayers.values());

        RenderCollection enviromentCollection = new RenderCollection();

        RenderCollection tilesCollection = new RenderCollection();
        for (int y = 0; y < frameBlocks.length; y++) {
            for (int x = 0; x < frameBlocks[0].length; x++) {
                Block block = frameBlocks[y][x];
                tilesCollection.add(new TileRenderer(block, x, y, tileAppearances));
            }
        }
        enviromentCollection.add(tilesCollection);

        RenderCollection decorationsCollection = new RenderCollection();
        for (Decoration decoration : decorations) {
            decorationsCollection.add(new DecorationRenderer(decoration));
        }
        enviromentCollection.add(decorationsCollection);
        enviromentCollection.add(new BlastPreviewRenderer(frameServerBombs, frameMap, FUSE_MS));

        RenderCollection bombCollection = new RenderCollection();
        for (Bomb bomb : frameBombs) {
            bombCollection.add(new BombRenderer(bomb.tileX, bomb.tileY));
        }
        for (int[] bomb : frameServerBombs) {
            bombCollection.add(new BombRenderer(bomb[0], bomb[1]));
        }

        RenderCollection powerupCollection = new RenderCollection();
        for (Powerup p : framePowerups) {
            powerupCollection.add(new PowerUpRenderer(p));
        }

        RenderCollection explosionsCollection = new RenderCollection();
        for (Explosion ex : frameExplosions) {
            explosionsCollection.add(new ExplosionRenderer(ex));
        }

        // Sprite keys of everything on the map this frame, so animation state
        // for characters that have gone is forgotten.
        Set<String> onMap = new HashSet<>();

        RenderCollection npcCollection = new RenderCollection();
        for (NPC npc : frameNpcs) {
            if (npc.alive) onMap.add(NPCRenderer.spriteKey(npc));
            npcCollection.add(new NPCRenderer(npc, sprites));
        }

        RenderCollection playersCollection = new RenderCollection();
        for (RemotePlayer rp : frameRemotePlayers) {
            String key = "p" + rp.id;
            onMap.add(key);
            playersCollection.add(new PlayerRenderer(sprites, key, rp.x, rp.y, rp.color, rp.alive,
                    labelFor(rp.name, rp.id)));
        }
        onMap.add("local");
        playersCollection.add(new PlayerRenderer(sprites, "local", player.getX(), player.getY(),
                player.color, player.alive, labelFor(player.name, localPlayerId)));

        // NPCs first so players are drawn on top of them
        RenderCollection charactersCollection = new RenderCollection();
        charactersCollection.add(npcCollection);
        charactersCollection.add(playersCollection);

        RenderCollection overlayCollection = new RenderCollection();
        InGameMenu currentMenu = menu;
        boolean menuOpen = currentMenu != null && currentMenu.isOpen();
        if (menuOpen) {
            // the menu dims the map itself; full-screen text behind it would show through
        } else if (lobby) {
            overlayCollection.add(new LobbyOverlayRenderer(getWidth(), getHeight(), lobbyPlayers, isLocalHost()));
        } else if (!player.alive) {
            // if dead, draw retry overlay
            overlayCollection.add(new DeathOverlayRenderer(getWidth(), getHeight(),
                    isLocalHost() ? "R restart level  \u00b7  N new map" : "Spectating - waiting for the host"));
        }
        String currentNotice = notice;
        if (currentNotice != null && System.currentTimeMillis() < noticeUntil) {
            overlayCollection.add(new NoticeRenderer(currentNotice, getWidth()));
        }
        if (menuOpen) {
            int w = getWidth(), h = getHeight();
            overlayCollection.add(menuGraphics -> currentMenu.paint(menuGraphics, w, h));
        }

        RenderCollection gameScene = new RenderCollection();
        gameScene.add(enviromentCollection);
        gameScene.add(bombCollection);
        gameScene.add(powerupCollection);
        gameScene.add(explosionsCollection);
        gameScene.add(charactersCollection);
        gameScene.add(overlayCollection);
        gameScene.draw(g);

        sprites.retain(onMap);
    }

    /**
     * Represents a remote player on the network.
     */
    public static class RemotePlayer {
        public int id;
        public String name;
        public int x;
        public int y;
        public boolean alive;
        public Color color;

        public RemotePlayer(int id, String name, Color color) {
            this.id = id;
            this.name = name;
            this.color = color;
            this.alive = true;
        }
    }
}
