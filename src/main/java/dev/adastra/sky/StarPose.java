package dev.adastra.sky;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/** How the sky turned the stars last frame: where a star of the catalog is in the world's sky (for tests and tools). */
public final class StarPose {
	public static volatile @Nullable Matrix4f last;
	/** The zoom the stars were last shrunk for. */
	public static volatile float zoom = 1.0F;
	/** The sun's and the stars' angles the sky was last drawn with, in degrees. */
	public static volatile float sunAngle;
	public static volatile float starAngle;

	private StarPose() {
	}
}
