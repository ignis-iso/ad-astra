package dev.adastra.sky;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * The stars as the sky draws them: one small square each, 100 blocks away, like vanilla's, grouped
 * by colour and brightness (the sky draws each group in one colour, as vanilla draws all its stars).
 *
 * <p>Directions are in the frame of vanilla's star buffer: the sky turns it about X once a day, so X
 * is the celestial pole. Seen from the equator, as Minecraft's sun passes overhead: the celestial
 * equator is the sun's path, the poles lie on the north and south horizons.
 */
public final class StarField {
	public static final double DISTANCE = 100.0;
	/** Brightness steps per colour. */
	private static final int LEVELS = 16;

	/** The galaxy's north pole and the longitude of the celestial pole in galactic coordinates (J2000). */
	private static final double NGP_RA = Math.toRadians(192.85948);
	private static final double NGP_DEC = Math.toRadians(27.12825);
	private static final double NCP_L = Math.toRadians(122.93192);

	private StarField() {
	}

	/**
	 * How the player sees them.
	 *
	 * @param size       the stars' size against the defaults
	 * @param brightness the named and background stars' brightness against the defaults
	 * @param milkyWay   the Milky Way's brightness (0 for none)
	 * @param background whether to draw the faint random stars
	 * @param colors     the stars in their colours (or all white, as vanilla's)
	 * @param ecliptic   the sun's path is the ecliptic, not the celestial equator: the sun, the moon
	 *                   and the planets (of Orbits) then go through the zodiac's constellations, and
	 *                   the sky turns about the ecliptic's pole, in Draco, not about Polaris
	 */
	public record Settings(double size, double brightness, double milkyWay, boolean background, boolean colors, boolean ecliptic) {
		public static final Settings DEFAULT = new Settings(1.0, 1.0, 1.0, true, true, false);
	}

	/** Quads drawn in one colour: {@code red}, {@code green}, {@code blue} times {@code intensity}. */
	public record Group(int firstVertex, int quads, float red, float green, float blue, float intensity) {
	}

	/**
	 * @param vertices x, y, z of each vertex, four to a quad, group after group
	 */
	public record Built(float[] vertices, List<Group> groups) {
		public int quadCount() {
			return vertices.length / 12;
		}

		/**
		 * The same stars, each shrunk about its centre by {@code zoom}: through a spyglass or a zoom mod
		 * a star keeps its size on the screen, as a star's light does in a telescope, instead of
		 * growing into a big square.
		 */
		public Built zoomed(float zoom) {
			if (zoom <= 1.0F) {
				return this;
			}
			float[] out = new float[vertices.length];
			for (int q = 0; q < vertices.length; q += 12) {
				for (int axis = 0; axis < 3; axis++) {
					float centre = (vertices[q + axis] + vertices[q + 3 + axis] + vertices[q + 6 + axis] + vertices[q + 9 + axis]) * 0.25F;
					for (int k = 0; k < 12; k += 3) {
						out[q + k + axis] = centre + (vertices[q + k + axis] - centre) / zoom;
					}
				}
			}
			return new Built(out, groups);
		}

		public int largestGroup() {
			int most = 0;
			for (Group g : groups) {
				most = Math.max(most, g.quads());
			}
			return most;
		}
	}

	/** One star to draw: its direction, half its width, colour and brightness. */
	record Point(double x, double y, double z, double half, int rgb, int level) {
	}

	/** A direction from right ascension (hours) and declination (degrees). */
	public static double[] direction(double raHours, double decDegrees) {
		double a = Math.toRadians(raHours * 15.0);
		double d = Math.toRadians(decDegrees);
		// North pole towards -X; right ascension grows against the sky's daily turn, as it does in the sky.
		return new double[] {-Math.sin(d), Math.cos(d) * Math.cos(a), -Math.cos(d) * Math.sin(a)};
	}

	/** The tilt of the Earth's axis: between the celestial equator and the ecliptic (J2000). */
	private static final double OBLIQUITY = Math.toRadians(23.4392911);

	/** A direction, in the frame the settings pick. */
	public static double[] direction(double raHours, double decDegrees, boolean ecliptic) {
		if (!ecliptic) {
			return direction(raHours, decDegrees);
		}
		double[] e = toEcliptic(raHours, decDegrees);
		return direction(e[0], e[1]);
	}

	/** Right ascension (hours) and declination (degrees) to ecliptic longitude (in hours, as 15 degrees) and latitude (degrees). */
	public static double[] toEcliptic(double raHours, double decDegrees) {
		double a = Math.toRadians(raHours * 15.0);
		double d = Math.toRadians(decDegrees);
		double sinB = Math.sin(d) * Math.cos(OBLIQUITY) - Math.cos(d) * Math.sin(OBLIQUITY) * Math.sin(a);
		double l = Math.atan2(Math.sin(a) * Math.cos(OBLIQUITY) + Math.tan(d) * Math.sin(OBLIQUITY), Math.cos(a));
		double hours = Math.toDegrees(l) / 15.0;
		return new double[] {((hours % 24.0) + 24.0) % 24.0, Math.toDegrees(Math.asin(Math.clamp(sinB, -1.0, 1.0)))};
	}

	/** Galactic longitude and latitude (degrees) to right ascension (hours) and declination (degrees). */
	public static double[] fromGalactic(double l, double b) {
		double lr = Math.toRadians(l);
		double br = Math.toRadians(b);
		double sinDec = Math.sin(br) * Math.sin(NGP_DEC) + Math.cos(br) * Math.cos(NGP_DEC) * Math.cos(NCP_L - lr);
		double dec = Math.asin(Math.clamp(sinDec, -1.0, 1.0));
		double y = Math.cos(br) * Math.sin(NCP_L - lr);
		double x = Math.sin(br) * Math.cos(NGP_DEC) - Math.cos(br) * Math.sin(NGP_DEC) * Math.cos(NCP_L - lr);
		double ra = NGP_RA + Math.atan2(y, x);
		double hours = Math.toDegrees(ra) / 15.0;
		return new double[] {((hours % 24.0) + 24.0) % 24.0, Math.toDegrees(dec)};
	}

	/** How bright a star of this magnitude shows, 0 to 1 (vanilla's stars are all about 0.5). */
	static double intensity(double mag) {
		return Math.clamp(1.12 - 0.165 * mag, 0.1, 1.0);
	}

	/** Half the width of a star of this magnitude, 100 blocks away (vanilla's: 0.15 to 0.25). */
	static double half(double mag) {
		return Math.clamp(0.36 - 0.04 * mag, 0.12, 0.45);
	}

	/** A star's colour from its B-V index: softened towards white, as the game's palette is. */
	public static int colorOf(double bv) {
		if (bv < -0.1) {
			return 0xC2D4FF;
		} else if (bv < 0.15) {
			return 0xE4ECFF;
		} else if (bv < 0.45) {
			return 0xFFFFFF;
		} else if (bv < 0.8) {
			return 0xFFF4DC;
		} else if (bv < 1.15) {
			return 0xFFE2B8;
		} else if (bv < 1.45) {
			return 0xFFD09A;
		}
		return 0xFFBC84;
	}

	public static Built build(Sky.Resolved sky, Settings settings) {
		List<Point> points = new ArrayList<>();
		for (Sky.Star star : sky.stars()) {
			double[] d = direction(star.ra, star.dec, settings.ecliptic());
			int rgb = !settings.colors() ? 0xFFFFFF : star.color != null ? Sky.parseColor(star.color) : colorOf(star.bv);
			points.add(new Point(d[0], d[1], d[2], half(star.mag) * settings.size(), rgb, level(intensity(star.mag) * settings.brightness())));
		}
		if (settings.background() && sky.background() != null) {
			background(sky.background(), settings, points);
		}
		if (settings.milkyWay() > 0.0 && sky.milkyWay() != null && sky.milkyWay().enabled) {
			milkyWay(sky.milkyWay(), settings, points);
		}
		return pack(points);
	}

	private static int level(double intensity) {
		return Math.clamp((int) Math.round(intensity * LEVELS), 1, LEVELS);
	}

	/** How fast faint stars outnumber bright ones: about three times more for each magnitude fainter. */
	private static final double COUNT_GROWTH = 0.47;

	private static void background(Sky.Background bg, Settings settings, List<Point> points) {
		SplittableRandom random = new SplittableRandom(bg.seed);
		double[] ngp = direction(12.857, 27.128, settings.ecliptic());
		double low = Math.pow(10.0, COUNT_GROWTH * bg.brightest);
		double high = Math.pow(10.0, COUNT_GROWTH * bg.faintest);
		int made = 0;
		while (made < bg.count) {
			// Evenly over the sphere...
			double z = random.nextDouble(-1.0, 1.0);
			double a = random.nextDouble(0.0, 2.0 * Math.PI);
			double r = Math.sqrt(1.0 - z * z);
			double x = z;
			double y = r * Math.cos(a);
			double w = r * Math.sin(a);
			// ...but thicker towards the Milky Way, as the faint stars are: about twice as many on it as at its poles.
			double sinB = x * ngp[0] + y * ngp[1] + w * ngp[2];
			if (random.nextDouble() > 0.45 + 0.55 * Math.exp(-sq(sinB / 0.35))) {
				continue;
			}
			// Many more faint stars than bright ones, as in the sky.
			double mag = Math.log10(low + random.nextDouble() * (high - low)) / COUNT_GROWTH;
			int rgb = settings.colors() ? colorOf(random.nextDouble(-0.2, 1.6)) : 0xFFFFFF;
			points.add(new Point(x, y, w, half(mag) * settings.size(), rgb, level(intensity(mag) * settings.brightness())));
			made++;
		}
	}

	private static void milkyWay(Sky.MilkyWay mw, Settings settings, List<Point> points) {
		SplittableRandom random = new SplittableRandom(mw.seed);
		int outer = Sky.parseColor(mw.color);
		int core = Sky.parseColor(mw.core);
		int made = 0;
		int tries = 0;
		while (made < mw.points && tries++ < mw.points * 20) {
			double l = random.nextDouble(0.0, 360.0);
			double fromCentre = Math.min(l, 360.0 - l);
			// Densest towards the centre, in Sagittarius; a second glow in Cygnus.
			double weight = 0.30 + 0.70 * Math.exp(-sq(fromCentre / 55.0)) + 0.30 * Math.exp(-sq((l - 78.0) / 22.0));
			if (random.nextDouble() > weight) {
				continue;
			}
			// Wider round the bulge.
			double spread = mw.width * (3.2 + 5.5 * Math.exp(-sq(fromCentre / 22.0)));
			double b = random.nextGaussian() * spread;
			// The Great Rift: dust dims a lane just north of the plane from Cygnus to Sagittarius.
			if (mw.rift && l < 85.0 && Math.abs(b - 1.2 * mw.width) < 1.6 * mw.width && random.nextDouble() < 0.78) {
				continue;
			}
			double[] eq = fromGalactic(l, b);
			double[] d = direction(eq[0], eq[1], settings.ecliptic());
			double glow = Math.exp(-sq(b / (spread * 1.3)));
			double intensity = (0.22 + 0.60 * glow * random.nextDouble()) * (0.7 + 0.6 * weight) * settings.milkyWay() * mw.brightness;
			boolean warm = random.nextDouble() < Math.exp(-sq(fromCentre / 35.0));
			int rgb = settings.colors() ? (warm ? core : outer) : 0xFFFFFF;
			double half = (0.09 + 0.10 * random.nextDouble()) * settings.size();
			points.add(new Point(d[0], d[1], d[2], half, rgb, Math.clamp((int) Math.round(intensity * LEVELS * 4), 1, LEVELS * 4) + 1000));
			made++;
		}
	}

	private static double sq(double x) {
		return x * x;
	}

	/** Sorted into groups, each a run of quads in the buffer. */
	private static Built pack(List<Point> points) {
		Map<Long, List<Point>> byGroup = new LinkedHashMap<>();
		for (Point p : points) {
			byGroup.computeIfAbsent(((long) p.rgb() << 16) | p.level(), k -> new ArrayList<>()).add(p);
		}
		List<Map.Entry<Long, List<Point>>> entries = new ArrayList<>(byGroup.entrySet());
		entries.sort(Comparator.comparingLong(Map.Entry::getKey));
		float[] v = new float[points.size() * 12];
		List<Group> groups = new ArrayList<>(entries.size());
		int at = 0;
		for (Map.Entry<Long, List<Point>> e : entries) {
			int first = at / 3;
			for (Point p : e.getValue()) {
				at = quad(v, at, p);
			}
			int rgb = (int) (e.getKey() >> 16);
			int level = (int) (e.getKey() & 0xFFFF);
			// The Milky Way's points are finer: 64 steps, marked above 1000.
			float intensity = level > 1000 ? (level - 1000) / (float) (LEVELS * 4) : level / (float) LEVELS;
			groups.add(new Group(first, e.getValue().size(), (rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F,
				intensity));
		}
		return new Built(v, groups);
	}

	/** A small square facing the middle, turned at random about its centre, as vanilla's are. */
	private static int quad(float[] v, int at, Point p) {
		double cx = p.x() * DISTANCE;
		double cy = p.y() * DISTANCE;
		double cz = p.z() * DISTANCE;
		// Two directions across the star: any not along it, then at right angles.
		double[] up = Math.abs(p.x()) < 0.9 ? new double[] {1.0, 0.0, 0.0} : new double[] {0.0, 1.0, 0.0};
		double[] u = normalize(cross(new double[] {p.x(), p.y(), p.z()}, up));
		double[] w = cross(new double[] {p.x(), p.y(), p.z()}, u);
		double spin = (Double.hashCode(p.x() * 7919.0 + p.z()) & 0xFFFF) / 65536.0 * Math.PI * 0.5;
		double c = Math.cos(spin) * p.half();
		double s = Math.sin(spin) * p.half();
		double[] a = {u[0] * c + w[0] * s, u[1] * c + w[1] * s, u[2] * c + w[2] * s};
		double[] b = {w[0] * c - u[0] * s, w[1] * c - u[1] * s, w[2] * c - u[2] * s};
		// Wound to face the middle, where the camera is, as vanilla's are.
		double[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
		for (double[] k : corners) {
			v[at++] = (float) (cx + a[0] * k[0] + b[0] * k[1]);
			v[at++] = (float) (cy + a[1] * k[0] + b[1] * k[1]);
			v[at++] = (float) (cz + a[2] * k[0] + b[2] * k[1]);
		}
		return at;
	}

	private static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	private static double[] normalize(double[] a) {
		double n = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
		return new double[] {a[0] / n, a[1] / n, a[2] / n};
	}
}
