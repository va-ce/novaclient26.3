import dev.novaclient.modules.BaseScoutScoring;

/** Small dependency-free regression tests for Base Scout's deterministic heuristics. */
public final class BaseScoutScoringTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        int dirtOnly = BaseScoutScoring.chunkScore(0, 0, 0, 0, 0, 0, 0,
                0.0, 0.0, false, false);
        check(dirtOnly == 0, "ordinary surface dirt must not count as a base signal");

        int surfaceDecor = BaseScoutScoring.chunkScore(0, 0, 0, 0, 0, 10, 4,
                1.0, 0.0, false, false);
        check(surfaceDecor <= 28, "surface building material without storage must stay low");
        int tenSurfaceDirtBlocks = BaseScoutScoring.chunkScore(0, 0, 0, 0, 0, 0, 0,
                0.0, 0.0, false, false);
        check(tenSurfaceDirtBlocks == 0, "ten surface dirt blocks (e.g. explosion debris) must not be a base signal");

        int deepDiamondBlocks = BaseScoutScoring.chunkScore(0, 0, 0, 10, 10, 0, 0,
                80.0, 80.0, false, false);
        check(deepDiamondBlocks >= 96, "many deep crafted valuable blocks should score as a strong signal");
        int yMinus40Depth = BaseScoutScoring.depthBelowSurface(64, -40);
        check(yMinus40Depth == 104, "Y=-40 below a Y=64 surface must be treated as 104 blocks deep");
        int tenDiamondBlocksAtMinus40 = BaseScoutScoring.chunkScore(0, 0, 0, 10, 10, 0, 0,
                yMinus40Depth, yMinus40Depth, false, false);
        check(tenDiamondBlocksAtMinus40 >= 96, "ten diamond blocks at Y=-40 below a normal surface must be a high evidence score");

        int surfaceDiamondBlocks = BaseScoutScoring.chunkScore(0, 0, 0, 10, 10, 0, 0,
                0.0, 0.0, false, false);
        check(surfaceDiamondBlocks < 85, "surface valuables alone should not trigger the default alert");

        int deepGoldBlocks = BaseScoutScoring.chunkScore(0, 0, 0, 10, 0, 0, 0,
                80.0, 0.0, false, false);
        check(deepGoldBlocks < 85, "ordinary valuable blocks should not receive the rare-block override");

        int structureContext = BaseScoutScoring.chunkScore(4, 2, 3, 0, 0, 10, 5,
                18.0, 0.0, true, true);
        check(structureContext < 85, "generated-structure context should reduce false positive base scores");

        int baseWithRecentRedstone = BaseScoutScoring.chunkScore(1, 0, 1, 0, 0, 12, 2,
                12.0, 0.0, false, false, 4);
        int baseWithoutRecentRedstone = BaseScoutScoring.chunkScore(1, 0, 1, 0, 0, 12, 2,
                12.0, 0.0, false, false, 0);
        check(baseWithRecentRedstone > baseWithoutRecentRedstone,
                "recent delivered redstone/sound events should corroborate an existing block pattern");
        int eventsWithoutStructure = BaseScoutScoring.chunkScore(0, 0, 0, 0, 0, 0, 0,
                0.0, 0.0, false, false, 20);
        check(eventsWithoutStructure == 0, "sound or block events alone must not create a base finding");

        int surfaceCobbleDebris = BaseScoutScoring.chunkScore(0, 0, 0, 0, 0, 10, 2,
                1.0, 0.0, false, false);
        check(surfaceCobbleDebris <= 28, "surface debris must not become a base alert");

        int deepBuiltBase = BaseScoutScoring.chunkScore(5, 3, 4, 0, 0, 96, 7,
                24.0, 0.0, false, false);
        check(deepBuiltBase >= 85, "dense underground building pattern plus storage/utility/redstone should be high confidence");

        int deepBuildingWithoutStorage = BaseScoutScoring.chunkScore(0, 0, 0, 0, 0, 120, 8,
                30.0, 0.0, false, false);
        check(deepBuildingWithoutStorage < 85, "building materials alone must not trigger the default base alert");

        int dirtDropPile = BaseScoutScoring.itemClusterScore(16, 48, 1, 0, 0, 48, 5, 0);
        check(dirtDropPile <= 22, "common debris pile should remain low confidence");
        check(!BaseScoutScoring.shouldDisplayItemCluster(dirtDropPile, 0),
                "ordinary dirt/leaf-like debris must not get a Base Scout marker");
        check(BaseScoutScoring.shouldDisplayItemCluster(68, 0),
                "persistent evidence-rich farm clusters may be displayed");
        check(BaseScoutScoring.shouldDisplayItemCluster(0, 100),
                "exceptional loose loot is displayed as a separate loot alert");
        check(BaseScoutScoring.isCommonJunkItemPath("minecraft:oak_leaves"),
                "dropped leaves should be classified as common debris");

        int persistentFarmDrops = BaseScoutScoring.itemClusterScore(18, 60, 4, 0, 50, 0, 5, 2);
        check(persistentFarmDrops >= 68, "persistent farm-drop cluster should be highlighted");
        int staticFarmDropPile = BaseScoutScoring.itemClusterScore(18, 60, 4, 0, 50, 0, 5, 2, 0);
        int replenishingFarmCluster = BaseScoutScoring.itemClusterScore(18, 60, 4, 0, 50, 0, 5, 2, 3);
        check(replenishingFarmCluster > staticFarmDropPile,
                "a cluster that replenishes across scans should score higher than a static pile");
        check(replenishingFarmCluster >= 85,
                "a large farm-drop cluster that repeatedly grows should reach the default alert threshold");

        check(BaseScoutScoring.isFarmDropItemPath("minecraft:rotten_flesh"), "registry path matching must be language independent");
        check(BaseScoutScoring.isCommonJunkItemPath("minecraft:dirt"), "dirt registry id must be common junk");
        check(BaseScoutScoring.isIgnoredNaturalTerrainPath("minecraft:dirt"), "surface dirt blocks must be ignored as natural terrain");
        check(BaseScoutScoring.isIgnoredNaturalTerrainPath("minecraft:stone"), "surface stone blocks must be ignored as natural terrain");
        check(!BaseScoutScoring.isIgnoredNaturalTerrainPath("minecraft:diamond_block"), "crafted valuables must not be ignored as terrain");
        check(BaseScoutScoring.isValuableItemPath("minecraft:diamond"), "diamond registry id must be valuable");
        check(BaseScoutScoring.isWithinLocalDropSuppression(1.0, 0.0, 0.0),
                "a just-dropped local item near the player should be suppressed by the fallback");
        check(!BaseScoutScoring.isWithinLocalDropSuppression(3.0, 0.0, 0.0),
                "the local-drop fallback must not hide unrelated loot several blocks away");
        check(BaseScoutScoring.highValueLootScore(100, 0, 0, 0) == 100,
                "100 dropped diamonds should trigger an immediate maximum high-value loot alert");
        check(BaseScoutScoring.highValueLootScore(0, 64, 0, 0) == 100,
                "64 dropped netherite blocks should trigger an immediate high-value loot alert");
        check(BaseScoutScoring.highValueLootScore(0, 0, 1, 0) == 100,
                "a dropped elytra should trigger an immediate high-value loot alert");
        check(BaseScoutScoring.highValueLootScore(3, 0, 0, 0) == 0,
                "a few dropped diamonds should not be treated as an immediate rare-loot alert");
        check(BaseScoutScoring.containerHintScore(1) == 0,
                "one container must not create even a low-priority base hint");
        check(BaseScoutScoring.containerHintScore(2) == 0,
                "two chests in a spawner room must not create a base hint");
        check(BaseScoutScoring.containerHintScore(3) == 0,
                "three containers must remain below the minimum storage gate");
        check(BaseScoutScoring.containerHintScore(4) == 24,
                "four containers may be evaluated but do not automatically become a base alert");
        check(!BaseScoutScoring.isCountedStorageContainerPath("minecraft:ender_chest"),
                "ender chests must never count as storage evidence");
        check(BaseScoutScoring.isCountedStorageContainerPath("minecraft:chest"),
                "normal chests must count toward storage evidence");
        check(BaseScoutScoring.isCountedStorageContainerPath("minecraft:hopper"),
                "hoppers must count toward storage evidence");
        check(BaseScoutScoring.isCountedStorageContainerPath("minecraft:dispenser"),
                "dispensers must count toward storage evidence");
        check(BaseScoutScoring.isCountedStorageContainerPath("minecraft:blue_shulker_box"),
                "colored shulker boxes must count toward storage evidence");
        check(!BaseScoutScoring.passesMinimumStorageGate(2, 4),
                "two chests/spawner-room storage must not pass the minimum gate");
        check(!BaseScoutScoring.passesMinimumStorageGate(3, 4),
                "three containers must not pass the minimum gate");
        check(BaseScoutScoring.passesMinimumStorageGate(4, 4),
                "four storage containers should enter contextual evaluation");
        check(!BaseScoutScoring.passesMinimumStorageGate(0, 4),
                "even deep rare crafted blocks do not bypass the four-container base gate");
        check(!BaseScoutScoring.passesMinimumStorageGate(2, 4),
                "two chests in a deep spawner room must still fail the strict container gate");

        check(!BaseScoutScoring.meetsMarkerThreshold(30, 97),
                "a 30/100 chunk must not be drawn with a 97/100 marker threshold");
        check(!BaseScoutScoring.meetsMarkerThreshold(45, 97),
                "a low-score sound or block-event marker must not bypass the base threshold");
        check(BaseScoutScoring.meetsMarkerThreshold(97, 97),
                "a score equal to the selected threshold must be drawn");
        check(BaseScoutScoring.effectiveItemClusterScore(30, 100) == 100,
                "high-value loot markers and labels must use the effective score, not the ordinary cluster score");
        check(!BaseScoutScoring.meetsMarkerThreshold(
                        BaseScoutScoring.effectiveItemClusterScore(30, 0), 97),
                "an ordinary 30/100 item cluster must never bypass a threshold of 97");
        check(BaseScoutScoring.applyMineshaftContextPenalty(76, 0, 0, 0, 0, 0.0, 5) == 18,
                "generated mineshaft rails/supports must be heavily down-ranked");
        check(BaseScoutScoring.applyMineshaftContextPenalty(96, 5, 2, 3, 0, 0.0, 6) == 96,
                "a strongly corroborated player-built base inside a mineshaft must remain high-scoring");
        check(BaseScoutScoring.applyMineshaftContextPenalty(94, 0, 0, 0, 8, 24.0, 2) == 94,
                "deep rare crafted valuables in a mineshaft context remain strong evidence");

        int deepMinedDiamondDrops = BaseScoutScoring.itemClusterScore(10, 10, 1, 10, 0, 0, 5, 40);
        check(deepMinedDiamondDrops <= 72,
                "a pile of loose diamonds may be mining loot and must not be treated like placed diamond blocks");

        System.out.println("BaseScoutScoringTest: all checks passed");
    }
}
