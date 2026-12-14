package dev.adastra.sky;

import dev.adastra.AdAstra;
import dev.adastra.AdAstraConfig;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The skies there are, by id: {@code <namespace>:<name>} from resource packs
 * ({@code assets/<namespace>/adastra/skies/<name>.json}), plain {@code <name>} from
 * {@code config/adastra/skies/}. The config's {@code sky} picks one.
 */
public final class Skies {
	public static final String DEFAULT = "adastra:earth";
	private static final String FOLDER = "adastra/skies";
	private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("adastra").resolve("skies");

	private static volatile Map<String, Sky> fromPacks = Map.of();
	private static volatile Map<String, Sky> fromConfig = Map.of();
	/** Bumped whenever what the sky should draw may have changed. */
	private static volatile int version;

	private Skies() {
	}

	public static void register() {
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Identifier.fromNamespaceAndPath(AdAstra.MOD_ID, "skies"),
			new SimpleReloadListener<Map<String, Sky>>() {
				@Override
				protected Map<String, Sky> prepare(PreparableReloadListener.SharedState state) {
					return fromPacks(state.resourceManager());
				}

				@Override
				protected void apply(Map<String, Sky> skies, PreparableReloadListener.SharedState state) {
					fromPacks = skies;
					reloadConfigFolder();
				}
			});
	}

	private static Map<String, Sky> fromPacks(ResourceManager manager) {
		Map<String, Sky> skies = new TreeMap<>();
		for (Map.Entry<Identifier, Resource> entry : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			Identifier file = entry.getKey();
			String name = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
			String id = file.getNamespace() + ":" + name;
			try (Reader reader = entry.getValue().openAsReader()) {
				skies.put(id, Sky.read(reader));
			} catch (IOException | RuntimeException e) {
				AdAstra.LOGGER.warn("Could not read the sky {}: {}", id, e.getMessage());
			}
		}
		return Collections.unmodifiableMap(skies);
	}

	/** Reads config/adastra/skies/ again. */
	public static void reloadConfigFolder() {
		Map<String, Sky> skies = new TreeMap<>();
		if (Files.isDirectory(CONFIG)) {
			try (DirectoryStream<Path> files = Files.newDirectoryStream(CONFIG, "*.json")) {
				for (Path file : files) {
					String name = file.getFileName().toString();
					String id = name.substring(0, name.length() - ".json".length()).toLowerCase(Locale.ROOT);
					try (Reader reader = Files.newBufferedReader(file)) {
						skies.put(id, Sky.read(reader));
					} catch (IOException | RuntimeException e) {
						AdAstra.LOGGER.warn("Could not read the sky {}: {}", file, e.getMessage());
					}
				}
			} catch (IOException e) {
				AdAstra.LOGGER.warn("Could not list {}", CONFIG, e);
			}
		}
		fromConfig = Collections.unmodifiableMap(skies);
		changed();
	}

	public static void changed() {
		version++;
	}

	public static int version() {
		return version;
	}

	public static Map<String, Sky> all() {
		Map<String, Sky> all = new TreeMap<>(fromPacks);
		all.putAll(fromConfig);
		all.putIfAbsent(DEFAULT, builtIn());
		return all;
	}

	public static Sky get(String id) {
		Sky sky = fromConfig.get(id);
		if (sky == null) {
			sky = fromPacks.get(id);
		}
		if (sky == null && id.equals(DEFAULT)) {
			sky = builtIn();
		}
		return sky;
	}

	/** The sky the config picks, its includes worked in; the default if it names none there is. */
	public static Sky.Resolved current() {
		String id = AdAstraConfig.get().sky();
		List<String> problems = new ArrayList<>();
		Sky.Resolved sky = Sky.resolve(get(id) != null ? id : DEFAULT, Skies::get, problems);
		for (String problem : problems) {
			AdAstra.LOGGER.warn("Sky {}: {}", id, problem);
		}
		return sky;
	}

	private static volatile Sky builtIn;

	/** The Earth's sky from the mod's jar, before the resources load. */
	public static Sky builtIn() {
		Sky sky = builtIn;
		if (sky == null) {
			try (InputStream in = Skies.class.getResourceAsStream("/assets/adastra/adastra/skies/earth.json")) {
				sky = Sky.read(new InputStreamReader(in, StandardCharsets.UTF_8));
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			builtIn = sky;
		}
		return sky;
	}
}
