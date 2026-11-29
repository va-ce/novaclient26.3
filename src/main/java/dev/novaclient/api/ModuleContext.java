package dev.novaclient.api;

import java.nio.file.Path;
import java.util.logging.Logger;

/** Small, game-independent context exposed to add-on modules. */
public record ModuleContext(Path configDirectory, Logger logger) {
}
