# Nova Client 0.5.3 — Fabric / Minecraft 26.3

Nova Client is a client-side HUD and local world-inspection mod for singleplayer and explicitly authorized test worlds. It does not bypass anti-cheat, probe server internals, force-load chunks, or read information the client has not received.

## Modules

- **Entity ESP** — client-tracked players and mobs with configurable boxes, names, distance, health text/bar, armor-slot labels with optional durability, and main/off-hand item names/counts. Equipment is represented as text labels in this build, not rendered item-sprite icons.
- **Base Scout** — heuristic analysis of FULL chunks already resident in the client chunk cache. Its default scan window is the effective client render distance plus two chunks, clamped to 32; every query uses `ClientChunkCache.getChunkNow`, so absent chunks are skipped, never requested or generated. It scans batches of 24 chunks per cycle by default.
- **Base Scout storage gate** — a chunk is only considered as a block-based base candidate after at least four counted storage/container blocks (chests, trapped chests, barrels, shulker boxes, hoppers, dispensers, droppers or crafters). Ender chests are excluded entirely. Two-chest spawner/dungeon rooms and even deep rare-block patterns do not bypass this strict gate. Exceptional dropped loot is handled separately as a loot alert, not a base finding.
- **Base Scout loot alerts** — item clusters are separated from base evidence. A single tracked elytra, 64 netherite-block items, or 100 diamond items gets a high-value-loot alert; ordinary item piles, dirt drops and common debris do not become base findings by themselves. Item entities are limited to entities currently tracked by the client.
- **Base Scout own-action suppression** — locally placed blocks and recently dropped items are suppressed best-effort. The client cannot infer the placement history of arbitrary blocks from vanilla chunk data, so it cannot reliably ignore blocks another player placed.
- **Base Scout markers** — position markers, full-height vertical pillars and full-height chunk-column outlines extend from the dimension's actual minimum Y to maximum Y, making underground findings visible from the surface. Color/style/opacity remain in the first settings rows.
- **FPS Counter** — HUD card with four screen anchors, X/Y offsets and background toggle.
- **Coordinates** — XYZ, chunk coordinates, forward-axis X/Z sign, optional dimension and four screen anchors.
- **Compass** — cardinal/intercardinal heading, yaw degrees and X/Z facing direction.
- **Fullbright** — local Night-Vision-style lightmap effect.
- **Freecam** — local debug camera.

## Base Scout scoring and limitations

Base Scout's 0–100 value is an **evidence score, not a calibrated probability**. It combines block types, depth below the local surface, storage/workstation/redstone density, generated-structure metadata and recent client-received interaction signals. Ordinary surface terrain (dirt, leaves, stone, gravel, sand) is not a base signal. Fewer than four counted storage containers are not emitted as base candidates. Ender chests are excluded entirely. The same selected score threshold is enforced for candidate markers, signal markers and notifications; low-score events remain internal corroborating evidence only.

High-value dropped loot is a distinct alert category, not proof of a base: 1 elytra -> 100, 64 netherite-block items -> 100, 100 diamonds -> 96. This prevents a rare loot drop from being silently ignored while keeping it distinct from structural evidence.

The scanner can only inspect chunks inside the client cache and entities tracked by the client. The server decides which chunks/entities to send and may withhold or unload data; Nova cannot recover data that was never sent. Block-entity inventory data may arrive separately from the block-state chunk data, so an unopened chest can be identified as a chest block but its contents may not be known.

Vanilla chunk data does not record per-block author/provenance. Structure-start/reference metadata can be used as negative context, but does not prove a block was naturally generated. “Recently active” means the client received relevant events recently; a quiet or previously raided base cannot be reliably classified as raided from client-only information.

## UI

Right Shift opens a two-column cyan/turquoise module dashboard. Module settings are a single scrollable list (mouse wheel), rather than multiple settings pages. HUD widgets support four anchors: top-left, top-right, bottom-left and bottom-right, plus X/Y offsets.

## Build

- Minecraft 26.3
- Java 25
- Fabric Loader 0.20.1+
- Fabric API 0.167.0+26.3
- Fabric Loom 1.19-SNAPSHOT
- Gradle 9.9.1

Run `gradle --no-daemon clean build`. GitHub Actions first runs dependency-free Base Scout heuristic regression checks, then builds the client mod and verifies that module classes are present in the final JAR.

## Add-ons

External module JARs are loaded from `.minecraft/config/nova_client/modules/` at startup through Java `ServiceLoader`. Only install add-ons from sources you trust: plugin JARs execute Java code with the permissions of your Minecraft process.


## 0.5.1 build compatibility fix

- Uses `ChunkPos.x()` / `z()` record accessors for Minecraft 26.3.
- Uses `ResourceKey.identifier()` for the dimension id.
- Reads chunks with `ClientLevel.getChunkSource().getChunkNow(...)`, which only returns a chunk already present in the client chunk cache and does not request or generate a chunk.


## 0.5.1 Minecraft 26.3 mapping compatibility fix

This patch fixes the 26.3 compile errors reported by GitHub Actions:

- `ChunkPos` is a record in 26.3, so its coordinates are accessed with `x()` and `z()`.
- `ResourceKey` exposes the dimension key through `identifier()`.
- The Base Scout uses `ClientLevel.getChunkSource().getChunkNow(x, z)` instead of referring to the moved `ChunkStatus` type. `getChunkNow` only returns a chunk already present in the client cache; it does not request, load, or generate chunks.

The Minecraft/Fabric client project still needs to be compiled by the Java 25 GitHub Actions workflow to verify the complete mod.


## 0.5.2 stability fixes

- Ender chests are excluded from storage classification, event capture, scoring and the minimum-container count.
- A block-based chunk candidate needs at least four counted storage/container blocks. Two-chest spawner/dungeon rooms do not qualify. No rare-block exception bypasses this gate; exceptional dropped loot is classified separately.
- The marker/notification threshold defaults to 97 and is enforced for block candidates, item clusters and received sound/block-event markers.
- Freecam no longer uses a preset dropdown that overwrote Minecraft's Controls key binding. Its toggle is registered as a standard Nova key mapping (default F6) and can be rebound under Options → Controls → Nova Client → Toggle Freecam.
- Freecam movement now follows Minecraft's client movement simulation once per camera tick; redundant velocity resets and position clamping that could cause jitter have been removed. WASD/arrow movement, jump and sneak use the configured vanilla bindings.


## 0.5.3 strict Base Scout and Freecam stability

- Ender chests never count as storage evidence and are excluded from event paths. A block-based candidate now requires at least four counted containers; deep rare block signals do not bypass the minimum.
- The selected marker threshold applies to chunk, signal and item markers. High-value item markers use the same effective score for drawing, labels, history and notifications (so a high-value alert is not displayed as an unrelated low base score).
- Freecam now uses a camera copy-position path that initializes current and previous look interpolation values, and updates camera bob values in the same tick lifecycle as its detached view. The toggle remains a standard Minecraft key mapping (default F6), rebindable in Options → Controls → Nova Client.
