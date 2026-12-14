package dev.adastra.test;

import dev.adastra.AdAstra;
import dev.adastra.AdAstraConfig;
import dev.adastra.sky.Skies;
import dev.adastra.sky.Sky;
import dev.adastra.sky.StarField;
import dev.adastra.sky.StarPose;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Starts the game, checks that the sky is turned the right way (Polaris to the north, the stars
 * rising in the east, constellations not mirrored) and takes screenshots of famous constellations
 * and of the Milky Way. Screenshots land in build/run/clientGameTest/screenshots/.
 */
public class SkyScreenshotTest implements FabricClientGameTest {
	private static final double DAY = 24000.0;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("gamerule advance_time false");
			world.getServer().runCommand("gamerule advance_weather false");
			world.getServer().runCommand("weather clear");
			world.getServer().runCommand("gamemode spectator @a");
			context.runOnClient(mc -> {
				mc.options.fov().set(70);
				mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
			});

			orientation(context, world);
			Sky.Resolved sky = Skies.current();
			for (String[] shot : new String[][] {
				{"Alnilam", "orion"}, {"Megrez", "big_dipper"}, {"Acrux", "southern_cross"}, {"Antares", "scorpius"},
				{"Kaus Media", "milky_way_sagittarius"}, {"Sadr", "milky_way_cygnus"}, {"Alcyone", "pleiades"}, {"Polaris", "polaris"}}) {
				Sky.Star star = sky.stars().stream().filter(s -> s.name.equals(shot[0])).findFirst().orElseThrow();
				aimAtNight(context, world, star.ra, star.dec, true, "sky_" + shot[1]);
				if (shot[1].equals("orion")) {
					// Through a spyglass: the stars must stay, as small points.
					world.getServer().runCommand("gamemode creative @a");
					world.getServer().runCommand("item replace entity @a weapon.mainhand with spyglass");
					context.waitTicks(5);
					context.getInput().holdKey(options -> options.keyUse);
					context.waitTicks(25);
					context.takeScreenshot("sky_orion_spyglass");
					System.out.printf(Locale.ROOT, "[adastra-test] spyglass: stars shrunk for zoom %.2f%n", StarPose.zoom);
					// The same with no stars at all: what is left is not ours.
					dev.adastra.AdAstraConfig none = dev.adastra.AdAstraConfig.get().copy();
					none.starBrightness = 0.0;
					none.milkyWay = 0.0;
					none.backgroundStars = false;
					dev.adastra.AdAstraConfig.set(none);
					context.waitTicks(5);
					context.takeScreenshot("sky_orion_spyglass_no_stars");
					dev.adastra.AdAstraConfig.load();
					context.getInput().releaseKey(options -> options.keyUse);
					world.getServer().runCommand("item replace entity @a weapon.mainhand with air");
					world.getServer().runCommand("gamemode spectator @a");
					context.waitTicks(5);
				}
			}
			// Last, with the clouds on: the stars behind them, as the sky draws them (with Nimbus Clouds, if it is there).
			context.runOnClient(mc -> mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY));
			Sky.Star orion = sky.stars().stream().filter(s -> s.name.equals("Alnilam")).findFirst().orElseThrow();
			aimAtNight(context, world, orion.ra, orion.dec, true, "sky_with_clouds");
			context.runOnClient(mc -> mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF));
		}
	}

	/** Where the sky has a direction of the catalog at this tick, in the world. */
	private static Vector3f worldDirection(ClientGameTestContext context, TestSingleplayerContext world, double ticks, double ra, double dec) {
		return worldDirection(context, world, ticks, ra, dec, true);
	}

	/** The same, with the coordinates already in the sky's frame when {@code convert} is false. */
	private static Vector3f worldDirection(ClientGameTestContext context, TestSingleplayerContext world, double ticks, double ra, double dec,
		boolean convert) {
		world.getServer().runCommand(String.format(Locale.ROOT, "time set %d", (long) ticks));
		context.waitTicks(4);
		Matrix4f pose = context.computeOnClient(mc -> StarPose.last == null ? null : new Matrix4f(StarPose.last));
		if (pose == null) {
			throw new IllegalStateException("The sky drew no stars of Ad Astra's");
		}
		double[] d = convert ? StarField.direction(ra, dec, AdAstraConfig.get().ecliptic()) : StarField.direction(ra, dec);
		return pose.transformDirection(new Vector3f((float) d[0], (float) d[1], (float) d[2])).normalize();
	}

	/**
	 * The pole low in the north (Polaris, or with the ecliptic the ecliptic's pole in Draco); a star an
	 * hour of right ascension east is where the other was an hour before.
	 */
	private static void orientation(ClientGameTestContext context, TestSingleplayerContext world) {
		boolean ecliptic = AdAstraConfig.get().ecliptic();
		System.out.printf(Locale.ROOT, "[adastra-test] frame %s, Orbits %s%n", ecliptic ? "ecliptic" : "equator", AdAstra.orbitsTurnsTheStars());
		Vector3f pole = ecliptic ? worldDirection(context, world, 18000, 18.0, 66.5607) : worldDirection(context, world, 18000, 2.53, 89.26);
		System.out.printf(Locale.ROOT, "[adastra-test] pole at %s%n", pole);
		if (!(pole.z < -0.95 && Math.abs(pole.y) < 0.1)) {
			throw new IllegalStateException("The pole is not low in the north: " + pole);
		}
		if (AdAstra.orbitsTurnsTheStars()) {
			sunAmongTheStars(context, world);
			planets(context, world);
		}
		Vector3f five = worldDirection(context, world, 18000, 5.0, 0.0);
		Vector3f six = worldDirection(context, world, 19000, 6.0, 0.0);
		double off = Math.toDegrees(five.angle(six));
		System.out.printf(Locale.ROOT, "[adastra-test] RA 6h an hour later is %.2f degrees from where RA 5h was%n", off);
		// Vanilla's sky turns unevenly through the day (an eased curve), so not exactly 15 degrees an hour;
		// mirrored, it would be some 30 degrees off.
		if (off > 8.0) {
			throw new IllegalStateException("The sky is mirrored: right ascension runs the wrong way (" + off + " degrees)");
		}
		// Stars rise in the east (+X) and set in the west.
		Vector3f later = worldDirection(context, world, 19000, 5.0, 0.0);
		System.out.printf(Locale.ROOT, "[adastra-test] RA 5h at midnight %s, an hour later %s%n", five, later);
		if ((five.x > 0) != (later.y > five.y)) {
			throw new IllegalStateException("The stars rise in the west");
		}
	}

	/**
	 * With Orbits: the stars turned by the sun's longitude, once (not again by Ad Astra), so the sun
	 * stands at its ecliptic longitude among the stars, and the planets along the zodiac.
	 */
	private static void sunAmongTheStars(ClientGameTestContext context, TestSingleplayerContext world) {
		for (long ticks : new long[] {6000, 24000L * 20 + 6000, 24000L * 61 + 18000, 24000L * 200 + 1000}) {
			world.getServer().runCommand("time set " + ticks);
			context.waitTicks(4);
			double turned = ((StarPose.starAngle - StarPose.sunAngle) % 360.0 + 360.0) % 360.0;
			double longitude = orbitsSunLongitude(ticks);
			double off = Math.abs(((turned - longitude) % 360.0 + 540.0) % 360.0 - 180.0);
			System.out.printf(Locale.ROOT, "[adastra-test] t=%d: stars turned %.2f, Orbits' sun longitude %.2f%n", ticks, turned, longitude);
			if (off > 0.5) {
				throw new IllegalStateException("The stars are not turned by the sun's longitude: " + turned + " against " + longitude);
			}
		}
	}

	/** Orbits' sun longitude, read by reflection (Orbits is only there at run time). */
	private static double orbitsSunLongitude(long ticks) {
		try {
			Class<?> systems = Class.forName("dev.orbits.sky.SolarSystems");
			Object system = systems.getMethod("current").invoke(null);
			Class<?> planets = Class.forName("dev.orbits.orbit.Planets");
			return (double) planets.getMethod("sunLongitude", Class.forName("dev.orbits.orbit.SolarSystem"), double.class)
				.invoke(null, system, (double) ticks);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/**
	 * With Orbits: Jupiter and Mars where Orbits puts them, as ecliptic longitude and latitude, so the
	 * screenshot shows whether the planet sits on the zodiac among its stars.
	 */
	private static void planets(ClientGameTestContext context, TestSingleplayerContext world) {
		for (String id : new String[] {"jupiter", "mars", "saturn"}) {
			// The first good night: the planet high at midnight.
			for (int day = 0; day < 400; day += 3) {
				long t = day * 24000L + 18000L;
				double[] at = orbitsPlanet(id, t);
				if (at[2] > 0.75) {
					System.out.printf(Locale.ROOT, "[adastra-test] %s on day %d: ecliptic longitude %.1f, latitude %.1f%n", id, day, at[0], at[1]);
					aim(context, world, t, at[0] / 15.0, at[1], false, "planet_" + id);
					break;
				}
			}
		}
	}

	/** A planet's ecliptic longitude and latitude, and how high it is, from Orbits. */
	private static double[] orbitsPlanet(String id, long ticks) {
		try {
			Class<?> systems = Class.forName("dev.orbits.sky.SolarSystems");
			Object system = systems.getMethod("current").invoke(null);
			Class<?> solarSystem = Class.forName("dev.orbits.orbit.SolarSystem");
			Object body = solarSystem.getMethod("body", String.class).invoke(system, id);
			Class<?> planets = Class.forName("dev.orbits.orbit.Planets");
			java.lang.reflect.Method see = null;
			for (java.lang.reflect.Method m : planets.getMethods()) {
				if (m.getName().equals("see") && m.getParameterCount() == 3 && m.getParameterTypes()[1] == body.getClass()) {
					see = m;
				}
			}
			Object sighting = see.invoke(null, system, body, (double) ticks);
			double elongation = (double) sighting.getClass().getMethod("elongation").invoke(sighting);
			double latitude = (double) sighting.getClass().getMethod("latitude").invoke(sighting);
			double longitude = ((orbitsSunLongitude(ticks) + elongation) % 360.0 + 360.0) % 360.0;
			Class<?> sunPath = Class.forName("dev.orbits.orbit.SunPath");
			double height = (double) sunPath.getMethod("height", double.class, double.class, double.class).invoke(null, (double) ticks, elongation, latitude);
			return new double[] {longitude, latitude, height};
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The first night the star is high, then looks at it. */
	private static void aimAtNight(ClientGameTestContext context, TestSingleplayerContext world, double ra, double dec, boolean convert, String name) {
		double best = -2.0;
		double when = 18000;
		for (int day = 0; day < 100; day += 4) {
			for (double hour : new double[] {14500, 16000, 18000, 20000, 21500}) {
				double t = day * DAY + hour;
				Vector3f d = worldDirection(context, world, t, ra, dec, convert);
				if (d.y > best) {
					best = d.y;
					when = t;
				}
			}
			if (best > 0.85) {
				break;
			}
		}
		aim(context, world, when, ra, dec, convert, name);
	}

	/** Looks at a place of the sky at this tick and takes a screenshot. */
	private static void aim(ClientGameTestContext context, TestSingleplayerContext world, double when, double ra, double dec, boolean convert, String name) {
		Vector3f d = worldDirection(context, world, when, ra, dec, convert);
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float pitch = (float) -Math.toDegrees(Math.asin(d.y));
		System.out.printf(Locale.ROOT, "[adastra-test] %s: t=%.0f altitude %.0f yaw %.1f pitch %.1f%n", name, when,
			Math.toDegrees(Math.asin(d.y)), yaw, pitch);
		world.getServer().runCommand(String.format(Locale.ROOT, "tp @a 0 120 0 %.2f %.2f", yaw, pitch));
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		context.waitTicks(5);
		context.takeScreenshot(name);
	}
}
