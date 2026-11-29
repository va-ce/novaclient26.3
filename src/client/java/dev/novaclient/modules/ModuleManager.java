package dev.novaclient.modules;

import dev.novaclient.NovaClient;
import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.ModuleSetting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;

/** Owns built-in and external module instances. External jars are loaded once at startup. */
public final class ModuleManager {
    private static final List<ModuleEntry> MODULES = new ArrayList<>();
    private static final List<URLClassLoader> ADDON_CLASSLOADERS = new ArrayList<>();
    private static final Properties STATE = new Properties();

    private static Path configDirectory;
    private static Path moduleDirectory;
    private static Path stateFile;
    private static ModuleContext context;
    private static boolean initialized;

    private ModuleManager() {
    }

    public static void initialize() {
        if (initialized) return;
        initialized = true;

        configDirectory = FabricLoader.getInstance().getConfigDir().resolve("nova_client");
        moduleDirectory = configDirectory.resolve("modules");
        stateFile = configDirectory.resolve("modules.properties");
        context = new ModuleContext(configDirectory, NovaClient.LOGGER);

        try {
            Files.createDirectories(moduleDirectory);
            if (Files.isRegularFile(stateFile)) {
                try (InputStream input = Files.newInputStream(stateFile)) {
                    STATE.load(input);
                }
            }
        } catch (IOException exception) {
            NovaClient.LOGGER.warning("Could not prepare Nova Client config: " + exception.getMessage());
        }

        Set<String> knownIds = new HashSet<>();
        register(new EntityEspModule(), false, knownIds);
        register(new BaseScoutModule(), false, knownIds);
        register(new FullbrightModule(), false, knownIds);
        register(new FreecamModule(), false, knownIds);
        register(new FpsCounterModule(), false, knownIds);
        register(new CoordinatesModule(), false, knownIds);
        register(new CompassModule(), false, knownIds);
        discoverExternalModules(knownIds);
        saveState();
    }

    private static void discoverExternalModules(Set<String> knownIds) {
        if (!Files.isDirectory(moduleDirectory)) return;
        List<Path> jars;
        try (var files = Files.list(moduleDirectory)) {
            jars = files
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase()))
                    .toList();
        } catch (IOException exception) {
            NovaClient.LOGGER.warning("Could not scan module directory: " + exception.getMessage());
            return;
        }

        for (Path jar : jars) {
            URLClassLoader loader = null;
            int before = MODULES.size();
            try {
                URL url = jar.toUri().toURL();
                loader = new URLClassLoader(new URL[]{url}, ClientModule.class.getClassLoader());
                ServiceLoader<ClientModule> services = ServiceLoader.load(ClientModule.class, loader);
                var iterator = services.iterator();
                while (true) {
                    final ClientModule module;
                    try {
                        if (!iterator.hasNext()) break;
                        module = iterator.next();
                    } catch (ServiceConfigurationError error) {
                        NovaClient.LOGGER.warning("Invalid module provider in " + jar.getFileName() + ": " + error);
                        break;
                    }
                    register(module, true, knownIds);
                }

                if (MODULES.size() > before) {
                    ADDON_CLASSLOADERS.add(loader);
                    NovaClient.LOGGER.info("Loaded add-on jar: " + jar.getFileName());
                    loader = null; // Keep it alive for as long as its module classes are used.
                } else {
                    NovaClient.LOGGER.info("No Nova Client modules found in " + jar.getFileName());
                }
            } catch (Throwable throwable) {
                NovaClient.LOGGER.warning("Failed to load " + jar.getFileName() + ": " + throwable);
            } finally {
                if (loader != null) {
                    try {
                        loader.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }

    private static void register(ClientModule module, boolean external, Set<String> knownIds) {
        if (module == null) return;
        String id = module.id();
        if (id == null || !id.matches("[a-z0-9_.-]+")) {
            NovaClient.LOGGER.warning("Ignoring module with invalid id: " + id);
            return;
        }
        if (!knownIds.add(id)) {
            NovaClient.LOGGER.warning("Ignoring duplicate module id: " + id);
            return;
        }

        List<ModuleSetting<?>> settings;
        try {
            settings = List.copyOf(module.settings());
        } catch (Throwable throwable) {
            NovaClient.LOGGER.warning("Could not read settings for module " + id + ": " + throwable);
            settings = List.of();
        }

        for (ModuleSetting<?> setting : settings) {
            String saved = STATE.getProperty(settingKey(id, setting.id()));
            if (saved != null) {
                try {
                    setting.deserialize(saved);
                } catch (Throwable throwable) {
                    NovaClient.LOGGER.warning("Invalid saved setting " + id + "." + setting.id());
                }
            }
        }

        ModuleEntry entry = new ModuleEntry(module, settings, external);
        entry.enabled = Boolean.parseBoolean(STATE.getProperty(enabledKey(id), "false"));
        MODULES.add(entry);

        if (entry.enabled) {
            try {
                module.onEnable(context);
            } catch (Throwable throwable) {
                entry.enabled = false;
                NovaClient.LOGGER.warning("Could not enable saved module " + id + ": " + throwable);
            }
        }
    }

    public static List<ModuleEntry> modules() {
        return List.copyOf(MODULES);
    }

    public static Path moduleDirectory() {
        return moduleDirectory;
    }

    public static int externalModuleCount() {
        return (int) MODULES.stream().filter(ModuleEntry::external).count();
    }

    public static void toggleById(String moduleId) {
        for (ModuleEntry entry : MODULES) {
            if (entry.module.id().equals(moduleId)) {
                setEnabled(entry, !entry.enabled);
                return;
            }
        }
        NovaClient.LOGGER.warning("Unknown Nova module keybind target: " + moduleId);
    }

    public static void setEnabled(ModuleEntry entry, boolean enabled) {
        if (entry.enabled == enabled) return;
        try {
            if (enabled) {
                entry.module.onEnable(context);
            } else {
                entry.module.onDisable(context);
            }
            entry.enabled = enabled;
            saveState();
        } catch (Throwable throwable) {
            NovaClient.LOGGER.warning("Module state change failed for " + entry.module.id() + ": " + throwable);
        }
    }

    public static void saveState() {
        if (stateFile == null) return;
        for (ModuleEntry entry : MODULES) {
            String id = entry.module.id();
            STATE.setProperty(enabledKey(id), Boolean.toString(entry.enabled));
            for (ModuleSetting<?> setting : entry.settings) {
                STATE.setProperty(settingKey(id, setting.id()), setting.serialize());
            }
        }
        try {
            Files.createDirectories(stateFile.getParent());
            try (OutputStream output = Files.newOutputStream(stateFile)) {
                STATE.store(output, "Nova Client module states and settings");
            }
        } catch (IOException exception) {
            NovaClient.LOGGER.warning("Could not save Nova Client state: " + exception.getMessage());
        }
    }

    private static String enabledKey(String moduleId) {
        return "module." + moduleId + ".enabled";
    }

    private static String settingKey(String moduleId, String settingId) {
        return "module." + moduleId + ".setting." + settingId;
    }

    public static final class ModuleEntry {
        private final ClientModule module;
        private final List<ModuleSetting<?>> settings;
        private final boolean external;
        private boolean enabled;

        private ModuleEntry(ClientModule module, List<ModuleSetting<?>> settings, boolean external) {
            this.module = module;
            this.settings = settings;
            this.external = external;
        }

        public ClientModule module() {
            return module;
        }

        public List<ModuleSetting<?>> settings() {
            return settings;
        }

        public boolean enabled() {
            return enabled;
        }

        public boolean external() {
            return external;
        }
    }
}
