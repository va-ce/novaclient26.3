# Nova Client 0.2.0 — Fabric 26.3

A client-only Fabric mod for Minecraft Java Edition 26.3.

## Included features

- Compact Nova HUD label.
- Module menu opened with **Right Shift**.
- Module enable/disable controls.
- Settings screen with boolean, numeric, and choice settings.
- Built-in **Entity ESP (Debug)** visualizer for entities already tracked by the client:
  - players, hostile mobs, and passive mobs can be toggled separately;
  - separate colors for players, hostile mobs, and passive mobs;
  - wireframe or translucent filled boxes;
  - adjustable render range and line width;
  - enabled state and settings are persisted in `config/nova_client/modules.properties`.
- Java `ServiceLoader` add-on API for separate module JARs.

## ESP rendering behavior

The visualizer uses Minecraft's debug-gizmo renderer and only iterates entities that the client already has loaded/tracked. Boxes use the normal depth-tested rendering path: they are occluded by world geometry and are **not** forced through walls. This module is intended for single-player worlds, local testing, or multiplayer environments where the server owner has explicitly permitted debug visualizations. It does not contain anti-cheat bypass or stealth functionality.

## Toolchain

- Minecraft Java Edition 26.3
- Java 25
- Fabric Loader 0.20.1
- Fabric API 0.166.0+26.3
- Fabric Loom 1.19-SNAPSHOT
- Gradle 9.9.1

The project uses the 26.3 Mojang-mapped names and split `main` / `client` source sets.

## Build

1. Use a JDK 25 and Gradle 9.9.1.
2. Open this folder as a Gradle project, or run `gradle --no-daemon clean build`.
3. Copy `build/libs/nova-client-0.2.0.jar` to the Minecraft 26.3 Fabric instance's `mods` folder. Install Fabric API in that instance too.

The repository includes `.github/workflows/build.yml`, which builds the mod on pushes to `main` / `master` and can also be started manually from **Actions → Build Nova Client → Run workflow**. The workflow uploads the runtime mod JAR as an artifact; the sources JAR is not included in that artifact.

## External module JARs

1. Compile an add-on against the built Nova Client JAR with Nova Client as a **compile-only** dependency. Do not bundle `dev.novaclient.api` inside the add-on JAR.
2. Implement `dev.novaclient.api.ClientModule`.
3. Add `META-INF/services/dev.novaclient.api.ClientModule` containing the fully qualified name of your implementation class (one class name per line).
4. Put the resulting `.jar` in `config/nova_client/modules/`.
5. Restart Minecraft. Add-ons are discovered during client initialization.

A Java add-on JAR is executable code. It can access files, the network, and other resources available to the Minecraft process. Only install add-ons you wrote yourself or fully trust. Add-ons are loaded at client startup; replacing or adding a JAR requires a restart.
