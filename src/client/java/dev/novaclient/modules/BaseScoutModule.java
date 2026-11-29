package dev.novaclient.modules;

import dev.novaclient.NovaClient;
import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.ActionSetting;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ChoiceSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import dev.novaclient.ui.BaseScoutHistoryScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Local scouting helpers. This module only inspects item entities and sounds that
 * the client already has loaded/received. It never requests chunks or server data.
 */
public final class BaseScoutModule implements ClientModule {
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final int CLUSTER_EDGE = 8;
    private static volatile BaseScoutModule instance;

    private final BooleanSetting itemClusterScanner = new BooleanSetting(
            "item_cluster_scanner", "Item-Cluster-Scanner", true
    );
    private final BooleanSetting redstoneSoundScanner = new BooleanSetting(
            "redstone_sound_scanner", "Redstone-Sounds erkennen", true
    );
    private final BooleanSetting pistonSounds = new BooleanSetting("piston_sounds", "Pistons", true);
    private final BooleanSetting switchSounds = new BooleanSetting("switch_sounds", "Lever / Buttons", true);
    private final BooleanSetting deviceSounds = new BooleanSetting(
            "device_sounds", "Dispenser / Dropper / Observer", true
    );
    private final ChoiceSetting scanIntervalUnit = new ChoiceSetting(
            "scan_interval_unit", "Intervall-Einheit", "Sekunden", List.of("Sekunden", "Ticks")
    );
    private final NumberSetting scanInterval = new NumberSetting(
            "scan_interval", "Scan-Intervall", 5.0, 1.0, 1200.0, 1.0
    );
    private final NumberSetting scanRadiusChunks = new NumberSetting(
            "scan_radius_chunks", "Radius (Chunks)", 4.0, 1.0, 12.0, 1.0
    );
    private final NumberSetting minimumItemEntities = new NumberSetting(
            "minimum_item_entities", "Mindestens Item-Entities", 12.0, 2.0, 100.0, 1.0
    );
    private final NumberSetting minimumItemCount = new NumberSetting(
            "minimum_item_count", "Mindestens Items gesamt", 32.0, 2.0, 512.0, 2.0
    );
    private final NumberSetting alertThreshold = new NumberSetting(
            "alert_threshold", "Benachrichtigung ab Score", 95.0, 1.0, 100.0, 1.0
    );
    private final NumberSetting historyDays = new NumberSetting(
            "history_days", "Historie aufbewahren (Tage)", 7.0, 1.0, 30.0, 1.0
    );
    private final NumberSetting maximumHistory = new NumberSetting(
            "maximum_history", "Maximale Fund-Einträge", 200.0, 10.0, 1000.0, 10.0
    );
    private final BooleanSetting showMarkers = new BooleanSetting(
            "show_markers", "Item-Cluster markieren", true
    );
    private final ActionSetting openHistory = new ActionSetting(
            "open_history", "Fundhistorie", "Historie öffnen", this::openHistory
    );
    private final ActionSetting clearHistory = new ActionSetting(
            "clear_history", "Gesamte Fundhistorie", "Historie löschen", this::clearHistory
    );

    private final Path historyFile = FabricLoader.getInstance().getConfigDir()
            .resolve("nova_client").resolve("base_scout_history.properties");
    private final Map<String, HistoryEntry> history = new LinkedHashMap<>();
    private final Map<String, Long> recentSoundAlerts = new HashMap<>();
    private volatile List<ItemCluster> currentClusters = List.of();
    private volatile boolean active;
    private int ticksSinceScan;
    private volatile String notification = "";
    private volatile long notificationUntil;

    public BaseScoutModule() {
        instance = this;
        loadHistory();
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        LevelExtractionEvents.END_EXTRACTION.register(context -> renderMarkers());
    }

    @Override
    public String id() {
        return "base_scout";
    }

    @Override
    public String name() {
        return "Base Scout";
    }

    @Override
    public String description() {
        return "Lokale Item-Cluster- und empfangene Redstone-Sound-Hinweise";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(
                itemClusterScanner,
                redstoneSoundScanner,
                pistonSounds,
                switchSounds,
                deviceSounds,
                scanIntervalUnit,
                scanInterval,
                scanRadiusChunks,
                minimumItemEntities,
                minimumItemCount,
                alertThreshold,
                showMarkers,
                historyDays,
                maximumHistory,
                openHistory,
                clearHistory
        );
    }

    @Override
    public void onEnable(ModuleContext context) {
        active = true;
        ticksSinceScan = 0;
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
        currentClusters = List.of();
    }

    private void onClientTick(Minecraft client) {
        if (!active || client.level == null || client.player == null) {
            currentClusters = List.of();
            return;
        }
        if (!itemClusterScanner.value()) {
            currentClusters = List.of();
            return;
        }

        ticksSinceScan++;
        if (ticksSinceScan >= intervalInTicks()) {
            ticksSinceScan = 0;
            scanItemClusters(client);
        }
    }

    private int intervalInTicks() {
        int configured = Math.max(1, scanInterval.value().intValue());
        return "Sekunden".equals(scanIntervalUnit.value()) ? configured * 20 : configured;
    }

    private void scanItemClusters(Minecraft client) {
        int chunkRadius = scanRadiusChunks.value().intValue();
        int playerChunkX = ((int) Math.floor(client.player.getX())) >> 4;
        int playerChunkZ = ((int) Math.floor(client.player.getZ())) >> 4;
        Map<ClusterKey, ClusterAccumulator> accumulators = new HashMap<>();

        // entitiesForRendering contains only entities currently tracked by this client.
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || item.isRemoved() || !item.isAlive()) {
                continue;
            }

            int blockX = (int) Math.floor(item.getX());
            int blockY = (int) Math.floor(item.getY());
            int blockZ = (int) Math.floor(item.getZ());
            int chunkX = blockX >> 4;
            int chunkZ = blockZ >> 4;
            if (Math.abs(chunkX - playerChunkX) > chunkRadius
                    || Math.abs(chunkZ - playerChunkZ) > chunkRadius) {
                continue;
            }

            ClusterKey key = new ClusterKey(
                    Math.floorDiv(blockX, CLUSTER_EDGE),
                    Math.floorDiv(blockY, CLUSTER_EDGE),
                    Math.floorDiv(blockZ, CLUSTER_EDGE)
            );
            accumulators.computeIfAbsent(key, ClusterAccumulator::new).add(item);
        }

        int minEntities = minimumItemEntities.value().intValue();
        int minItems = minimumItemCount.value().intValue();
        List<ItemCluster> found = new ArrayList<>();
        long now = System.currentTimeMillis();

        boolean historyChanged = false;
        for (ClusterAccumulator accumulator : accumulators.values()) {
            // Either many separate drops OR a large aggregate stack is a useful local hint.
            if (accumulator.entityCount < minEntities && accumulator.totalItems < minItems) {
                continue;
            }

            ItemCluster cluster = accumulator.toCluster(minEntities, minItems);
            found.add(cluster);
            String key = "items:" + accumulator.key.x + ":" + accumulator.key.y + ":" + accumulator.key.z;
            HistoryEntry previous = history.get(key);
            int previousScore = previous == null ? 0 : previous.score;
            recordHistory(
                    key,
                    "ITEM-CLUSTER", cluster.centerX, cluster.centerY, cluster.centerZ,
                    cluster.entityCount, cluster.totalItems,
                    "Item-Cluster; Score=" + cluster.score + "/100", cluster.score, now, false
            );
            historyChanged = true;
            if (previousScore < alertThreshold.value().intValue()
                    && cluster.score >= alertThreshold.value().intValue()) {
                showNotification("Base Scout: möglicher Item-/Farm-Cluster " + cluster.score
                        + "/100 bei " + cluster.centerX + " / " + cluster.centerY + " / " + cluster.centerZ,
                        now);
            }
        }

        found.sort(Comparator.comparingInt(ItemCluster::score).reversed()
                .thenComparing(Comparator.comparingInt(ItemCluster::entityCount).reversed()));
        currentClusters = List.copyOf(found);
        pruneHistory(now);
        if (historyChanged) saveHistory();
    }

    private void renderMarkers() {
        if (!active || !showMarkers.value() || currentClusters.isEmpty()) return;
        for (ItemCluster cluster : currentClusters) {
            int color = cluster.score >= alertThreshold.value().intValue() ? 0xFFFF6655 : 0xFFFFB347;
            Gizmos.cuboid(cluster.bounds, GizmoStyle.stroke(color, 2.0F));
        }
    }

    /** Invoked by the client SoundManager mixin for sound instances that are being played. */
    public static void captureSound(SoundInstance sound) {
        BaseScoutModule current = instance;
        if (current == null || !current.active || !current.redstoneSoundScanner.value()) return;
        current.handleSound(sound);
    }

    private void handleSound(SoundInstance sound) {
        if (sound == null || sound.isRelative()) return;
        Identifier id = sound.getIdentifier();
        if (id == null) return;

        String path = id.getPath().toLowerCase(Locale.ROOT);
        String label;
        if (path.contains("piston")) {
            if (!pistonSounds.value()) return;
            label = "Piston: " + path;
        } else if (path.contains("lever") || path.contains("button") || path.contains("pressure_plate")) {
            if (!switchSounds.value()) return;
            label = "Schalter: " + path;
        } else if (path.contains("dispenser") || path.contains("dropper") || path.contains("observer")
                || path.contains("repeater") || path.contains("comparator") || path.contains("redstone_torch")) {
            if (!deviceSounds.value()) return;
            label = "Redstone-Gerät: " + path;
        } else {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        double dx = sound.getX() - client.player.getX();
        double dy = sound.getY() - client.player.getY();
        double dz = sound.getZ() - client.player.getZ();
        // Only record positional sounds that are within the normal local listening bubble.
        if ((dx * dx + dy * dy + dz * dz) > (64.0 * 64.0)) return;

        int x = (int) Math.floor(sound.getX());
        int y = (int) Math.floor(sound.getY());
        int z = (int) Math.floor(sound.getZ());
        long now = System.currentTimeMillis();
        String key = "sound:" + id + ":" + Math.floorDiv(x, 2) + ":" + Math.floorDiv(y, 2)
                + ":" + Math.floorDiv(z, 2);
        recentSoundAlerts.entrySet().removeIf(entry -> now - entry.getValue() > 10_000L);
        long lastAlert = recentSoundAlerts.getOrDefault(key, 0L);
        if (now - lastAlert < 3_000L) return;
        recentSoundAlerts.put(key, now);
        recordHistory(key, "REDSTONE-SOUND", x, y, z, 1, 1, label, 0, now, true);
        showNotification("Base Scout: " + label + " bei " + x + " / " + y + " / " + z, now);
    }

    private void recordHistory(String key, String type, int x, int y, int z,
                               int count, int total, String detail, int score, long now, boolean persist) {
        history.remove(key);
        history.put(key, new HistoryEntry(key, type, x, y, z, count, total, detail, score, now));
        pruneHistory(now);
        if (persist) saveHistory();
    }

    private void showNotification(String text, long now) {
        notification = text;
        notificationUntil = now + 8_000L;
        NovaClient.LOGGER.info(text);
    }

    private void pruneHistory(long now) {
        long cutoff = now - historyDays.value().longValue() * MILLIS_PER_DAY;
        history.values().removeIf(entry -> entry.timestamp < cutoff);
        int max = maximumHistory.value().intValue();
        while (history.size() > max) {
            String oldest = history.keySet().iterator().next();
            history.remove(oldest);
        }
    }

    private void openHistory() {
        Minecraft.getInstance().gui.setScreen(new BaseScoutHistoryScreen(this));
    }

    public List<String> historyLines() {
        pruneHistory(System.currentTimeMillis());
        saveHistory();
        return history.values().stream()
                .sorted(Comparator.comparingLong((HistoryEntry entry) -> entry.timestamp).reversed())
                .map(entry -> {
                    String score = entry.score > 0 ? "  Score " + entry.score + "/100" : "";
                    return entry.type + "  " + entry.x + " / " + entry.y + " / " + entry.z
                            + "  " + entry.count + " Drops / " + entry.total + " Items"
                            + score + "  •  " + entry.detail;
                })
                .toList();
    }

    public void clearHistory() {
        history.clear();
        currentClusters = List.of();
        saveHistory();
        showNotification("Base Scout: Fundhistorie gelöscht", System.currentTimeMillis());
    }

    private void loadHistory() {
        if (!Files.isRegularFile(historyFile)) return;
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(historyFile)) {
            properties.load(input);
            int count = Integer.parseInt(properties.getProperty("count", "0"));
            for (int i = 0; i < count; i++) {
                String value = properties.getProperty("entry." + i);
                if (value == null) continue;
                String[] parts = value.split("\\|", 10);
                if (parts.length < 9) continue;
                int score = parts.length >= 10 ? Integer.parseInt(parts[8]) : 0;
                long timestamp = Long.parseLong(parts.length >= 10 ? parts[9] : parts[8]);
                HistoryEntry entry = new HistoryEntry(
                        parts[0], parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                        Integer.parseInt(parts[4]), Integer.parseInt(parts[5]), Integer.parseInt(parts[6]),
                        parts[7], score, timestamp
                );
                history.put(entry.key, entry);
            }
        } catch (Exception exception) {
            NovaClient.LOGGER.warning("Could not load Base Scout history: " + exception.getMessage());
            history.clear();
        }
    }

    private void saveHistory() {
        Properties properties = new Properties();
        properties.setProperty("count", Integer.toString(history.size()));
        int index = 0;
        for (HistoryEntry entry : history.values()) {
            String detail = entry.detail.replace('|', '/').replace('\n', ' ');
            properties.setProperty("entry." + index++, String.join("|",
                    entry.key, entry.type, Integer.toString(entry.x), Integer.toString(entry.y),
                    Integer.toString(entry.z), Integer.toString(entry.count), Integer.toString(entry.total),
                    detail, Integer.toString(entry.score), Long.toString(entry.timestamp)));
        }
        try {
            Files.createDirectories(historyFile.getParent());
            try (OutputStream output = Files.newOutputStream(historyFile)) {
                properties.store(output, "Nova Client Base Scout local history");
            }
        } catch (IOException exception) {
            NovaClient.LOGGER.warning("Could not save Base Scout history: " + exception.getMessage());
        }
    }

    public int historyCount() {
        return history.size();
    }

    public int currentClusterCount() {
        return currentClusters.size();
    }

    public static String globalHudNotification() {
        BaseScoutModule current = instance;
        return current == null ? "" : current.hudNotification();
    }

    public static String globalHudStatus() {
        BaseScoutModule current = instance;
        return current == null ? "" : current.hudStatus();
    }

    public String hudNotification() {
        return System.currentTimeMillis() < notificationUntil ? notification : "";
    }

    public String hudStatus() {
        return active ? "BASE SCOUT  •  Cluster: " + currentClusters.size() + "  •  Verlauf: " + history.size() : "";
    }

    private static final class ClusterAccumulator {
        private final ClusterKey key;
        private int entityCount;
        private int totalItems;
        private double sumX;
        private double sumY;
        private double sumZ;
        private double minX = Double.POSITIVE_INFINITY;
        private double minY = Double.POSITIVE_INFINITY;
        private double minZ = Double.POSITIVE_INFINITY;
        private double maxX = Double.NEGATIVE_INFINITY;
        private double maxY = Double.NEGATIVE_INFINITY;
        private double maxZ = Double.NEGATIVE_INFINITY;

        private ClusterAccumulator(ClusterKey key) {
            this.key = key;
        }

        private void add(ItemEntity item) {
            entityCount++;
            totalItems += item.getItem().getCount();
            sumX += item.getX();
            sumY += item.getY();
            sumZ += item.getZ();
            minX = Math.min(minX, item.getX());
            minY = Math.min(minY, item.getY());
            minZ = Math.min(minZ, item.getZ());
            maxX = Math.max(maxX, item.getX());
            maxY = Math.max(maxY, item.getY());
            maxZ = Math.max(maxZ, item.getZ());
        }

        private ItemCluster toCluster(int minEntities, int minItems) {
            int centerX = (int) Math.round(sumX / entityCount);
            int centerY = (int) Math.round(sumY / entityCount);
            int centerZ = (int) Math.round(sumZ / entityCount);
            int entityScore = (int) Math.round(50.0 * entityCount / Math.max(1, minEntities));
            int itemScore = (int) Math.round(50.0 * totalItems / Math.max(1, minItems));
            int score = Math.max(1, Math.min(100, entityScore + itemScore));
            AABB bounds = new AABB(
                    minX - 0.7, minY - 0.25, minZ - 0.7,
                    maxX + 0.7, maxY + 1.0, maxZ + 0.7
            );
            return new ItemCluster(centerX, centerY, centerZ, entityCount, totalItems, score, bounds);
        }
    }

    private record ClusterKey(int x, int y, int z) {
    }

    private record ItemCluster(int centerX, int centerY, int centerZ,
                               int entityCount, int totalItems, int score, AABB bounds) {
    }

    private static final class HistoryEntry {
        private final String key;
        private final String type;
        private final int x;
        private final int y;
        private final int z;
        private final int count;
        private final int total;
        private final String detail;
        private final int score;
        private final long timestamp;

        private HistoryEntry(String key, String type, int x, int y, int z,
                             int count, int total, String detail, int score, long timestamp) {
            this.key = key;
            this.type = type;
            this.x = x;
            this.y = y;
            this.z = z;
            this.count = count;
            this.total = total;
            this.detail = detail;
            this.score = score;
            this.timestamp = timestamp;
        }
    }
}
