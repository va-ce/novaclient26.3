# Nova Client 0.3.0 — Fabric 26.3

Nova is a client-side Fabric mod with a compact HUD, a Right-Shift module menu, persistent module settings, and a startup add-on directory.

## Included modules

### Entity ESP
- Player, hostile-mob, and passive-mob categories
- Box styling and category colours
- Optional always-on-top debug boxes for singleplayer or explicitly authorised test worlds

### Base Scout (local signals only)
- Scans item entities already tracked by the client and groups them into 8×8×8 block clusters
- Flags unusually dense item-drop piles as possible farm/activity clues
- Uses a configurable 0–100 heuristic score and notification threshold; this is not a statistical probability and does not prove a base or farm
- Configurable scan interval in seconds or ticks, chunk radius, and item-count thresholds
- Local outline markers around qualifying item clusters
- Optional capture of redstone-related sounds that Minecraft's client SoundManager is already playing (pistons, switches/buttons/pressure plates, dispensers/droppers/observers/repeaters/comparators/redstone torches)
- Repeated sound alerts at the same coarse location are rate-limited
- Local notification text and a bounded history saved under `config/nova_client/base_scout_history.properties`
- History can be opened and cleared from the module settings; old entries expire automatically and the maximum count is configurable
- No chunk forcing, hidden server data, packet probing, or server-side code

The item-cluster signal is only a heuristic. A pile may come from a farm, a player dropping items, or ordinary gameplay; it is not proof of a base or farm. Sound capture only sees events that the client itself is already playing, within the module's local radius check.

### Fullbright
- Client-side lightmap brightness override
- Configurable strength (1–100%, mapped to Minecraft’s 0–1 lightmap brightness factor)
- Restores vanilla brightness after the module is disabled

## Install

1. Use Minecraft Java 26.3 with Fabric Loader 0.20.1 or newer.
2. Install Fabric API 0.166.0+26.3 or a compatible later 26.3 build.
3. Put `nova-client-0.3.0.jar` in the instance's `mods` folder.
4. Press Right Shift in game to open the Nova menu.

Java 25 is required to build and run the target Minecraft release.

## Build via GitHub Actions

The included workflow builds with Java 25 and Gradle 9.9.1. Push to `main` or run `Build Nova Client` manually. Download the `nova-client-fabric-26.3-v0.3.0` artifact from the successful Actions run.

## Add-ons

External Nova add-on JARs are loaded at startup from `config/nova_client/modules`. Only install add-ons you trust: Java plug-ins run with the permissions of your Minecraft process.

## Not included in this iteration

Per-entity name/health/equipment labels, container/light scanning, Freecam, and a live chunk-map view are not yet implemented. Sound capture is limited to the sound events the client actually plays; it cannot detect sounds outside Minecraft's normal client audio delivery. The scanner only inspects item entities already tracked by the client and never loads additional chunks.
