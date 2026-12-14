package dev.adastra.sky;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * A sky as a JSON file describes it: named stars where they really are (right ascension and
 * declination, as in any star atlas), how bright (magnitude) and what colour, the Milky Way, and
 * the faint unnamed stars between them.
 *
 * <p>Read from {@code assets/<namespace>/adastra/skies/<name>.json} in resource packs (the mod's
 * own holds {@code adastra:earth}) and from {@code config/adastra/skies/<name>.json}. A sky can
 * {@code include} others and add stars to theirs. Every field has a default, so a file need only
 * give what it changes. See the README.
 */
public final class Sky {
	private static final Gson GSON = new Gson();

	public String name = "";
	/** Skies whose stars come first; this one's Milky Way and background replace theirs if it gives them. */
	public List<String> include = new ArrayList<>();
	public List<Star> stars = new ArrayList<>();
	public @Nullable MilkyWay milkyWay;
	public @Nullable Background background;

	public static final class Star {
		public String name = "";
		/** The constellation it belongs to: only for people reading the file and /adastra. */
		public String constellation = "";
		/** Right ascension, in hours (0 to 24). */
		public double ra;
		/** Declination, in degrees (-90 to 90). */
		public double dec;
		/** Apparent magnitude: lower is brighter (Sirius -1.46, the faintest seen by eye about 6). */
		public double mag = 3.0;
		/** B-V colour index: below 0 blue-white, 0.6 yellow like the sun, above 1.4 orange-red. */
		public double bv = 0.3;
		/** An exact colour instead of the one from bv, "#RRGGBB". */
		public @Nullable String color;
	}

	/** The Milky Way: a band of countless faint points along the galaxy's plane. */
	public static final class MilkyWay {
		public boolean enabled = true;
		/** How many points draw it. */
		public int points = 14000;
		public double brightness = 1.0;
		/** How wide it is against the real one. */
		public double width = 1.0;
		public long seed = 7;
		/** Its colour away from the centre, and towards it (Sagittarius). */
		public String color = "#C4CEFF";
		public String core = "#FFE4C4";
		/** The dark lane of dust from Cygnus to Sagittarius. */
		public boolean rift = true;
	}

	/** Faint stars scattered at random, as vanilla's are. */
	public static final class Background {
		public int count = 6000;
		public long seed = 10842;
		/** Their magnitudes, from the brightest to the faintest. */
		public double brightest = 4.5;
		public double faintest = 6.5;
	}

	/** A sky with its includes worked in: their stars, then its own. */
	public record Resolved(String name, List<Star> stars, @Nullable MilkyWay milkyWay, @Nullable Background background) {
	}

	/**
	 * Works in the includes. A sky that includes itself, directly or not, or one that is missing, is
	 * skipped and named in {@code problems}.
	 */
	public static Resolved resolve(String id, Function<String, @Nullable Sky> lookup, List<String> problems) {
		return resolve(id, lookup, problems, new ArrayList<>());
	}

	private static Resolved resolve(String id, Function<String, @Nullable Sky> lookup, List<String> problems, List<String> path) {
		Sky sky = lookup.apply(id);
		if (sky == null) {
			problems.add("no sky " + id);
			return new Resolved(id, List.of(), null, null);
		}
		if (path.contains(id)) {
			problems.add("a sky includes itself: " + String.join(" > ", path) + " > " + id);
			return new Resolved(id, List.of(), null, null);
		}
		path.add(id);
		List<Star> stars = new ArrayList<>();
		MilkyWay milkyWay = null;
		Background background = null;
		for (String other : sky.include) {
			Resolved inner = resolve(other, lookup, problems, path);
			stars.addAll(inner.stars());
			milkyWay = inner.milkyWay() != null ? inner.milkyWay() : milkyWay;
			background = inner.background() != null ? inner.background() : background;
		}
		path.remove(path.size() - 1);
		stars.addAll(sky.stars);
		return new Resolved(sky.name.isEmpty() ? id : sky.name, stars, sky.milkyWay != null ? sky.milkyWay : milkyWay,
			sky.background != null ? sky.background : background);
	}

	public static Sky read(Reader reader) {
		Sky sky = GSON.fromJson(reader, Sky.class);
		if (sky == null) {
			throw new JsonParseException("empty");
		}
		return sky.checked();
	}

	private Sky checked() {
		include = include == null ? new ArrayList<>() : new ArrayList<>(include);
		include.replaceAll(id -> id.toLowerCase(Locale.ROOT));
		stars = stars == null ? new ArrayList<>() : new ArrayList<>(stars);
		stars.removeIf(s -> s == null);
		for (Star star : stars) {
			if (!Double.isFinite(star.ra) || !Double.isFinite(star.dec) || !Double.isFinite(star.mag)) {
				throw new JsonParseException("star " + star.name + ": ra, dec and mag must be numbers");
			}
			star.ra = ((star.ra % 24.0) + 24.0) % 24.0;
			star.dec = Math.clamp(star.dec, -90.0, 90.0);
			star.mag = Math.clamp(star.mag, -5.0, 9.0);
			if (star.color != null) {
				parseColor(star.color);
			}
		}
		if (milkyWay != null) {
			milkyWay.points = Math.clamp(milkyWay.points, 0, 60000);
			milkyWay.brightness = Math.clamp(milkyWay.brightness, 0.0, 4.0);
			milkyWay.width = Math.clamp(milkyWay.width, 0.2, 5.0);
			parseColor(milkyWay.color);
			parseColor(milkyWay.core);
		}
		if (background != null) {
			background.count = Math.clamp(background.count, 0, 20000);
			background.brightest = Math.clamp(background.brightest, -2.0, 9.0);
			background.faintest = Math.clamp(background.faintest, background.brightest, 9.0);
		}
		return this;
	}

	/** "#RRGGBB" (or "RRGGBB") to 0xRRGGBB. */
	public static int parseColor(String color) {
		String hex = color == null ? "" : color.startsWith("#") ? color.substring(1) : color;
		if (hex.length() != 6) {
			throw new JsonParseException("not a colour: " + color);
		}
		try {
			return Integer.parseInt(hex, 16);
		} catch (NumberFormatException e) {
			throw new JsonParseException("not a colour: " + color);
		}
	}
}
