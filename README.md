# Nova Client 0.4.3 — Fabric / Minecraft 26.3

Nova Client is a client-side debug and customization mod for singleplayer and explicitly authorized test worlds. It does not attempt to bypass anti-cheat systems, probe server internals, force-load chunks, or read information the client has not received.

## Included modules

- **Entity ESP** — client-tracked players and mobs with configurable boxes, names, distance, health text/bar, armor-slot labels with optional durability, and main/off-hand item names/counts. Equipment is represented as text labels in this build, not rendered item-sprite icons.
- **Base Scout** — heuristic analysis of already-loaded FULL chunks and already-visible item entities. It considers containers, utilities, redstone components, player-style building materials, rare crafted valuable blocks, depth below the local surface, repeated observations, server-delivered single- and multi-block state updates, sound events and dropped-item clusters.
- **Fullbright** — local Night-Vision-style lightmap effect.
- **Freecam** — a local debug camera controlled by F6 (rebind it under Minecraft Options → Controls). It moves only a local camera proxy, is clamped around the player and does not request chunks or move the player on the server.

## Base Scout scoring

Base Scout's 0–100 score is an **evidence score, not a calibrated probability**.

- Ordinary terrain such as dirt, stone, gravel and sand is not a base signal. A surface dirt patch (for example after an explosion) therefore stays unmarked.
- Rare crafted blocks such as diamond, emerald or netherite blocks are treated as stronger evidence than ordinary gold/iron/copper blocks. Their depth below the local world surface matters. Eight or more rare crafted blocks averaging at least 24 blocks below the surface receive a strong score; this is a heuristic trigger, not proof.
- Containers, utility/workstation blocks, redstone components, dense mixed building materials, recent client-received redstone/block interaction signals (retained for up to two minutes so batched chunk scans can correlate them) and repeated scan observations increase the score when they occur together. Sound/block events alone never create a base finding. Generated-structure starts/references reduce the score as negative context (e.g. naturally generated chest rooms), but they do not prove that each block was naturally generated. Dense building material alone is capped below the default alert threshold to reduce false positives from tunnels or generated ruins.
- Structure start/reference metadata is only contextual evidence that a vanilla generated structure may be nearby. It does not reliably identify the origin of each block or prove whether a player built something.
- Item clusters use registry IDs rather than localized item names, so farm-drop and common-debris classification works independently of the player's language. Persistent clusters of bones, string, rotten flesh, gunpowder, arrows, crop drops and similar items can be labeled as possible farm activity. The score rises further when total item counts grow across consecutive scans, distinguishing a replenishing cluster from a static pile. Dirt/cobblestone/sand/netherrack debris is capped at a low score.
- Items dropped by the local player are suppressed first by the item-entity owner reference and otherwise by a 60-second, 2.5-block recent-drop fallback. Blocks placed by the local player during the current world session are suppressed using successful local block-item interactions. These filters are best-effort: vanilla chunk data does not identify blocks placed by other players or server plugins.
- The Storage Detector and general Block Pattern Scanner settings work independently. Recent received sound/block signals are retained for up to two minutes to correlate with the batched chunk scan; the visible event marker itself expires sooner. Recent event memory is bounded to prevent unbounded growth.

## What the client can and cannot know

The scanner only analyses FULL chunks already available to the client (`loadOrGenerate=false`) and entities already exposed by the client renderer. It skips unloaded chunks. Block-state and sound indicators only use updates/events delivered to the client; recent events can corroborate an already detected block pattern in the same chunk, but a client cannot detect a piston, sound, chest or base in an area for which the server has sent no data. A loose pile of valuable items is deliberately scored lower than placed rare-value blocks because it may simply be mining loot.

Vanilla chunk data does not retain reliable per-block placement provenance. The mod can infer "player-built-like" patterns from block types, depth and context, but cannot prove who placed a block. Structure references/start metadata may indicate a generated structure nearby but are not a per-block provenance record. Single-block and section-wide state updates are observed before vanilla applies them, and sound events are hooked before the audio engine applies attenuation. These observations can arrive earlier than the audible sound, but only when the server sends the relevant update/event.

## Controls

- **Right Shift** — open Nova module menu
- **F6** — toggle Freecam (rebind it in Minecraft Controls)
- Freecam movement defaults: **I/K** forward/back, **J/L** strafe, **U/O** up/down. Each binding is rebindable in Minecraft Controls.

## Build

- Minecraft 26.3
- Java 25
- Fabric Loader 0.20.1+
- Fabric API 0.167.0+26.3
- Fabric Loom 1.19-SNAPSHOT
- Gradle 9.9.1

Run `gradle --no-daemon clean build`.
The GitHub Actions workflow runs dependency-free Base Scout scoring regression checks (including surface dirt, deep diamond blocks at Y=-40, generated-structure penalties, event corroboration, static-vs-growing farm drops, and loose-diamond-drop false positives) before the mod build and verifies that the final JAR contains its metadata, module classes and packet mixin.

## Add-ons

External module JARs are loaded from `.minecraft/config/nova_client/modules/` at startup through Java `ServiceLoader`. Only install add-ons from sources you trust: plugin JARs execute Java code with the permissions of your Minecraft process.
