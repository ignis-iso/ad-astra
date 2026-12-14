package dev.adastra.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StarFieldTest {
	static Sky earth() {
		var in = StarFieldTest.class.getResourceAsStream("/assets/adastra/adastra/skies/earth.json");
		return Sky.read(new InputStreamReader(in, StandardCharsets.UTF_8));
	}

	private static Sky.Star star(Sky sky, String name) {
		return sky.stars.stream().filter(s -> s.name.equals(name)).findFirst().orElseThrow();
	}

	private static double apart(Sky.Star a, Sky.Star b) {
		double[] p = StarField.direction(a.ra, a.dec);
		double[] q = StarField.direction(b.ra, b.dec);
		return Math.toDegrees(Math.acos(Math.clamp(p[0] * q[0] + p[1] * q[1] + p[2] * q[2], -1.0, 1.0)));
	}

	@Test
	void constellationsKeepTheirShapes() {
		Sky sky = earth();
		// Orion's belt is about 2.7 degrees long; the pointers of the Big Dipper 5.4 apart; Polaris 28.7 from Dubhe.
		double belt = apart(star(sky, "Mintaka"), star(sky, "Alnitak"));
		double pointers = apart(star(sky, "Dubhe"), star(sky, "Merak"));
		double polaris = apart(star(sky, "Dubhe"), star(sky, "Polaris"));
		System.out.printf(Locale.ROOT, "belt %.2f, pointers %.2f, Dubhe to Polaris %.2f%n", belt, pointers, polaris);
		assertEquals(2.74, belt, 0.1);
		assertEquals(5.4, pointers, 0.15);
		assertEquals(28.7, polaris, 0.3);
		assertTrue(sky.stars.size() > 200);
	}

	@Test
	void polarisIsAtThePole() {
		double[] d = StarField.direction(2.53, 89.26);
		// The pole is -X, the axis the sky turns about.
		assertTrue(d[0] < -0.999, "Polaris " + d[0]);
	}

	@Test
	void theGalaxyIsWhereItIs() {
		// The galactic centre, in Sagittarius, and the galaxy's north pole, in Coma Berenices.
		double[] centre = StarField.fromGalactic(0.0, 0.0);
		double[] pole = StarField.fromGalactic(0.0, 90.0);
		assertEquals(17.76, centre[0], 0.02);
		assertEquals(-28.94, centre[1], 0.05);
		assertEquals(27.13, pole[1], 0.05);
	}

	@Test
	void theMilkyWayLiesAlongThePlane() {
		Sky.MilkyWay mw = new Sky.MilkyWay();
		Sky.Resolved sky = new Sky.Resolved("test", List.of(), mw, null);
		StarField.Built built = StarField.build(sky, StarField.Settings.DEFAULT);
		int near = 0;
		int all = built.quadCount();
		// Each quad's centre, against the galactic pole.
		double[] ngp = StarField.direction(12.857, 27.128);
		float[] v = built.vertices();
		for (int q = 0; q < all; q++) {
			double x = 0;
			double y = 0;
			double z = 0;
			for (int k = 0; k < 4; k++) {
				x += v[q * 12 + k * 3];
				y += v[q * 12 + k * 3 + 1];
				z += v[q * 12 + k * 3 + 2];
			}
			double n = Math.sqrt(x * x + y * y + z * z);
			double b = Math.toDegrees(Math.asin((x * ngp[0] + y * ngp[1] + z * ngp[2]) / n));
			near += Math.abs(b) < 12.0 ? 1 : 0;
		}
		System.out.printf(Locale.ROOT, "Milky Way: %d points, %.0f%% within 12 degrees of the plane, %d draws%n", all, 100.0 * near / all,
			built.groups().size());
		assertEquals(mw.points, all);
		assertTrue(near > 0.85 * all);
		assertTrue(built.groups().size() < 200);
	}

	@Test
	void aSkyCanAddToAnother() {
		Sky mine = Sky.read(new StringReader("""
			{"include": ["adastra:earth"], "stars": [{"name": "Home", "ra": 1, "dec": 2, "mag": 0, "color": "#FF0000"}]}
			"""));
		Map<String, Sky> skies = Map.of("adastra:earth", earth(), "mine", mine);
		List<String> problems = new ArrayList<>();
		Sky.Resolved r = Sky.resolve("mine", skies::get, problems);
		assertTrue(problems.isEmpty(), problems.toString());
		assertEquals(earth().stars.size() + 1, r.stars().size());
		assertEquals("Home", r.stars().get(r.stars().size() - 1).name);
		assertTrue(r.milkyWay() != null && r.background() != null);
		// A sky that includes itself is cut short, not looped.
		Sky loop = Sky.read(new StringReader("{\"include\": [\"loop\"]}"));
		Sky.resolve("loop", Map.of("loop", loop)::get, problems);
		assertEquals(1, problems.size());
	}
}
