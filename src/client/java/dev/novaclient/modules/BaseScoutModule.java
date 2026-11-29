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
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Local scouting helpers. This module only analyses entities, sounds and block events
 * already delivered to / tracked by the client. It never requests chunks or server data.
 */
public final class BaseScoutModule implements ClientModule {
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final int CLUSTER_EDGE = 8;
    private static final long SIGNAL_MARKER_LIFETIME_MS = 15_000L;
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
    private final BooleanSetting blockEventScanner = new BooleanSetting(
            "block_event_scanner", "Piston-/Container-Blockevents", true
    );
    private final BooleanSetting pistonBlockEvents = new BooleanSetting(
            "piston_block_events", "Piston-Bewegungsereignisse", true
    );
    private final BooleanSetting containerBlockEvents = new BooleanSetting(
            "container_block_events", "Truhen-/Shulker-Ereignisse", true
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
            "alert_threshold", "Benachrichtigung ab Score", 85.0, 1.0, 100.0, 1.0
    );
    private final NumberSetting historyDays = new NumberSetting(
            "history_days", "Historie aufbewahren (Tage)", 7.0, 1.0, 30.0, 1.0
    );
    private final NumberSetting maximumHistory = new NumberSetting(
            "maximum_history", "Maximale Fund-Einträge", 200.0, 10.0, 1000.0, 10.0
    );
    private final BooleanSetting showMarkers = new BooleanSetting(
            "show_markers", "Fundstellen markieren", true
    );
    private final ChoiceSetting markerColor = new ChoiceSetting(
            "marker_color", "Marker-Farbe", "Cyan",
            List.of("Cyan", "Rot", "Grün", "Gelb", "Orange", "Violett", "Weiß")
    );
    private final ChoiceSetting markerStyle = new ChoiceSetting(
            "marker_style", "Marker-Stil", "Position + Chunk",
            List.of("Position + Chunk", "Nur Position", "Nur Chunk")
    );
    private final NumberSetting markerLineWidth = new NumberSetting(
            "marker_line_width", "Marker-Linienstärke", 3.0, 1.0, 6.0, 0.5
    );
    private final NumberSetting markerFillOpacity = new NumberSetting(
            "marker_fill_opacity", "Marker-Füllung (%)", 28.0, 5.0, 80.0, 5.0
    );
    private final BooleanSetting markerPillar = new BooleanSetting(
            "marker_pillar", "Positions-Säule anzeigen", true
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
    private final Map<String, Long> recentAlerts = new HashMap<>();
    private final Map<ClusterKey, ObservationState> observations = new HashMap<>();
    private final Map<String, SignalMarker> liveSignalMarkers = new LinkedHashMap<>();
    private volatile List<ItemCluster> currentClusters = List.of();
    private volatile List<SignalMarker> currentSignals = List.of();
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
        return "Lokale Item-Cluster-Analyse sowie empfangene Sound-/Blockevents";
    }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(
                itemClusterScanner,
                redstoneSoundScanner,
                pistonSounds,
                switchSounds,
                deviceSounds,
                blockEventScanner,
                pistonBlockEvents,
                containerBlockEvents,
                scanIntervalUnit,
                scanInterval,
                scanRadiusChunks,
                minimumItemEntities,
                minimumItemCount,
                alertThreshold,
                showMarkers,
                markerColor,
                markerStyle,
                markerLineWidth,
                markerFillOpacity,
                markerPillar,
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
        currentSignals = List.of();
    }

    private void onClientTick(Minecraft client) {
        if (!active || client.level == null || client.player == null) {
            currentClusters = List.of();
            currentSignals = List.of();
            return;
        }

        long now = System.currentTimeMillis();
        liveSignalMarkers.entrySet().removeIf(entry -> now - entry.getValue().timestamp > SIGNAL_MARKER_LIFETIME_MS);
        currentSignals = List.copyOf(liveSignalMarkers.values());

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
        long observationWindow = Math.max(15_000L, intervalInTicks() * 100L);
        observations.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > observationWindow * 2L);

        boolean historyChanged = false;
        for (ClusterAccumulator accumulator : accumulators.values()) {
            // Either many separate drops OR a large aggregate stack is a local activity hint.
            if (accumulator.entityCount < minEntities && accumulator.totalItems < minItems) {
                continue;
            }

            ObservationState observation = observations.computeIfAbsent(accumulator.key, key -> new ObservationState());
            if (now - observation.lastSeen <= observationWindow) {
                observation.consecutiveScans++;
            } else {
                observation.consecutiveScans = 1;
            }
            observation.lastSeen = now;

            ItemCluster cluster = accumulator.toCluster(minEntities, minItems, observation.consecutiveScans);
            found.add(cluster);
            String key = "items:" + accumulator.key.x + ":" + accumulator.key.y + ":" + accumulator.key.z;
            HistoryEntry previous = history.get(key);
            int previousScore = previous == null ? 0 : previous.score;
            String evidence = "Drops=" + cluster.entityCount + ", Items=" + cluster.totalItems
                    + ", Itemtypen=" + cluster.itemTypes + ", aufeinanderfolgende Scans="
                    + observation.consecutiveScans;
            recordHistory(key, "ITEM-CLUSTER", cluster.centerX, cluster.centerY, cluster.centerZ,
                    cluster.entityCount, cluster.totalItems, evidence, cluster.score, now, false);
            historyChanged = true;

            if (previousScore < alertThreshold.value().intValue()
                    && cluster.score >= alertThreshold.value().intValue()) {
                showNotification("Base Scout: auffälliger Item-Cluster " + cluster.score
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
        if (!active || !showMarkers.value()) return;
        int color = selectedMarkerColor();
        int fill = withAlpha(color, markerFillOpacity.value().intValue());
        float width = markerLineWidth.value().floatValue();
        String style = markerStyle.value();

        if (!"Nur Chunk".equals(style)) {
            for (ItemCluster cluster : currentClusters) {
                Gizmos.cuboid(cluster.bounds, GizmoStyle.strokeAndFill(color, width, fill));
                if (markerPillar.value()) {
                    AABB pillar = new AABB(
                            cluster.centerX + 0.36, cluster.centerY, cluster.centerZ + 0.36,
                            cluster.centerX + 0.64, cluster.centerY + 12.0, cluster.centerZ + 0.64
                    );
                    Gizmos.cuboid(pillar, GizmoStyle.strokeAndFill(color, Math.max(1.0F, width - 0.5F), fill));
                }
            }
            for (SignalMarker marker : currentSignals) {
                AABB point = new AABB(marker.x - 0.65, marker.y - 0.65, marker.z - 0.65,
                        marker.x + 0.65, marker.y + 0.65, marker.z + 0.65);
                Gizmos.cuboid(point, GizmoStyle.strokeAndFill(color, width, fill));
                if (markerPillar.value()) {
                    AABB pillar = new AABB(marker.x + 0.36, marker.y, marker.z + 0.36,
                            marker.x + 0.64, marker.y + 12.0, marker.z + 0.64);
                    Gizmos.cuboid(pillar, GizmoStyle.strokeAndFill(color, Math.max(1.0F, width - 0.5F), fill));
                }
            }
        }

        if (!"Nur Position".equals(style)) {
            for (ItemCluster cluster : currentClusters) {
                renderChunkOutline(cluster.centerX, cluster.centerY, cluster.centerZ, color, width);
            }
            for (SignalMarker marker : currentSignals) {
                renderChunkOutline(marker.x, marker.y, marker.z, color, width);
            }
        }
    }

    private void renderChunkOutline(int blockX, int blockY, int blockZ, int color, float width) {
        int chunkX = Math.floorDiv(blockX, 16);
        int chunkZ = Math.floorDiv(blockZ, 16);
        double y = blockY + 0.04;
        AABB outline = new AABB(chunkX * 16.0 + 0.04, y, chunkZ * 16.0 + 0.04,
                chunkX * 16.0 + 15.96, y + 0.025, chunkZ * 16.0 + 15.96);
        Gizmos.cuboid(outline, GizmoStyle.stroke(color, width));
    }

    private int selectedMarkerColor() {
        return switch (markerColor.value()) {
            case "Rot" -> 0xFFFF4B4B;
            case "Grün" -> 0xFF55EF85;
            case "Gelb" -> 0xFFFFFF55;
            case "Orange" -> 0xFFFFA43B;
            case "Violett" -> 0xFFB879FF;
            case "Weiß" -> 0xFFFFFFFF;
            default -> 0xFF49D7FF;
        };
    }

    private static int withAlpha(int argb, int opacityPercent) {
        int alpha = Math.max(5, Math.min(80, opacityPercent)) * 255 / 100;
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    /** Invoked before the SoundEngine applies volume/attenuation/start decisions. */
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
            label = "Piston-Sound: " + path;
        } else if (path.contains("lever") || path.contains("button") || path.contains("pressure_plate")) {
            if (!switchSounds.value()) return;
            label = "Schalter-Sound: " + path;
        } else if (path.contains("dispenser") || path.contains("dropper") || path.contains("observer")
                || path.contains("repeater") || path.contains("comparator") || path.contains("redstone_torch")) {
            if (!deviceSounds.value()) return;
            label = "Redstone-Sound: " + path;
        } else {
            return;
        }

        registerSignal("sound:" + id + ":" + coarse(sound.getX()) + ":" + coarse(sound.getY())
                        + ":" + coarse(sound.getZ()),
                "REDSTONE-SOUND", label, sound.getX(), sound.getY(), sound.getZ(), 45, 2_500L);
    }

    /** Called at ClientPacketListener.handleBlockEvent HEAD, before the event animation/audio path. */
    public static void captureBlockEvent(BlockPos pos, Block block, int eventType, int eventData) {
        BaseScoutModule current = instance;
        if (current == null || !current.active || !current.blockEventScanner.value()
                || pos == null || block == null) return;
        current.handleBlockEvent(pos, block, eventType, eventData);
    }

    private void handleBlockEvent(BlockPos pos, Block block, int eventType, int eventData) {
        String blockName = block.getDescriptionId().toLowerCase(Locale.ROOT);
        String label;
        String type;
        int signalScore;
        if (block == Blocks.PISTON || block == Blocks.STICKY_PISTON || blockName.contains("piston")) {
            if (!pistonBlockEvents.value()) return;
            label = "Piston-Blockevent";
            type = "PISTON-EVENT";
            signalScore = 60;
        } else if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.ENDER_CHEST
                || block == Blocks.SHULKER_BOX || block == Blocks.BARREL
                || blockName.contains("shulker_box")) {
            if (!containerBlockEvents.value()) return;
            label = "Container-Blockevent";
            type = "CONTAINER-EVENT";
            signalScore = 42;
        } else {
            return;
        }

        registerSignal("block-event:" + blockName + ":" + pos.getX() + ":" + pos.getY() + ":" + pos.getZ(),
                type, label + " (Typ " + eventType + ", Daten " + eventData + ")",
                pos.getX(), pos.getY(), pos.getZ(), signalScore, 2_000L);
    }

    private void registerSignal(String key, String type, String label,
                                double px, double py, double pz, int score, long cooldownMs) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        double dx = px - client.player.getX();
        double dy = py - client.player.getY();
        double dz = pz - client.player.getZ();
        // This is a local display/rate-limit guard, not an expanded receive radius.
        if ((dx * dx + dy * dy + dz * dz) > (96.0 * 96.0)) return;

        int x = (int) Math.floor(px);
        int y = (int) Math.floor(py);
        int z = (int) Math.floor(pz);
        long now = System.currentTimeMillis();
        recentAlerts.entrySet().removeIf(entry -> now - entry.getValue() > 20_000L);
        long lastAlert = recentAlerts.getOrDefault(key, 0L);
        liveSignalMarkers.put(key, new SignalMarker(x, y, z, now));
        if (now - lastAlert < cooldownMs) {
            currentSignals = List.copyOf(liveSignalMarkers.values());
            return;
        }
        recentAlerts.put(key, now);
        recordHistory(key, type, x, y, z, 1, 1, label, score, now, true);
        currentSignals = List.copyOf(liveSignalMarkers.values());
        showNotification("Base Scout: " + label + " bei " + x + " / " + y + " / " + z, now);
    }

    private static int coarse(double value) {
        return Math.floorDiv((int) Math.floor(value), 2);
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
                    String score = entry.score > 0 ? "  Signal " + entry.score + "/100" : "";
                    String itemStats = "ITEM-CLUSTER".equals(entry.type)
                            ? "  " + entry.count + " Drops / " + entry.total + " Items" : "";
                    return entry.type + "  " + entry.x + " / " + entry.y + " / " + entry.z
                            + itemStats + score + "  •  " + entry.detail;
                })
                .toList();
    }

    public void clearHistory() {
        history.clear();
        observations.clear();
        liveSignalMarkers.clear();
        currentClusters = List.of();
        currentSignals = List.of();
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
        return active ? "BASE SCOUT  •  Cluster: " + currentClusters.size()
                + "  •  Signale: " + currentSignals.size() + "  •  Verlauf: " + history.size() : "";
    }

    private static final class ClusterAccumulator {
        private final ClusterKey key;
        private final Set<Item> uniqueItems = new HashSet<>();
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
            uniqueItems.add(item.getItem().getItem());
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

        private ItemCluster toCluster(int minEntities, int minItems, int consecutiveScans) {
            int centerX = (int) Math.round(sumX / entityCount);
            int centerY = (int) Math.round(sumY / entityCount);
            int centerZ = (int) Math.round(sumZ / entityCount);
            double entitySignal = Math.min(1.0, entityCount / (Math.max(1.0, minEntities) * 1.5));
            double itemSignal = Math.min(1.0, totalItems / (Math.max(1.0, minItems) * 1.5));
            double persistenceSignal = Math.min(1.0, consecutiveScans / 5.0);
            double varietySignal = Math.min(1.0, uniqueItems.size() / 4.0);
            int score = (int) Math.round(100.0 * (
                    0.35 * entitySignal + 0.25 * itemSignal
                            + 0.25 * persistenceSignal + 0.15 * varietySignal
            ));
            AABB bounds = new AABB(
                    minX - 0.7, minY - 0.25, minZ - 0.7,
                    maxX + 0.7, maxY + 1.0, maxZ + 0.7
            );
            return new ItemCluster(centerX, centerY, centerZ, entityCount, totalItems,
                    uniqueItems.size(), Math.max(1, Math.min(100, score)), bounds);
        }
    }

    private static final class ObservationState {
        private int consecutiveScans;
        private long lastSeen;
    }

    private record ClusterKey(int x, int y, int z) {
    }

    private record ItemCluster(int centerX, int centerY, int centerZ,
                               int entityCount, int totalItems, int itemTypes, int score, AABB bounds) {
    }

    private record SignalMarker(int x, int y, int z, long timestamp) {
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
