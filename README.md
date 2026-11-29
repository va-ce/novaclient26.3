# Nova Client — Fabric 26.3 starter

Client-only Fabric project containing:

- a small HUD label;
- an in-game module overlay, opened with **Right Shift**;
- module enable/disable controls;
- a settings screen with boolean and numeric settings;
- a Java `ServiceLoader` add-on API for separate module JARs;
- persisted module states and settings in `config/nova_client/modules.properties`.

This is a neutral client-side framework. It contains no gameplay modules or server-bypass features.

## Toolchain

- Minecraft Java Edition 26.3
- Java 25
- Fabric Loader 0.20.1
- Fabric API 0.166.0+26.3
- Fabric Loom 1.19-SNAPSHOT
- Gradle 9.6.0

The project uses the current 26.3 unobfuscated names and split `main` / `client` source sets.

## Build

1. Install a JDK 25 and Gradle 9.6.0 (or generate a Gradle wrapper in this project with `gradle wrapper --gradle-version 9.6.0`).
2. Open this folder in IntelliJ IDEA as a Gradle project.
3. Run `gradle build`.
4. Copy `build/libs/nova-client-0.1.0.jar` to the Minecraft 26.3 Fabric instance's `mods` folder. Install Fabric API in that instance too.

The build has not been run in the authoring environment because it only has Java 21; Minecraft 26.3 requires Java 25.

## Adding an external module JAR

1. Compile an add-on against the built Nova Client JAR with Nova Client as a **compile-only** dependency. Do not bundle `dev.novaclient.api` inside the add-on JAR.
2. Implement `dev.novaclient.api.ClientModule`.
3. Add a service provider file at `META-INF/services/dev.novaclient.api.ClientModule`. Its content is the fully qualified name of your implementation class (one class name per line).
4. Put the resulting `.jar` in `config/nova_client/modules/`.
5. Restart Minecraft. The add-on is discovered during client initialization.

A minimal example add-on source project is in `example-addon/`. Build the base mod first, then build the example add-on.

### Supported settings in the starter UI

- `BooleanSetting`: an on/off switch.
- `NumberSetting`: minus/plus controls with min, max and step.

A module can react to its enabled state using `onEnable(ModuleContext)` and `onDisable(ModuleContext)`. Setting state is saved automatically when changed.

### Important plugin security note

A Java add-on JAR is executable code. It can access files, the network, and other resources available to the Minecraft process. The JVM does not provide a reliable sandbox for arbitrary Java plug-ins here. Only install add-ons you wrote yourself or fully trust. Add-ons are loaded at client startup; replacing or adding a JAR requires a restart. The starter intentionally does not attempt unsafe hot-unloading of Java classes.


## Build automatically with GitHub Actions

This repository includes `.github/workflows/build.yml`. To build without installing Java/Gradle locally:

1. Create a new GitHub repository and upload/push the contents of this project (the `.github` folder must be included).
2. GitHub Actions builds on pushes to `main`/`master`. You can also start it manually under **Actions → Build Nova Client → Run workflow**.
3. Open the completed workflow run and download the artifact named `nova-client-fabric-26.3`.
4. Put the mod JAR from the artifact into your Minecraft 26.3 Fabric instance's `mods` folder. Install Fabric API too.

The workflow is a build route, not proof that the source already compiles. If a build fails, share the Actions log so the compilation errors can be fixed.
