package dev.novaclient.modules;

/**
 * Pure, deterministic scoring helpers for Base Scout. Scores express evidence strength,
 * not a calibrated probability that a player base exists.
 */
public final class BaseScoutScoring {
    private BaseScoutScoring() { }

    /** Storage blocks that count toward the minimum base-evidence gate. Ender chests never count. */
    public static boolean isCountedStorageContainerPath(String path) {
        String id = normalize(path);
        if (id.equals("ender_chest")) return false;
        return id.equals("chest") || id.equals("trapped_chest") || id.equals("barrel")
                || id.equals("hopper") || id.equals("dispenser") || id.equals("dropper")
                || id.equals("crafter") || id.equals("shulker_box") || id.endsWith("_shulker_box");
    }

    /**
     * A block-based base candidate must contain at least four counted storage containers.
     * Valuable dropped loot is handled by the separate item-loot alert path and cannot bypass
     * this structural gate. Ender chests are not counted by isCountedStorageContainerPath.
     */
    public static boolean passesMinimumStorageGate(int storageContainers, int minimumContainers) {
        int minimum = Math.max(4, minimumContainers);
        return Math.max(0, storageContainers) >= minimum;
    }

    public static int chunkScore(int storage, int utilities, int redstone, int valuable,
                                 int rareValuable, int building, int buildingTypes,
                                 double averageDepth, double averageRareValuableDepth,
                                 boolean structureMetadata, boolean structureReferences) {
        return chunkScore(storage, utilities, redstone, valuable, rareValuable, building,
                buildingTypes, averageDepth, averageRareValuableDepth,
                structureMetadata, structureReferences, 0);
    }

    /**
     * Adds only recent, client-received interaction signals as supporting evidence. Sound or
     * block events alone are not sufficient to classify a chunk as a base.
     */
    public static int chunkScore(int storage, int utilities, int redstone, int valuable,
                                 int rareValuable, int building, int buildingTypes,
                                 double averageDepth, double averageRareValuableDepth,
                                 boolean structureMetadata, boolean structureReferences,
                                 int recentInteractiveEvents) {
        storage = Math.max(0, storage);
        utilities = Math.max(0, utilities);
        redstone = Math.max(0, redstone);
        valuable = Math.max(0, valuable);
        rareValuable = Math.max(0, Math.min(valuable, rareValuable));
        building = Math.max(0, building);
        buildingTypes = Math.max(0, buildingTypes);
        recentInteractiveEvents = Math.max(0, recentInteractiveEvents);
        averageDepth = Math.max(0.0, averageDepth);
        averageRareValuableDepth = Math.max(0.0, averageRareValuableDepth);

        int ordinaryValuable = Math.max(0, valuable - rareValuable);
        int score = 0;
        score += Math.min(30, storage * 7);
        score += Math.min(16, utilities * 4);
        score += Math.min(18, redstone * 4);
        score += Math.min(18, ordinaryValuable * 3);
        score += Math.min(44, rareValuable * 8);
        // Count built-material blocks by density rather than treating every single block as
        // equally meaningful. Common terrain debris remains unclassified by the scanner.
        score += Math.min(24, building / 4);
        score += Math.min(18, buildingTypes * 3);

        if (averageDepth >= 8.0) score += Math.min(18, (int) Math.round((averageDepth - 8.0) * 0.30));
        if (averageDepth >= 32.0) score += 4;

        int evidenceFamilies = (storage > 0 ? 1 : 0) + (utilities > 0 ? 1 : 0)
                + (redstone > 0 ? 1 : 0) + (valuable > 0 ? 1 : 0) + (building > 0 ? 1 : 0);
        if (storage >= 3 && (utilities >= 2 || redstone >= 3) && averageDepth >= 8.0) score += 12;
        if (evidenceFamilies >= 3 && averageDepth >= 10.0) score += 8;
        if (building >= 32 && buildingTypes >= 4) score += 10;
        if (building >= 64 && buildingTypes >= 6 && averageDepth >= 4.0) score += 8;
        if (buildingTypes >= 5 && storage >= 2 && averageDepth >= 6.0) score += 8;

        // Delivered interaction evidence is only a small corroborating signal. It matters
        // when there is already a storage/redstone/workstation pattern in the same chunk.
        if (storage > 0 || utilities > 0 || redstone > 0) {
            score += Math.min(12, recentInteractiveEvents * 2);
        }

        boolean strongDeepRareEvidence = rareValuable >= 8 && averageRareValuableDepth >= 24.0;
        if (!strongDeepRareEvidence) {
            // Generated-structure metadata is useful negative context (e.g. a mineshaft or
            // stronghold chest room), but never proves the origin of individual blocks.
            if (structureMetadata) score = (int) Math.round(score * 0.68);
            else if (structureReferences) score = (int) Math.round(score * 0.86);
            if (structureMetadata && rareValuable < 4 && storage < 3 && utilities < 2 && redstone < 3) {
                score = Math.min(score, 72);
            }
        }

        // Common surface construction or terrain debris must not become a base alert.
        if (averageDepth < 5.0 && storage < 3 && rareValuable == 0 && redstone < 2) {
            score = Math.min(score, 28);
        }
        if (storage == 0 && utilities == 0 && redstone == 0 && valuable == 0) {
            score = Math.min(score, averageDepth >= 12.0 ? 34 : 20);
        }

        // Ten or more rare crafted valuables deep below the surface are an exceptionally
        // strong signal. Ordinary ore is not classified as a crafted valuable by the caller.
        if (rareValuable >= 8 && averageRareValuableDepth >= 24.0) score = Math.max(score, 96);
        else if (rareValuable >= 4 && averageRareValuableDepth >= 18.0) score = Math.max(score, 82);

        return Math.max(0, Math.min(100, score));
    }

    public static int itemClusterScore(int entityCount, int totalItems, int uniqueTypes,
                                       int valuableItems, int farmDropItems, int commonJunkItems,
                                       int consecutiveScans, int depth) {
        return itemClusterScore(entityCount, totalItems, uniqueTypes, valuableItems,
                farmDropItems, commonJunkItems, consecutiveScans, depth, 0);
    }

    /** Item clusters that keep replenishing are stronger farm evidence than static piles. */
    public static int itemClusterScore(int entityCount, int totalItems, int uniqueTypes,
                                       int valuableItems, int farmDropItems, int commonJunkItems,
                                       int consecutiveScans, int depth, int growthScans) {
        entityCount = Math.max(0, entityCount);
        totalItems = Math.max(0, totalItems);
        uniqueTypes = Math.max(0, uniqueTypes);
        valuableItems = Math.max(0, valuableItems);
        farmDropItems = Math.max(0, farmDropItems);
        commonJunkItems = Math.max(0, commonJunkItems);
        consecutiveScans = Math.max(0, consecutiveScans);
        depth = Math.max(0, depth);
        growthScans = Math.max(0, growthScans);

        double entitySignal = Math.min(1.0, entityCount / 18.0);
        double itemSignal = Math.min(1.0, totalItems / 48.0);
        double persistenceSignal = Math.min(1.0, consecutiveScans / 5.0);
        double varietySignal = Math.min(1.0, uniqueTypes / 4.0);
        double farmDropSignal = Math.min(1.0, farmDropItems / 24.0);
        double valuableSignal = Math.min(1.0, valuableItems / 8.0);
        double growthSignal = Math.min(1.0, growthScans / 3.0);

        int score = (int) Math.round(100.0 * (0.16 * entitySignal + 0.14 * itemSignal
                + 0.18 * persistenceSignal + 0.08 * varietySignal
                + 0.10 * valuableSignal + 0.18 * farmDropSignal
                + 0.16 * growthSignal));

        if (totalItems > 0 && commonJunkItems >= totalItems * 0.80
                && valuableItems == 0 && farmDropItems == 0) score = Math.min(score, 22);
        if (depth < 6 && valuableItems == 0) score = (int) Math.round(score * 0.45);
        if (farmDropItems >= 24 && consecutiveScans >= 3) score = Math.max(score, 68);
        if (farmDropItems >= 24 && consecutiveScans >= 3 && growthScans >= 2) score = Math.max(score, 80);
        if (farmDropItems >= 32 && consecutiveScans >= 4 && growthScans >= 3) score = Math.max(score, 88);
        // A deep diamond drop may simply be a mining result. Do not equate loose valuables
        // with a base; the block scanner has the stronger crafted-block signature.
        if (valuableItems >= 8 && depth >= 20 && farmDropItems < 24) score = Math.min(Math.max(score, 58), 72);

        return Math.max(0, Math.min(100, score));
    }


    /**
     * Immediate local alert score for conspicuously valuable dropped loot. This is deliberately
     * separate from a base score: a single rare drop can be important loot without proving a base.
     */
    public static int highValueLootScore(int diamondItems, int netheriteBlockItems, int elytraCount, int otherRareItems) {
        diamondItems = Math.max(0, diamondItems);
        netheriteBlockItems = Math.max(0, netheriteBlockItems);
        elytraCount = Math.max(0, elytraCount);
        otherRareItems = Math.max(0, otherRareItems);
        if (elytraCount >= 1) return 100;
        if (netheriteBlockItems >= 64) return 100;
        if (netheriteBlockItems >= 16) return 96;
        if (netheriteBlockItems >= 4) return 90;
        if (netheriteBlockItems >= 1) return 76;
        if (diamondItems >= 100) return 100;
        if (diamondItems >= 64) return 92;
        if (diamondItems >= 32) return 84;
        if (otherRareItems >= 1) return 90;
        return 0;
    }

    /**
     * Ordinary loose-item clutter is not drawn as a Base Scout finding on its own.
     * Persistent farm clusters and exceptional loot remain visible as separate evidence types.
     */
    public static boolean shouldDisplayItemCluster(int score, int highValueScore) {
        return highValueScore > 0 || score >= 50;
    }

    /** Effective score used consistently for item-cluster markers, history and alerts. */
    public static int effectiveItemClusterScore(int baseScore, int highValueScore) {
        return Math.max(Math.max(0, Math.min(100, baseScore)),
                Math.max(0, Math.min(100, highValueScore)));
    }

    /** A candidate is drawn only when it meets the user-configured marker/notification score. */
    public static boolean meetsMarkerThreshold(int score, int threshold) {
        int safeScore = Math.max(0, Math.min(100, score));
        int safeThreshold = Math.max(0, Math.min(100, threshold));
        return safeScore >= safeThreshold;
    }

    /**
     * Suppresses generated-mineshaft construction noise. A real, strongly corroborated base
     * inside a mineshaft can still score highly; rails, supports and incidental loot alone cannot.
     */
    public static int applyMineshaftContextPenalty(int score, int storage, int utilities,
                                                   int redstone, int rareValuable,
                                                   double averageRareValuableDepth,
                                                   int buildingTypes) {
        int safeScore = Math.max(0, Math.min(100, score));
        if (rareValuable >= 4 && averageRareValuableDepth >= 18.0) return safeScore;

        boolean corroboratedBasePattern = storage >= 4
                && (utilities >= 2 || redstone >= 3)
                && buildingTypes >= 4;
        if (corroboratedBasePattern) return safeScore;

        boolean partialBasePattern = storage >= 3
                && (utilities >= 1 || redstone >= 2)
                && buildingTypes >= 3;
        if (partialBasePattern) return Math.min(safeScore, 62);

        return Math.min(safeScore, 18);
    }

    /** Legacy score helper; hints are intentionally disabled until the minimum storage gate. */
    public static int containerHintScore(int storageBlocks) {
        // Fewer than four containers are common in dungeons, mineshafts and ordinary builds.
        if (storageBlocks < 4) return 0;
        return Math.min(24, storageBlocks * 6);
    }

    /** Heightmap-relative depth, clamped to zero for positions above the local surface. */
    public static int depthBelowSurface(int surfaceY, int blockY) {
        return Math.max(0, surfaceY - blockY);
    }

    /** Tight spatial fallback used when a server omits an ItemEntity owner reference. */
    public static boolean isWithinLocalDropSuppression(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz <= 6.25;
    }

    public static boolean isIgnoredNaturalTerrainPath(String path) {
        String id = normalize(path);
        return id.equals("dirt") || id.equals("coarse_dirt") || id.equals("rooted_dirt")
                || id.equals("grass_block") || id.equals("stone") || id.equals("deepslate")
                || id.equals("gravel") || id.equals("sand") || id.equals("red_sand")
                || id.equals("netherrack")
                || id.equals("granite") || id.equals("diorite") || id.equals("andesite")
                || id.equals("tuff") || id.equals("calcite");
    }

    public static boolean isValuableItemPath(String path) {
        String id = normalize(path);
        return id.contains("diamond") || id.contains("emerald") || id.contains("netherite")
                || id.contains("ancient_debris") || id.equals("enchanted_golden_apple")
                || id.equals("elytra") || id.equals("beacon") || id.equals("dragon_egg")
                || id.equals("nether_star");
    }

    public static boolean isFarmDropItemPath(String path) {
        String id = normalize(path);
        return id.equals("rotten_flesh") || id.equals("bone") || id.equals("string")
                || id.equals("gunpowder") || id.equals("arrow") || id.equals("spider_eye")
                || id.equals("slime_ball") || id.equals("feather") || id.equals("leather")
                || id.equals("ink_sac") || id.equals("wheat") || id.endsWith("_seeds")
                || id.equals("carrot") || id.equals("potato") || id.equals("cod")
                || id.equals("salmon") || id.equals("prismarine_shard")
                || id.equals("beetroot") || id.equals("beetroot_seeds")
                || id.equals("rabbit_hide") || id.equals("rabbit_foot");
    }

    public static boolean isCommonJunkItemPath(String path) {
        String id = normalize(path);
        return id.equals("dirt") || id.equals("coarse_dirt") || id.equals("rooted_dirt")
                || id.equals("cobblestone") || id.equals("stone") || id.equals("gravel")
                || id.equals("sand") || id.equals("red_sand") || id.equals("netherrack")
                || id.equals("deepslate") || id.equals("cobbled_deepslate") || id.endsWith("_leaves")
                || id.endsWith("_sapling") || id.equals("stick") || id.equals("dead_bush")
                || id.equals("short_grass") || id.equals("tall_grass") || id.equals("fern")
                || id.equals("large_fern") || id.equals("vine") || id.equals("lily_pad");
    }

    private static String normalize(String value) {
        if (value == null) return "";
        int separator = value.indexOf(':');
        String path = separator >= 0 ? value.substring(separator + 1) : value;
        return path.toLowerCase(java.util.Locale.ROOT);
    }
}
