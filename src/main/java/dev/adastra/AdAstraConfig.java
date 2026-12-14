package dev.adastra;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import dev.adastra.sky.Skies;
import dev.adastra.sky.StarField;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;

/** config/adastra.json. */
public final class AdAstraConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("adastra.json");

	private static volatile AdAstraConfig current = new AdAstraConfig();

	/** Which sky: adastra:earth, or one from a resource pack or config/adastra/skies/. */
	public String sky = Skies.DEFAULT;
	/** The stars' size against the defaults. */
	public double starSize = 1.0;
	/** The named and the faint stars' brightness against the defaults. */
	public double starBrightness = 1.0;
	/** The Milky Way's brightness: 0 hides it. */
	public double milkyWay = 1.0;
	/** The faint unnamed stars between the named ones, as vanilla's. */
	public boolean backgroundStars = true;
	/** The stars in their own colours; off, all white as vanilla's. */
	public boolean starColors = true;
	/**
	 * The stars turn once a year less than the sun, so each season has its own constellations at
	 * night (vanilla keeps them fixed to the sun). Left to Orbits when it is installed: it does the same.
	 */
	public boolean seasons = true;
	/**
	 * What Minecraft's sun path is in the real sky. "equator": the celestial equator, so the sky turns
	 * about Polaris. "ecliptic": the sun's real path, so the sun, the moon and Orbits' planets go
	 * through the zodiac's constellations, and the sky turns about the ecliptic's pole, in Draco.
	 * "auto": the ecliptic with Orbits, the equator without.
	 */
	public String frame = "auto";
	/**
	 * How much the stars grow on the screen through a spyglass or a zoom mod: 0 keeps them the same
	 * size, 1 magnifies them as much as everything else (vanilla's big squares). At 0.5 a 10 times
	 * zoom makes them about 3 times bigger.
	 */
	public double zoomGrowth = 0.5;
	/** Minecraft days in a year. */
	public double yearLength = 96.0;

	public static AdAstraConfig get() {
		return current;
	}

	public String sky() {
		return sky == null || sky.isBlank() ? Skies.DEFAULT : sky.trim().toLowerCase(Locale.ROOT);
	}

	public StarField.Settings starField() {
		return new StarField.Settings(Math.clamp(starSize, 0.25, 4.0), Math.clamp(starBrightness, 0.0, 3.0), Math.clamp(milkyWay, 0.0, 4.0),
			backgroundStars, starColors, ecliptic());
	}

	/** How much to shrink the stars against a magnification, so that they grow by {@link #zoomGrowth} only. */
	public float starShrink(float zoom) {
		return (float) Math.pow(zoom, 1.0 - Math.clamp(zoomGrowth, 0.0, 1.0));
	}

	public boolean ecliptic() {
		String f = frame == null ? "auto" : frame.trim().toLowerCase(Locale.ROOT);
		return switch (f) {
			case "ecliptic" -> true;
			case "equator", "equatorial" -> false;
			default -> AdAstra.orbitsTurnsTheStars();
		};
	}

	/** Makes this the config and writes it. */
	public static void set(AdAstraConfig config) {
		current = config;
		Skies.changed();
		save(config);
	}

	public AdAstraConfig copy() {
		return GSON.fromJson(GSON.toJson(this), AdAstraConfig.class);
	}

	public static void load() {
		AdAstraConfig loaded = new AdAstraConfig();
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				AdAstraConfig read = GSON.fromJson(reader, AdAstraConfig.class);
				if (read != null) {
					loaded = read;
				}
			} catch (IOException | JsonParseException e) {
				AdAstra.LOGGER.warn("Could not read {}, using the defaults", FILE, e);
			}
		}
		current = loaded;
		Skies.changed();
		save(loaded);
	}

	private static void save(AdAstraConfig config) {
		try (Writer writer = Files.newBufferedWriter(FILE)) {
			GSON.toJson(config, writer);
		} catch (IOException e) {
			AdAstra.LOGGER.warn("Could not write {}", FILE, e);
		}
	}
}
