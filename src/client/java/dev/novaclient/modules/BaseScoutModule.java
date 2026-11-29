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
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Base Scout analyses only data already present on the client. Chunk scans use getChunkNow
 * and skip absent chunks; no chunk forcing, packet probing or server access is used.
 * Block provenance is unavailable in vanilla client chunk data, so all "player-built" labels
 * are evidence-based heuristics, never a definitive claim.
 */
public final class BaseScoutModule implements ClientModule {
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final int CLUSTER_EDGE = 12;
    private static final long SIGNAL_MARKER_LIFETIME_MS = 15_000L;
    // Keep scoring evidence longer than the visible marker: a large radius is scanned in batches.
    private static final long CHUNK_EVENT_EVIDENCE_LIFETIME_MS = 120_000L;
    private static final long LOCAL_DROP_SUPPRESSION_MS = 60_000L;
    private static final int MAX_LOCAL_PLACEMENT_MARKERS = 50_000;
    private static final int MAX_EVIDENCE_MARKERS_PER_CHUNK = 48;
    private static volatile BaseScoutModule instance;

    private final BooleanSetting itemClusterScanner = new BooleanSetting("item_cluster_scanner", "Item-Cluster-Scanner", true);
    private final BooleanSetting blockPatternScanner = new BooleanSetting("block_pattern_scanner", "Blockmuster-Scanner", true);
    private final BooleanSetting storageDetector = new BooleanSetting("storage_detector", "Storage Detector", true);
    private final BooleanSetting redstoneSoundScanner = new BooleanSetting("redstone_sound_scanner", "Redstone-Sounds erkennen", true);
    private final BooleanSetting pistonSounds = new BooleanSetting("piston_sounds", "Pistons", true);
    private final BooleanSetting switchSounds = new BooleanSetting("switch_sounds", "Lever / Buttons / Plates", true);
    private final BooleanSetting deviceSounds = new BooleanSetting("device_sounds", "Dispenser / Dropper / Observer", true);
    private final BooleanSetting blockEventScanner = new BooleanSetting("block_event_scanner", "Empfangene Blockevents", true);
    private final BooleanSetting blockStateUpdateScanner = new BooleanSetting("block_state_update_scanner", "Frühe Blockzustands-Updates", true);
    private final BooleanSetting pistonBlockEvents = new BooleanSetting("piston_block_events", "Piston-Bewegungsereignisse", true);
    private final BooleanSetting containerBlockEvents = new BooleanSetting("container_block_events", "Truhen-/Shulker-Ereignisse", true);

    private final BooleanSetting scanAllLoadedChunks = new BooleanSetting("scan_all_loaded_chunks", "Client-geladene Chunks im Umkreis scannen", true);
    private final ChoiceSetting scanIntervalUnit = new ChoiceSetting("scan_interval_unit", "Intervall-Einheit", "Sekunden", List.of("Sekunden", "Ticks"));
    private final NumberSetting scanInterval = new NumberSetting("scan_interval", "Scan-Intervall", 1.0, 1.0, 1200.0, 1.0);
    private final NumberSetting scanRadiusChunks = new NumberSetting("scan_radius_chunks", "Manueller Radius (Chunks)", 8.0, 1.0, 32.0, 1.0);
    private final NumberSetting chunksPerCycle = new NumberSetting("chunks_per_cycle", "Chunks pro Scan-Schritt", 24.0, 1.0, 64.0, 1.0);
    private final NumberSetting minimumItemEntities = new NumberSetting("minimum_item_entities", "Mindestens Item-Entities", 12.0, 2.0, 100.0, 1.0);
    private final NumberSetting minimumItemCount = new NumberSetting("minimum_item_count", "Mindestens Items gesamt", 32.0, 2.0, 512.0, 2.0);
    private final NumberSetting alertThreshold = new NumberSetting("alert_threshold", "Mindestscore für Marker und Meldungen", 97.0, 1.0, 100.0, 1.0);
    private final NumberSetting minimumStorageContainers = new NumberSetting("minimum_storage_containers", "Mindestens Storage-Container", 4.0, 4.0, 16.0, 1.0);
    private final BooleanSetting ignoreOwnActions = new BooleanSetting("ignore_own_actions", "Eigene Platzierungen/Drops ignorieren", true);
    private final BooleanSetting allowAuthorizedMultiplayer = new BooleanSetting("authorized_multiplayer", "Auf freigegebenen Servern aktivieren", false);
    private final BooleanSetting showMarkers = new BooleanSetting("show_markers", "Fundstellen markieren", true);
    private final BooleanSetting markersThroughWalls = new BooleanSetting("markers_through_walls", "Marker durch Wände (nur erlaubt)", true);
    private final ChoiceSetting markerColor = new ChoiceSetting("marker_color", "Marker-Farbe", "Cyan", List.of("Cyan", "Rot", "Grün", "Gelb", "Orange", "Violett", "Weiß"));
    private final ChoiceSetting markerStyle = new ChoiceSetting("marker_style", "Marker-Stil", "Position + Chunk", List.of("Position + Chunk", "Nur Position", "Nur Chunk"));
    private final NumberSetting markerLineWidth = new NumberSetting("marker_line_width", "Marker-Linienstärke", 3.0, 1.0, 6.0, 0.5);
    private final NumberSetting markerFillOpacity = new NumberSetting("marker_fill_opacity", "Marker-Füllung (%)", 32.0, 5.0, 85.0, 5.0);
    private final BooleanSetting markerPillar = new BooleanSetting("marker_pillar", "Positions-Säule anzeigen", true);
    private final NumberSetting historyDays = new NumberSetting("history_days", "Historie aufbewahren (Tage)", 7.0, 1.0, 30.0, 1.0);
    private final NumberSetting maximumHistory = new NumberSetting("maximum_history", "Maximale Fund-Einträge", 200.0, 10.0, 1000.0, 10.0);
    private final ActionSetting openHistory = new ActionSetting("open_history", "Fundhistorie", "Historie öffnen", this::openHistory);
    private final ActionSetting clearHistory = new ActionSetting("clear_history", "Gesamte Fundhistorie", "Historie löschen", this::clearHistory);

    private final Path historyFile = FabricLoader.getInstance().getConfigDir().resolve("nova_client").resolve("base_scout_history.properties");
    private final Map<String, HistoryEntry> history = new LinkedHashMap<>();
    private final Map<String, Long> recentAlerts = new HashMap<>();
    private final Map<ClusterKey, ObservationState> itemObservations = new HashMap<>();
    private final Map<String, ObservationState> chunkSweepObservations = new HashMap<>();
    private final Map<String, ChunkCandidate> chunkCandidates = new LinkedHashMap<>();
    private final Map<String, SignalMarker> liveSignalMarkers = new LinkedHashMap<>();
    private final Map<String, SignalMarker> recentChunkSignals = new HashMap<>();
    private final Map<BlockPos, Long> locallyPlacedBlocks = new LinkedHashMap<>();
    private final List<LocalDrop> recentLocalDrops = new ArrayList<>();
    private final Deque<ChunkPos> scanQueue = new ArrayDeque<>();

    private volatile List<ItemCluster> currentClusters = List.of();
    private volatile List<ChunkCandidate> currentChunkCandidates = List.of();
    private volatile List<SignalMarker> currentSignals = List.of();
    private volatile boolean active;
    private int ticksSinceScan;
    private int scanCenterX = Integer.MIN_VALUE;
    private int scanCenterZ = Integer.MIN_VALUE;
    private int scanRadius = -1;
    private int scanSweep;
    private int chunksScannedInSweep;
    private volatile String notification = "";
    private volatile long notificationUntil;
    private String currentDimension = "";
    private Object currentLevelIdentity;

    public BaseScoutModule() {
        instance = this;
        loadHistory();
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        LevelExtractionEvents.END_EXTRACTION.register(context -> renderMarkers());
    }

    @Override public String id() { return "base_scout"; }
    @Override public String name() { return "Base Scout"; }
    @Override public String description() { return "Kontextbasierte Analyse geladener Chunks, Item-Cluster und empfangener Ereignisse"; }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(
                // Frequently changed visual controls are first so they are visible immediately.
                showMarkers, markerColor, markerStyle, markerPillar, markersThroughWalls,
                alertThreshold, minimumStorageContainers, markerLineWidth, markerFillOpacity,
                scanAllLoadedChunks, scanIntervalUnit, scanInterval, scanRadiusChunks, chunksPerCycle,
                itemClusterScanner, blockPatternScanner, storageDetector,
                redstoneSoundScanner, pistonSounds, switchSounds, deviceSounds,
                blockEventScanner, blockStateUpdateScanner, pistonBlockEvents, containerBlockEvents,
                minimumItemEntities, minimumItemCount, ignoreOwnActions, allowAuthorizedMultiplayer,
                historyDays, maximumHistory, openHistory, clearHistory
        );
    }

    @Override
    public void onEnable(ModuleContext context) {
        active = true;
        ticksSinceScan = 0;
        resetScanQueue();
    }

    @Override
    public void onDisable(ModuleContext context) {
        active = false;
        currentClusters = List.of();
        currentChunkCandidates = List.of();
        currentSignals = List.of();
        scanQueue.clear();
    }

    private void onClientTick(Minecraft client) {
        if (!active || client.level == null || client.player == null) {
            currentClusters = List.of();
            currentChunkCandidates = List.of();
            currentSignals = List.of();
            return;
        }
        if (!client.hasSingleplayerServer() && !allowAuthorizedMultiplayer.value()) {
            currentClusters = List.of();
            currentChunkCandidates = List.of();
            currentSignals = List.of();
            return;
        }

        String dimension = client.level.dimension().identifier().toString();
        if (client.level != currentLevelIdentity || !dimension.equals(currentDimension)) {
            currentLevelIdentity = client.level;
            currentDimension = dimension;
            clearLiveScanState();
            // Own-action markers are session-local and must never leak across world instances.
            locallyPlacedBlocks.clear();
            recentLocalDrops.clear();
        }

        long now = System.currentTimeMillis();
        liveSignalMarkers.entrySet().removeIf(entry -> now - entry.getValue().timestamp > SIGNAL_MARKER_LIFETIME_MS);
        recentChunkSignals.entrySet().removeIf(entry -> now - entry.getValue().timestamp > CHUNK_EVENT_EVIDENCE_LIFETIME_MS);
        recentLocalDrops.removeIf(drop -> now - drop.timestamp > LOCAL_DROP_SUPPRESSION_MS);
        recentAlerts.entrySet().removeIf(entry -> now - entry.getValue() > 30_000L);
        pruneHistory(now);
        currentSignals = List.copyOf(liveSignalMarkers.values());

        ticksSinceScan++;
        if (ticksSinceScan >= intervalInTicks()) {
            ticksSinceScan = 0;
            if (itemClusterScanner.value()) scanItemClusters(client, now);
            if (blockPatternScanner.value() || storageDetector.value()) scanNextChunkBatch(client, now);
        }
    }

    private boolean isAllowedWorld(Minecraft client) {
        return client.hasSingleplayerServer() || allowAuthorizedMultiplayer.value();
    }

    private int intervalInTicks() {
        int configured = Math.max(1, scanInterval.value().intValue());
        return "Sekunden".equals(scanIntervalUnit.value()) ? Math.max(20, configured * 20) : configured;
    }

    private void clearLiveScanState() {
        scanQueue.clear();
        chunkCandidates.clear();
        chunkSweepObservations.clear();
        itemObservations.clear();
        currentClusters = List.of();
        currentChunkCandidates = List.of();
        liveSignalMarkers.clear();
        recentChunkSignals.clear();
        currentSignals = List.of();
        scanCenterX = Integer.MIN_VALUE;
        scanCenterZ = Integer.MIN_VALUE;
        scanRadius = -1;
    }

    private void resetScanQueue() {
        scanQueue.clear();
        scanCenterX = Integer.MIN_VALUE;
        scanCenterZ = Integer.MIN_VALUE;
        scanRadius = -1;
    }

    private void rebuildScanQueue(Minecraft client, int centerX, int centerZ, int radius) {
        scanQueue.clear();
        List<ChunkPos> chunks = new ArrayList<>((radius * 2 + 1) * (radius * 2 + 1));
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) chunks.add(new ChunkPos(centerX + dx, centerZ + dz));
        }
        chunks.sort(Comparator.comparingLong(pos -> {
            long dx = (long) pos.x() - centerX;
            long dz = (long) pos.z() - centerZ;
            return dx * dx + dz * dz;
        }));
        scanQueue.addAll(chunks);
        scanCenterX = centerX;
        scanCenterZ = centerZ;
        scanRadius = radius;
        chunksScannedInSweep = 0;
        scanSweep++;
    }

    private void scanNextChunkBatch(Minecraft client, long now) {
        int playerChunkX = client.player.chunkPosition().x();
        int playerChunkZ = client.player.chunkPosition().z();
        int configuredRadius = scanRadiusChunks.value().intValue();
        // Scan a square covering the effective client view area plus a small cache margin.
        // getChunkNow only returns a chunk already present in the client cache; it never loads or generates one.
        int radius = scanAllLoadedChunks.value()
                ? Math.min(32, Math.max(configuredRadius, client.options.getEffectiveRenderDistance() + 2))
                : configuredRadius;
        if (scanQueue.isEmpty() || Math.abs(playerChunkX - scanCenterX) > Math.max(3, radius / 2)
                || Math.abs(playerChunkZ - scanCenterZ) > Math.max(3, radius / 2) || radius != scanRadius) {
            rebuildScanQueue(client, playerChunkX, playerChunkZ, radius);
        }

        int budget = chunksPerCycle.value().intValue();
        for (int i = 0; i < budget && !scanQueue.isEmpty(); i++) {
            ChunkPos pos = scanQueue.removeFirst();
            ChunkAccess chunk = client.level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk != null) {
                ChunkCandidate candidate = analyseChunk(chunk, client, pos.x(), pos.z(), now);
                String key = chunkKey(pos.x(), pos.z());
                if (candidate == null) {
                    chunkCandidates.remove(key);
                } else {
                    ObservationState observation = chunkSweepObservations.computeIfAbsent(key, ignored -> new ObservationState());
                    if (observation.lastSeen == scanSweep - 1) observation.consecutiveScans++;
                    else observation.consecutiveScans = 1;
                    observation.lastSeen = scanSweep;
                    int persistenceBonus = Math.min(8, Math.max(0, observation.consecutiveScans - 1) * 3);
                    candidate = candidate.withScore(Math.min(100, candidate.score + persistenceBonus),
                            observation.consecutiveScans, scanSweep);
                    ChunkCandidate old = chunkCandidates.put(key, candidate);
                    recordChunkCandidate(candidate, old, now);
                }
            }
            chunksScannedInSweep++;
        }

        if (scanQueue.isEmpty()) {
            int lastCompletedSweep = scanSweep;
            chunkCandidates.entrySet().removeIf(entry -> entry.getValue().lastSeenSweep < lastCompletedSweep - 1);
            chunkSweepObservations.entrySet().removeIf(entry -> entry.getValue().lastSeen < lastCompletedSweep - 2);
            currentChunkCandidates = chunkCandidates.values().stream()
                    .sorted(Comparator.comparingInt(ChunkCandidate::score).reversed())
                    .limit(128)
                    .toList();
        } else {
            currentChunkCandidates = chunkCandidates.values().stream()
                    .sorted(Comparator.comparingInt(ChunkCandidate::score).reversed())
                    .limit(128)
                    .toList();
        }
    }

    private ChunkCandidate analyseChunk(ChunkAccess chunk, Minecraft client, int chunkX, int chunkZ, long now) {
        ChunkStats stats = new ChunkStats(chunkX, chunkZ);
        if (blockPatternScanner.value() || storageDetector.value()) {
            chunk.findBlocks(state -> isInterestingBlock(state.getBlock()), (pos, state) -> {
                if (ignoreOwnActions.value() && isLocallyPlaced(pos)) return;
                Block block = state.getBlock();
                SignalType signalType = classifyBlock(block);
                // Keep the two scan switches independent: disabling the storage detector must
                // not keep storage blocks active through the general block-pattern scanner.
                if (signalType == SignalType.STORAGE && !storageDetector.value()) return;
                if (signalType != SignalType.STORAGE && !blockPatternScanner.value()) return;
                int surfaceY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX() & 15, pos.getZ() & 15);
                int depth = BaseScoutScoring.depthBelowSurface(surfaceY, pos.getY());
                stats.add(pos.immutable(), block, signalType, depth);
            });
        }
        if (stats.totalSignals == 0) return null;

        // A couple of chests are normal in spawner rooms, dungeons and generated mineshafts.
        // Ender chests are excluded at classification time and never contribute to this gate.
        // High-value dropped loot is handled independently by the item scanner; it does not
        // bypass this four-container minimum for block-based base candidates.
        int minimumContainers = minimumStorageContainers.value().intValue();
        if (!BaseScoutScoring.passesMinimumStorageGate(stats.storage, minimumContainers)) {
            return null;
        }

        boolean hasStructureMetadata = !chunk.getAllStarts().isEmpty();
        boolean hasStructureReferences = chunk.getAllReferences().values().stream().anyMatch(set -> !set.isEmpty());
        boolean mineshaftContext = hasMineshaftContext(chunk, client);
        int recentEvents = countRecentEventsInChunk(chunkX, chunkZ, now);
        int rawScore = calculateChunkScore(stats, hasStructureMetadata, hasStructureReferences, recentEvents);
        if (mineshaftContext) {
            rawScore = BaseScoutScoring.applyMineshaftContextPenalty(rawScore,
                    stats.storage, stats.utilities, stats.redstone, stats.rareValuable,
                    stats.averageRareValuableDepth(), stats.buildingTypes.size());
        }
        // No score floor is added for containers: a candidate must earn its score from
        // corroborating evidence, and the marker threshold is applied separately below.

        BlockPos focus = stats.focusPosition(client.player.blockPosition());
        String provenance = mineshaftContext
                ? "generierter Minenschacht-Kontext (stark abgewertet; Herkunft einzelner Blöcke unbekannt)"
                : hasStructureMetadata
                    ? "Weltgenerierungs-Metadaten in der Nähe (Blockherkunft unbekannt)"
                    : hasStructureReferences
                        ? "Referenz zu möglicher Weltgenerierungsstruktur (Blockherkunft unbekannt)"
                        : stats.buildingTypes.size() >= 3 && stats.storage >= 2 && stats.averageDepth() >= 6.0
                            ? "spielergebautes Muster möglich (heuristisch)"
                            : "Herkunft unklar";
        String detail = "Storage-Container=" + stats.storage + ", Werkbänke=" + stats.utilities
                + ", Redstone=" + stats.redstone + ", Wertblöcke=" + stats.valuable
                + " (seltene=" + stats.rareValuable + "), Baumaterial=" + stats.building
                + ", Baustofftypen=" + stats.buildingTypes.size()
                + ", mittlere Tiefe=" + Math.round(stats.averageDepth())
                + ", Tiefe seltener Wertblöcke=" + Math.round(stats.averageRareValuableDepth())
                + " Blöcke, empfangene Interaktionsereignisse=" + recentEvents
                + (mineshaftContext ? ", Minenschacht-Kontext erkannt" : "") + ", " + provenance
                + (recentEvents > 0 ? ", kürzlich Aktivität empfangen" : ", keine aktuellen Aktivitätsdaten (Raid-Status unbekannt)");
        return new ChunkCandidate(chunkX, chunkZ, focus.getX(), focus.getY(), focus.getZ(),
                rawScore, stats.totalSignals, stats.storage, stats.valuable, detail,
                hasStructureMetadata || hasStructureReferences, now, scanSweep);
    }

    /**
     * Detects a generated mineshaft from structure starts/references already present in this
     * client chunk. It is negative context only; it does not request or inspect other chunks.
     */
    private static boolean hasMineshaftContext(ChunkAccess chunk, Minecraft client) {
        try {
            Registry<Structure> structures = client.level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            for (StructureStart start : chunk.getAllStarts().values()) {
                if (start != null && start.isValid() && isMineshaftStructure(structures, start.getStructure())) {
                    return true;
                }
            }
            for (Structure structure : chunk.getAllReferences().keySet()) {
                if (isMineshaftStructure(structures, structure)) return true;
            }
        } catch (RuntimeException exception) {
            NovaClient.LOGGER.fine("Could not inspect local structure registry for Base Scout: " + exception.getMessage());
        }
        return false;
    }

    private static boolean isMineshaftStructure(Registry<Structure> registry, Structure structure) {
        if (structure == null) return false;
        Identifier id = registry.getKey(structure);
        if (id == null) return false;
        String path = id.getPath();
        return path.equals("mineshaft") || path.equals("mineshaft_mesa");
    }

    /** Evidence score, not a probability. It weighs block type, depth and context. */
    private int calculateChunkScore(ChunkStats stats, boolean structureMetadata,
                                    boolean structureReferences, int recentEvents) {
        return BaseScoutScoring.chunkScore(stats.storage, stats.utilities, stats.redstone,
                stats.valuable, stats.rareValuable, stats.building, stats.buildingTypes.size(),
                stats.averageDepth(), stats.averageRareValuableDepth(),
                structureMetadata, structureReferences, recentEvents);
    }

    private int countRecentEventsInChunk(int chunkX, int chunkZ, long now) {
        int count = 0;
        for (SignalMarker marker : recentChunkSignals.values()) {
            if (now - marker.timestamp <= CHUNK_EVENT_EVIDENCE_LIFETIME_MS
                    && Math.floorDiv(marker.x, 16) == chunkX
                    && Math.floorDiv(marker.z, 16) == chunkZ) {
                count++;
            }
        }
        return count;
    }

    private static boolean isInterestingBlock(Block block) {
        return classifyBlock(block) != SignalType.NONE;
    }

    private static SignalType classifyBlock(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (BaseScoutScoring.isIgnoredNaturalTerrainPath(path)) return SignalType.NONE;

        if (path.equals("ender_chest")) return SignalType.NONE;
        if (BaseScoutScoring.isCountedStorageContainerPath(path)) return SignalType.STORAGE;
        if (path.equals("furnace") || path.equals("blast_furnace") || path.equals("smoker")
                || path.equals("brewing_stand")) return SignalType.UTILITY;

        if (path.equals("diamond_block") || path.equals("emerald_block") || path.equals("netherite_block")
                || path.equals("beacon") || path.equals("gold_block") || path.equals("iron_block")
                || path.equals("copper_block")) return SignalType.VALUABLE;

        if (path.equals("piston") || path.equals("sticky_piston") || path.equals("observer")
                || path.equals("redstone_wire") || path.equals("repeater") || path.equals("comparator")
                || path.equals("lever") || path.equals("redstone_block") || path.equals("redstone_torch")
                || path.equals("target") || path.equals("daylight_detector") || path.equals("redstone_lamp")
                || path.equals("tripwire_hook") || path.equals("tripwire")) return SignalType.REDSTONE;

        if (path.equals("crafting_table") || path.equals("enchanting_table") || path.equals("anvil")
                || path.equals("grindstone") || path.equals("smithing_table") || path.equals("cartography_table")
                || path.equals("fletching_table") || path.equals("loom") || path.equals("stonecutter")
                || path.equals("lectern")) return SignalType.UTILITY;

        // Registry identifiers are language-independent and cover dye/wood variants.
        if (path.contains("_concrete") || path.contains("_terracotta") || path.contains("_wool")
                || path.contains("_stained_glass") || path.contains("_planks") || path.contains("_bricks")
                || path.equals("bricks") || path.contains("_tiles") || path.contains("_stairs")
                || path.contains("_slab") || path.contains("_fence") || path.contains("_door")
                || path.contains("_trapdoor") || path.contains("_wall") || path.contains("_glass")
                || path.equals("glass") || path.equals("glass_pane") || path.contains("_carpet")
                || path.contains("_bed") || path.contains("_banner") || path.contains("_sign")
                || path.contains("_rail") || path.equals("rail") || path.equals("ladder")
                || path.equals("scaffolding") || path.equals("iron_bars") || path.equals("chain")
                || path.contains("lantern") || path.contains("torch") || path.equals("cobblestone")
                || path.equals("mossy_cobblestone")) return SignalType.BUILDING;

        return SignalType.NONE;
    }

    private static boolean isRareValuableBlock(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.equals("diamond_block") || path.equals("emerald_block")
                || path.equals("netherite_block") || path.equals("beacon");
    }

    private void recordChunkCandidate(ChunkCandidate candidate, ChunkCandidate previous, long now) {
        String key = "chunk:" + chunkKey(candidate.chunkX, candidate.chunkZ);
        int threshold = alertThreshold.value().intValue();
        int priorScore = previous == null ? 0 : previous.score;
        // Low-score candidates remain internal corroborating data only. They are neither
        // written as a found base nor eligible for visual markers/notifications.
        if (!BaseScoutScoring.meetsMarkerThreshold(candidate.score, threshold)) return;

        recordHistory(key, "CHUNK-CANDIDATE", candidate.x, candidate.y, candidate.z,
                candidate.signalCount, candidate.valuable + candidate.storage, candidate.detail,
                candidate.score, now, false);
        if (!BaseScoutScoring.meetsMarkerThreshold(priorScore, threshold)) {
            showNotification("Base Scout: auffälliger Chunk " + candidate.chunkX + " / " + candidate.chunkZ
                    + " – Score " + candidate.score + "/100", now);
            saveHistory();
        }
    }

    private void scanItemClusters(Minecraft client, long now) {
        int configuredRadius = scanRadiusChunks.value().intValue();
        int chunkRadius = scanAllLoadedChunks.value()
                ? Math.min(32, Math.max(configuredRadius, client.options.getEffectiveRenderDistance() + 2))
                : configuredRadius;
        int playerChunkX = client.player.chunkPosition().x();
        int playerChunkZ = client.player.chunkPosition().z();
        Map<ClusterKey, ClusterAccumulator> accumulators = new HashMap<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || item.isRemoved() || !item.isAlive()) continue;
            if (ignoreOwnActions.value() && isOwnDrop(item, client, now)) continue;
            int blockX = (int) Math.floor(item.getX());
            int blockY = (int) Math.floor(item.getY());
            int blockZ = (int) Math.floor(item.getZ());
            if (Math.abs((blockX >> 4) - playerChunkX) > chunkRadius
                    || Math.abs((blockZ >> 4) - playerChunkZ) > chunkRadius) continue;
            ClusterKey key = new ClusterKey(Math.floorDiv(blockX, CLUSTER_EDGE),
                    Math.floorDiv(blockY, CLUSTER_EDGE), Math.floorDiv(blockZ, CLUSTER_EDGE));
            accumulators.computeIfAbsent(key, ClusterAccumulator::new).add(item);
        }

        int minEntities = minimumItemEntities.value().intValue();
        int minItems = minimumItemCount.value().intValue();
        List<ItemCluster> found = new ArrayList<>();
        long observationWindow = Math.max(15_000L, intervalInTicks() * 100L);
        itemObservations.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > observationWindow * 2L);
        for (ClusterAccumulator accumulator : accumulators.values()) {
            int rareLootScore = accumulator.highValueLootScore();
            if (accumulator.entityCount < minEntities && accumulator.totalItems < minItems && rareLootScore == 0) continue;
            ObservationState observation = itemObservations.computeIfAbsent(accumulator.key, key -> new ObservationState());
            boolean sameObservationWindow = now - observation.lastSeen <= observationWindow;
            observation.consecutiveScans = sameObservationWindow ? observation.consecutiveScans + 1 : 1;
            if (!sameObservationWindow) {
                observation.growthScans = 0;
            } else if (accumulator.totalItems > observation.lastItemTotal) {
                observation.growthScans++;
            } else if (accumulator.totalItems < observation.lastItemTotal) {
                observation.growthScans = 0;
            }
            observation.lastItemTotal = accumulator.totalItems;
            observation.lastSeen = now;
            ItemCluster cluster = accumulator.toCluster(client, observation.consecutiveScans, observation.growthScans);
            // Do not paint ordinary dropped-item clutter as a base marker. Only persistent,
            // evidence-rich farm clusters or exceptional loot are surfaced visually.
            if (!BaseScoutScoring.shouldDisplayItemCluster(cluster.score, cluster.highValueScore)) continue;
            found.add(cluster);
            String key = "items:" + accumulator.key.x + ":" + accumulator.key.y + ":" + accumulator.key.z;
            HistoryEntry previous = history.get(key);
            int effectiveScore = BaseScoutScoring.effectiveItemClusterScore(cluster.score, cluster.highValueScore);
            int previousScore = previous == null ? 0 : previous.score;
            recordHistory(key, "ITEM-CLUSTER", cluster.centerX, cluster.centerY, cluster.centerZ,
                    cluster.entityCount, cluster.totalItems,
                    "Item-Entities=" + cluster.entityCount + ", Gesamtmenge=" + cluster.totalItems + ", Typen=" + cluster.itemTypes
                            + ", seltene Items=" + cluster.valuableItems + ", Farm-Drops=" + cluster.farmDropItems
                            + ", Tiefe=" + cluster.depth + ", Wachstums-Scans=" + cluster.growthScans
                            + (cluster.highValueScore > 0 ? ", High-Value-Loot-Score=" + cluster.highValueScore : "")
                            + ", möglicher Farm-/Drop-Cluster (heuristisch)",
                    effectiveScore, now, false);
            if (previousScore < alertThreshold.value().intValue() && effectiveScore >= alertThreshold.value().intValue()) {
                String findingType = cluster.highValueScore > 0 ? "High-Value Loot" : "Item-Cluster";
                showNotification("Base Scout: " + findingType + " " + effectiveScore + "/100 bei "
                        + cluster.centerX + " / " + cluster.centerY + " / " + cluster.centerZ, now);
                saveHistory();
            }
        }
        found.sort(Comparator.comparingInt((ItemCluster cluster) ->
                        BaseScoutScoring.effectiveItemClusterScore(cluster.score, cluster.highValueScore)).reversed()
                .thenComparing(Comparator.comparingInt(ItemCluster::entityCount).reversed()));
        currentClusters = List.copyOf(found);
    }

    private boolean isOwnDrop(ItemEntity item, Minecraft client, long now) {
        if (client.player != null && item.getOwner() == client.player) return true;
        Vec3 position = item.position();
        // The owner reference is the primary signal. This short, tight spatial fallback covers
        // servers that omit an owner on the item entity without hiding unrelated nearby loot.
        return recentLocalDrops.stream().anyMatch(drop -> now - drop.timestamp <= LOCAL_DROP_SUPPRESSION_MS
                && BaseScoutScoring.isWithinLocalDropSuppression(
                        drop.position.x - position.x, drop.position.y - position.y, drop.position.z - position.z));
    }

    private boolean isLocallyPlaced(BlockPos pos) {
        Long timestamp = locallyPlacedBlocks.get(pos);
        return timestamp != null;
    }

    /** Called by the client game-mode mixin after a block placement changed a target block. */
    public static void recordLocalPlace(BlockPos pos) {
        BaseScoutModule current = instance;
        if (current == null || pos == null) return;
        current.locallyPlacedBlocks.put(pos.immutable(), System.currentTimeMillis());
        while (current.locallyPlacedBlocks.size() > MAX_LOCAL_PLACEMENT_MARKERS) {
            BlockPos oldest = current.locallyPlacedBlocks.keySet().iterator().next();
            current.locallyPlacedBlocks.remove(oldest);
        }
    }

    /** Called before a local player drop; it suppresses nearby unowned item entities briefly. */
    public static void recordLocalDrop(double x, double y, double z) {
        BaseScoutModule current = instance;
        if (current == null) return;
        current.recentLocalDrops.add(new LocalDrop(new Vec3(x, y, z), System.currentTimeMillis()));
        if (current.recentLocalDrops.size() > 64) current.recentLocalDrops.remove(0);
    }

    private void renderMarkers() {
        if (!active || !showMarkers.value() || !isAllowedWorld(Minecraft.getInstance())) return;
        int color = selectedMarkerColor();
        int fill = withAlpha(color, markerFillOpacity.value().intValue());
        float width = markerLineWidth.value().floatValue();
        String style = markerStyle.value();
        boolean throughWalls = markersThroughWalls.value();
        int minimumMarkerScore = alertThreshold.value().intValue();

        if (!"Nur Chunk".equals(style)) {
            for (ChunkCandidate candidate : currentChunkCandidates) {
                if (!BaseScoutScoring.meetsMarkerThreshold(candidate.score, minimumMarkerScore)) continue;
                AABB point = new AABB(candidate.x - 0.65, candidate.y - 0.65, candidate.z - 0.65,
                        candidate.x + 0.65, candidate.y + 0.65, candidate.z + 0.65);
                GizmoProperties properties = Gizmos.cuboid(point, GizmoStyle.strokeAndFill(color, width, fill));
                if (throughWalls) properties.setAlwaysOnTop();
                if (markerPillar.value()) {
                    Minecraft levelClient = Minecraft.getInstance();
                    int bottomY = levelClient.level == null ? candidate.y - 64 : levelClient.level.getMinY();
                    int topY = levelClient.level == null ? candidate.y + 320 : levelClient.level.getMaxY();
                    AABB pillar = new AABB(candidate.x + 0.36, bottomY, candidate.z + 0.36,
                            candidate.x + 0.64, topY, candidate.z + 0.64);
                    GizmoProperties pillarProperties = Gizmos.cuboid(pillar,
                            GizmoStyle.strokeAndFill(color, Math.max(1.0F, width - 0.5F), fill));
                    if (throughWalls) pillarProperties.setAlwaysOnTop();
                }
                String label = candidate.score < 25 ? "Container-Hinweis" : "Base-Hinweis";
                Gizmos.billboardTextOverBlock(label + " " + candidate.score + "/100",
                        new BlockPos(candidate.x, candidate.y, candidate.z), 0, color, 0.8F);
            }
            for (ItemCluster cluster : currentClusters) {
                int effectiveScore = BaseScoutScoring.effectiveItemClusterScore(cluster.score, cluster.highValueScore);
                if (!BaseScoutScoring.meetsMarkerThreshold(effectiveScore, minimumMarkerScore)) continue;
                GizmoProperties properties = Gizmos.cuboid(cluster.bounds, GizmoStyle.strokeAndFill(color, width, fill));
                if (throughWalls) properties.setAlwaysOnTop();
                String itemLabel = cluster.highValueScore > 0 ? "High-Value Loot " : "Item-Cluster ";
                Gizmos.billboardTextOverBlock(itemLabel + effectiveScore + "/100",
                        new BlockPos(cluster.centerX, cluster.centerY, cluster.centerZ), 0, color, 0.8F);
            }
            for (SignalMarker marker : currentSignals) {
                if (!BaseScoutScoring.meetsMarkerThreshold(marker.score, minimumMarkerScore)) continue;
                AABB point = new AABB(marker.x - 0.55, marker.y - 0.55, marker.z - 0.55,
                        marker.x + 0.55, marker.y + 0.55, marker.z + 0.55);
                GizmoProperties properties = Gizmos.cuboid(point, GizmoStyle.strokeAndFill(color, width, fill));
                if (throughWalls) properties.setAlwaysOnTop();
            }
        }
        if (!"Nur Position".equals(style)) {
            for (ChunkCandidate candidate : currentChunkCandidates) {
                if (!BaseScoutScoring.meetsMarkerThreshold(candidate.score, minimumMarkerScore)) continue;
                renderChunkOutline(candidate.chunkX, candidate.chunkZ, candidate.y, color, width, throughWalls);
            }
            for (ItemCluster cluster : currentClusters) {
                if (!BaseScoutScoring.meetsMarkerThreshold(
                        BaseScoutScoring.effectiveItemClusterScore(cluster.score, cluster.highValueScore), minimumMarkerScore)) continue;
                renderChunkOutline(Math.floorDiv(cluster.centerX, 16), Math.floorDiv(cluster.centerZ, 16), cluster.centerY, color, width, throughWalls);
            }
        }
    }

    private void renderChunkOutline(int chunkX, int chunkZ, int y, int color, float width, boolean throughWalls) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        // A full-height chunk column makes underground findings visible from the surface.
        AABB outline = new AABB(chunkX * 16.0 + 0.04, client.level.getMinY(), chunkZ * 16.0 + 0.04,
                chunkX * 16.0 + 15.96, client.level.getMaxY(), chunkZ * 16.0 + 15.96);
        GizmoProperties properties = Gizmos.cuboid(outline, GizmoStyle.stroke(color, width));
        if (throughWalls) properties.setAlwaysOnTop();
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
        int alpha = Math.max(5, Math.min(85, opacityPercent)) * 255 / 100;
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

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
            label = "Redstone: " + path;
        } else return;
        registerSignal("sound:" + id + ":" + coarse(sound.getX()) + ":" + coarse(sound.getY()) + ":" + coarse(sound.getZ()),
                "REDSTONE-SOUND", label, sound.getX(), sound.getY(), sound.getZ(), 45, 2_500L);
    }

    public static void captureBlockEvent(BlockPos pos, Block block, int eventType, int eventData) {
        BaseScoutModule current = instance;
        if (current == null || !current.active || !current.blockEventScanner.value() || pos == null || block == null) return;
        current.handleBlockEvent(pos, block, eventType, eventData);
    }

    /** Capture a block update packet before vanilla applies the received state. */
    public static void captureBlockUpdate(BlockPos pos, BlockState receivedState) {
        BaseScoutModule current = instance;
        Minecraft client = Minecraft.getInstance();
        if (current == null || !current.active || !current.blockStateUpdateScanner.value()
                || client.level == null || pos == null || receivedState == null
                || !current.isAllowedWorld(client)) return;
        BlockState previousState = client.level.getBlockState(pos);
        if (previousState.equals(receivedState)) return;
        current.handleBlockStateUpdate(pos, previousState, receivedState);
    }

    private void handleBlockStateUpdate(BlockPos pos, BlockState before, BlockState after) {
        String beforePath = BuiltInRegistries.BLOCK.getKey(before.getBlock()).getPath();
        String afterPath = BuiltInRegistries.BLOCK.getKey(after.getBlock()).getPath();
        String path = afterPath;
        if (!isRedstoneOrStorageEventPath(path) && !isRedstoneOrStorageEventPath(beforePath)) return;
        if (path.equals("air")) path = beforePath;

        String label;
        int score;
        if (path.contains("piston")) {
            if (!pistonBlockEvents.value()) return;
            label = "Piston-Zustandsupdate";
            score = 58;
        } else if (path.contains("chest") || path.contains("barrel") || path.contains("shulker_box")) {
            if (!containerBlockEvents.value()) return;
            label = "Container-Zustandsupdate";
            score = 42;
        } else if (path.contains("lever") || path.contains("button") || path.contains("pressure_plate")) {
            if (!switchSounds.value()) return;
            label = "Schalter-Zustandsupdate";
            score = 38;
        } else {
            if (!deviceSounds.value()) return;
            label = "Redstone-Zustandsupdate";
            score = 40;
        }
        registerSignal("state:" + path + ":" + pos.getX() + ":" + pos.getY() + ":" + pos.getZ(),
                "BLOCK-STATE-UPDATE", label + " (" + path + ")", pos.getX(), pos.getY(), pos.getZ(), score, 1_500L);
    }

    private static boolean isRedstoneOrStorageEventPath(String path) {
        if (path == null || path.equals("ender_chest")) return false;
        return path.contains("piston") || path.contains("lever") || path.contains("button")
                || path.contains("pressure_plate") || path.contains("redstone") || path.contains("repeater")
                || path.contains("comparator") || path.contains("observer") || path.contains("dispenser")
                || path.contains("dropper") || path.equals("chest") || path.equals("trapped_chest")
                || path.equals("barrel") || path.contains("shulker_box");
    }

    private void handleBlockEvent(BlockPos pos, Block block, int eventType, int eventData) {
        String blockName = BuiltInRegistries.BLOCK.getKey(block).getPath().toLowerCase(Locale.ROOT);
        if (blockName.equals("ender_chest")) return;
        String label;
        String type;
        int signalScore;
        if (block == Blocks.PISTON || block == Blocks.STICKY_PISTON || blockName.contains("piston")) {
            if (!pistonBlockEvents.value()) return;
            label = "Piston-Blockevent";
            type = "PISTON-EVENT";
            signalScore = 60;
        } else if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST
                || block == Blocks.SHULKER_BOX || block == Blocks.BARREL || blockName.endsWith("_shulker_box")) {
            if (!containerBlockEvents.value()) return;
            label = "Container-Blockevent";
            type = "CONTAINER-EVENT";
            signalScore = 42;
        } else return;
        registerSignal("block-event:" + blockName + ":" + pos.getX() + ":" + pos.getY() + ":" + pos.getZ(),
                type, label + " (Typ " + eventType + ", Daten " + eventData + ")",
                pos.getX(), pos.getY(), pos.getZ(), signalScore, 2_000L);
    }

    private void registerSignal(String key, String type, String label, double px, double py, double pz, int score, long cooldownMs) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !isAllowedWorld(client)) return;
        double dx = px - client.player.getX();
        double dy = py - client.player.getY();
        double dz = pz - client.player.getZ();
        if (dx * dx + dy * dy + dz * dz > 96.0 * 96.0) return;
        int x = (int) Math.floor(px);
        int y = (int) Math.floor(py);
        int z = (int) Math.floor(pz);
        long now = System.currentTimeMillis();
        long lastAlert = recentAlerts.getOrDefault(key, 0L);
        SignalMarker marker = new SignalMarker(x, y, z, score, now);
        liveSignalMarkers.put(key, marker);
        recentChunkSignals.put(key, marker);
        // Bound memory use even if a busy redstone area produces many distinct events.
        if (recentChunkSignals.size() > 4096) {
            var iterator = recentChunkSignals.keySet().iterator();
            for (int removed = 0; removed < 1024 && iterator.hasNext(); removed++) {
                iterator.next();
                iterator.remove();
            }
        }
        if (now - lastAlert < cooldownMs) {
            currentSignals = List.copyOf(liveSignalMarkers.values());
            return;
        }
        recentAlerts.put(key, now);
        recordHistory(key, type, x, y, z, 1, 1, label, score, now, score >= alertThreshold.value().intValue());
        currentSignals = List.copyOf(liveSignalMarkers.values());
        if (BaseScoutScoring.meetsMarkerThreshold(score, alertThreshold.value().intValue())) {
            showNotification("Base Scout: " + label + " bei " + x + " / " + y + " / " + z, now);
        }
    }

    private static int coarse(double value) { return Math.floorDiv((int) Math.floor(value), 2); }
    private static String chunkKey(int x, int z) { return x + ":" + z; }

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
        while (history.size() > max) history.remove(history.keySet().iterator().next());
    }

    private void openHistory() { Minecraft.getInstance().gui.setScreen(new BaseScoutHistoryScreen(this)); }

    public List<String> historyLines() {
        pruneHistory(System.currentTimeMillis());
        saveHistory();
        return history.values().stream().sorted(Comparator.comparingLong((HistoryEntry entry) -> entry.timestamp).reversed())
                .map(entry -> entry.type + "  " + entry.x + " / " + entry.y + " / " + entry.z
                        + (entry.count > 1 ? "  " + entry.count + " Signale / " + entry.total + " Zusatzwerte" : "")
                        + (entry.score > 0 ? "  Score " + entry.score + "/100" : "") + "  •  " + entry.detail)
                .toList();
    }

    public void clearHistory() {
        history.clear();
        itemObservations.clear();
        chunkSweepObservations.clear();
        chunkCandidates.clear();
        currentClusters = List.of();
        currentChunkCandidates = List.of();
        liveSignalMarkers.clear();
        recentChunkSignals.clear();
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
                history.put(parts[0], new HistoryEntry(parts[0], parts[1], Integer.parseInt(parts[2]),
                        Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]),
                        Integer.parseInt(parts[6]), parts[7], score, timestamp));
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
            properties.setProperty("entry." + index++, String.join("|", entry.key, entry.type,
                    Integer.toString(entry.x), Integer.toString(entry.y), Integer.toString(entry.z),
                    Integer.toString(entry.count), Integer.toString(entry.total), detail,
                    Integer.toString(entry.score), Long.toString(entry.timestamp)));
        }
        try {
            Files.createDirectories(historyFile.getParent());
            try (OutputStream output = Files.newOutputStream(historyFile)) { properties.store(output, "Nova Client Base Scout local history"); }
        } catch (IOException exception) {
            NovaClient.LOGGER.warning("Could not save Base Scout history: " + exception.getMessage());
        }
    }

    public int historyCount() { return history.size(); }
    public int currentClusterCount() {
        int threshold = alertThreshold.value().intValue();
        int chunks = (int) currentChunkCandidates.stream()
                .filter(candidate -> BaseScoutScoring.meetsMarkerThreshold(candidate.score, threshold)).count();
        int items = (int) currentClusters.stream()
                .filter(cluster -> BaseScoutScoring.meetsMarkerThreshold(
                        BaseScoutScoring.effectiveItemClusterScore(cluster.score, cluster.highValueScore), threshold)).count();
        return chunks + items;
    }
    public static String globalHudNotification() { BaseScoutModule current = instance; return current == null ? "" : current.hudNotification(); }
    public static String globalHudStatus() { BaseScoutModule current = instance; return current == null ? "" : current.hudStatus(); }
    public String hudNotification() { return System.currentTimeMillis() < notificationUntil ? notification : ""; }
    public String hudStatus() {
        if (!active) return "";
        int threshold = alertThreshold.value().intValue();
        long visibleChunks = currentChunkCandidates.stream()
                .filter(candidate -> BaseScoutScoring.meetsMarkerThreshold(candidate.score, threshold)).count();
        long visibleItems = currentClusters.stream()
                .filter(cluster -> BaseScoutScoring.meetsMarkerThreshold(
                        BaseScoutScoring.effectiveItemClusterScore(cluster.score, cluster.highValueScore), threshold)).count();
        return "BASE SCOUT • Marker: " + visibleChunks + " Chunks / " + visibleItems + " Items • Verlauf: " + history.size()
                + " • Mindestscore: " + threshold
                + " • Scan: " + (scanAllLoadedChunks.value() ? "Client-Cache" : scanRadiusChunks.value().intValue() + " Chunks");
    }

    private enum SignalType { NONE, STORAGE, VALUABLE, REDSTONE, UTILITY, BUILDING }
    private record LocalDrop(Vec3 position, long timestamp) { }
    private static final class ObservationState {
        private int consecutiveScans;
        private int growthScans;
        private int lastItemTotal;
        private long lastSeen;
    }
    private record ClusterKey(int x, int y, int z) { }
    private record ItemCluster(int centerX, int centerY, int centerZ, int entityCount, int totalItems,
                               int itemTypes, int valuableItems, int farmDropItems, int depth,
                               int growthScans, int score, int highValueScore, AABB bounds) { }
    private record SignalMarker(int x, int y, int z, int score, long timestamp) { }
    private record ChunkCandidate(int chunkX, int chunkZ, int x, int y, int z, int score,
                                  int signalCount, int storage, int valuable, String detail,
                                  boolean structureMetadata, long timestamp, int lastSeenSweep) {
        ChunkCandidate withScore(int newScore, int observations, int sweep) {
            return new ChunkCandidate(chunkX, chunkZ, x, y, z, newScore, signalCount, storage, valuable,
                    detail + ", Beobachtungen=" + observations, structureMetadata, timestamp, sweep);
        }
    }

    private static final class ChunkStats {
        private final int chunkX;
        private final int chunkZ;
        private int storage;
        private int utilities;
        private int redstone;
        private int valuable;
        private int rareValuable;
        private int building;
        private int totalSignals;
        private long depthTotal;
        private int depthCount;
        private long rareValuableDepthTotal;
        private int rareValuableDepthCount;
        private final Set<Block> buildingTypes = new HashSet<>();
        private final List<BlockPos> positions = new ArrayList<>();
        private BlockPos bestPosition;
        private int bestPriority = -1;

        private ChunkStats(int chunkX, int chunkZ) { this.chunkX = chunkX; this.chunkZ = chunkZ; }
        private void add(BlockPos pos, Block block, SignalType type, int depth) {
            if (type == SignalType.NONE) return;
            totalSignals++;
            switch (type) {
                case STORAGE -> storage++;
                case UTILITY -> utilities++;
                case REDSTONE -> redstone++;
                case VALUABLE -> {
                    valuable++;
                    if (isRareValuableBlock(block)) {
                        rareValuable++;
                        rareValuableDepthTotal += depth;
                        rareValuableDepthCount++;
                    }
                }
                case BUILDING -> { building++; buildingTypes.add(block); }
                default -> { }
            }
            depthTotal += depth;
            depthCount++;
            int priority = switch (type) {
                case VALUABLE -> 5;
                case STORAGE -> 4;
                case REDSTONE -> 3;
                case UTILITY -> 2;
                case BUILDING -> 1;
                default -> 0;
            };
            if (priority > bestPriority) { bestPriority = priority; bestPosition = pos; }
            if (positions.size() < MAX_EVIDENCE_MARKERS_PER_CHUNK) positions.add(pos);
        }
        private double averageDepth() { return depthCount == 0 ? 0.0 : (double) depthTotal / depthCount; }
        private double averageRareValuableDepth() {
            return rareValuableDepthCount == 0 ? 0.0 : (double) rareValuableDepthTotal / rareValuableDepthCount;
        }
        private BlockPos focusPosition(BlockPos fallback) { return bestPosition == null ? fallback : bestPosition; }
    }

    private static final class ClusterAccumulator {
        private final ClusterKey key;
        private final Set<Item> uniqueItems = new HashSet<>();
        private int entityCount;
        private int totalItems;
        private int valuableItems;
        private int farmDropItems;
        private int commonItems;
        private int diamondItems;
        private int netheriteBlockItems;
        private int elytraCount;
        private int otherRareItems;
        private double sumX, sumY, sumZ;
        private double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        private double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        private ClusterAccumulator(ClusterKey key) { this.key = key; }
        private void add(ItemEntity item) {
            entityCount++;
            Item itemType = item.getItem().getItem();
            String itemPath = BuiltInRegistries.ITEM.getKey(itemType).getPath();
            ItemStackView stack = new ItemStackView(itemType, item.getItem().getCount(), itemPath);
            totalItems += stack.count;
            uniqueItems.add(stack.item);
            if (BaseScoutScoring.isValuableItemPath(stack.itemPath)) valuableItems += stack.count;
            if (stack.itemPath.equals("diamond")) diamondItems += stack.count;
            else if (stack.itemPath.equals("netherite_block")) netheriteBlockItems += stack.count;
            else if (stack.itemPath.equals("elytra")) elytraCount += stack.count;
            else if (stack.itemPath.equals("beacon") || stack.itemPath.equals("dragon_egg")
                    || stack.itemPath.equals("nether_star") || stack.itemPath.equals("enchanted_golden_apple")
                    || stack.itemPath.equals("diamond_block") || stack.itemPath.equals("emerald_block")) otherRareItems += stack.count;
            if (BaseScoutScoring.isFarmDropItemPath(stack.itemPath)) farmDropItems += stack.count;
            if (BaseScoutScoring.isCommonJunkItemPath(stack.itemPath)) commonItems += stack.count;
            sumX += item.getX(); sumY += item.getY(); sumZ += item.getZ();
            minX = Math.min(minX, item.getX()); minY = Math.min(minY, item.getY()); minZ = Math.min(minZ, item.getZ());
            maxX = Math.max(maxX, item.getX()); maxY = Math.max(maxY, item.getY()); maxZ = Math.max(maxZ, item.getZ());
        }
        private int highValueLootScore() {
            return BaseScoutScoring.highValueLootScore(diamondItems, netheriteBlockItems, elytraCount, otherRareItems);
        }
        private ItemCluster toCluster(Minecraft client, int consecutiveScans, int growthScans) {
            int centerX = (int) Math.round(sumX / entityCount);
            int centerY = (int) Math.round(sumY / entityCount);
            int centerZ = (int) Math.round(sumZ / entityCount);
            int surfaceY = client.level.getHeight(Heightmap.Types.WORLD_SURFACE, centerX, centerZ);
            int depth = BaseScoutScoring.depthBelowSurface(surfaceY, centerY);
            int highValueScore = highValueLootScore();
            int score = BaseScoutScoring.itemClusterScore(entityCount, totalItems, uniqueItems.size(),
                    valuableItems, farmDropItems, commonItems, consecutiveScans, depth, growthScans);
            score = Math.max(score, highValueScore);
            AABB bounds = new AABB(minX - 0.7, minY - 0.25, minZ - 0.7, maxX + 0.7, maxY + 1.0, maxZ + 0.7);
            return new ItemCluster(centerX, centerY, centerZ, entityCount, totalItems, uniqueItems.size(),
                    valuableItems, farmDropItems, depth, growthScans, Math.max(1, Math.min(100, score)), highValueScore, bounds);
        }

    }

    private record ItemStackView(Item item, int count, String itemPath) { }

    private static final class HistoryEntry {
        private final String key, type, detail;
        private final int x, y, z, count, total, score;
        private final long timestamp;
        private HistoryEntry(String key, String type, int x, int y, int z, int count, int total,
                             String detail, int score, long timestamp) {
            this.key = key; this.type = type; this.x = x; this.y = y; this.z = z;
            this.count = count; this.total = total; this.detail = detail; this.score = score; this.timestamp = timestamp;
        }
    }
}
