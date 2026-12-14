package dev.adastra.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.Projection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The projection the world is drawn with: its field of view, after a spyglass or a zoom mod has narrowed it. */
@Mixin(Camera.class)
public interface CameraAccessor {
	@Accessor("projection")
	Projection adastra$projection();
}
