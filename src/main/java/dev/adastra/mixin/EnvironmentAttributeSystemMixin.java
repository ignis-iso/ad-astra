package dev.adastra.mixin;

import dev.adastra.AdAstra;
import dev.adastra.AdAstraConfig;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The seasons: the stars turn once a year less than the sun, so the constellations up at midnight
 * change through the year, as in the real sky. Orbits does this itself, so it is left to it.
 */
@Mixin(EnvironmentAttributeSystem.class)
abstract class EnvironmentAttributeSystemMixin {
	@Inject(method = "addDynamicLayers", at = @At("TAIL"))
	private static void adastra$addSeasons(EnvironmentAttributeSystem.Builder builder, Level level, CallbackInfo ci) {
		if (!level.isClientSide() || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD || AdAstra.orbitsTurnsTheStars()) {
			return;
		}
		builder.addTimeBasedLayer(EnvironmentAttributes.STAR_ANGLE, (base, tick) -> {
			AdAstraConfig config = AdAstraConfig.get();
			if (!config.seasons) {
				return base;
			}
			double year = Math.max(1.0, config.yearLength) * 24000.0;
			double turned = 360.0 * (level.getDefaultClockTime() % (long) year) / year;
			return (float) ((base + turned) % 360.0);
		});
	}
}
