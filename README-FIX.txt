Nova Client 26.3 - repository fix

Changes in this package:
- Removed settings.gradle dependencyResolutionManagement with FAIL_ON_PROJECT_REPOS.
  Fabric Loom adds a project repository (LoomLocalRemappedMods), which conflicts with that strict setting.
- Added Fabric Maven and Maven Central repositories to the root build.gradle.
- Kept the GitHub Actions workflow configured for Java 25 and Gradle 9.9.1.

Upload the CONTENTS of this folder to the repository root, replacing existing files when prompted.
Do not upload the parent folder as an extra nested directory.
