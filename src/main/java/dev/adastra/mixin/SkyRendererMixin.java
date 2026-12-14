package dev.adastra.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.adastra.AdAstra;
import dev.adastra.AdAstraConfig;
import dev.adastra.sky.Skies;
import dev.adastra.sky.StarField;
import dev.adastra.sky.StarPose;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

/**
 * Draws the sky's own stars and the Milky Way instead of vanilla's random ones: in the same place
 * of the sky, with the same pipeline and the same fade with daylight, one draw per colour.
 */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@Shadow
	@Final
	private RenderSystem.AutoStorageIndexBuffer quadIndices;

	@Unique
	private StarField.@Nullable Built adastra$field;
	@Unique
	private @Nullable GpuBuffer adastra$buffer;
	@Unique
	private int adastra$version = -1;
	@Unique
	private @Nullable Matrix4f adastra$pose;
	/** The stars as built, before any zoom, and the zoom the buffer holds them at. */
	@Unique
	private StarField.@Nullable Built adastra$base;
	@Unique
	private float adastra$zoom = 1.0F;

	/** Builds the stars again when the sky or the config changed, before the sky's render pass opens. */
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void adastra$extract(ClientLevel level, float partialTicks, Camera camera, SkyRenderState state, CallbackInfo ci) {
		float zoom = adastra$zoom(camera);
		if (this.adastra$version != Skies.version() || this.adastra$base == null) {
			this.adastra$version = Skies.version();
			this.adastra$base = this.adastra$build();
			this.adastra$upload(zoom);
		} else if (Math.abs(zoom - this.adastra$zoom) > 0.02F * zoom) {
			this.adastra$upload(zoom);
		}
		StarField.Built field = this.adastra$field;
		if (field != null) {
			this.quadIndices.getBuffer(6 * field.largestGroup());
		}
	}

	/**
	 * How many times the view is magnified against the player's field of view setting: 10 with a
	 * spyglass. Read from the projection the world is drawn with, so zoom mods count too.
	 */
	@Unique
	private static float adastra$zoom(Camera camera) {
		float fov = ((CameraAccessor) camera).adastra$projection().fov();
		if (!(fov > 0.0F && fov < 180.0F)) {
			fov = camera.getFov();
		}
		double setting = Minecraft.getInstance().options.fov().get();
		double zoom = Math.tan(Math.toRadians(setting) / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);
		// Below a fiftieth more, not zoomed.
		return Double.isFinite(zoom) && zoom > 1.02 ? (float) zoom : 1.0F;
	}

	@Unique
	private StarField.@Nullable Built adastra$build() {
		try {
			StarField.Built field = StarField.build(Skies.current(), AdAstraConfig.get().starField());
			return field.quadCount() == 0 ? null : field;
		} catch (RuntimeException e) {
			AdAstra.LOGGER.error("Could not build the sky's stars; showing vanilla's", e);
			return null;
		}
	}

	/** Puts the stars, shrunk for the zoom, in a new buffer. */
	@Unique
	private void adastra$upload(float zoom) {
		if (this.adastra$buffer != null) {
			this.adastra$buffer.close();
			this.adastra$buffer = null;
		}
		this.adastra$field = null;
		this.adastra$zoom = zoom;
		StarPose.zoom = zoom;
		StarField.Built base = this.adastra$base;
		if (base == null) {
			return;
		}
		StarField.Built field = base.zoomed(AdAstraConfig.get().starShrink(zoom));
		var format = DefaultVertexFormat.POSITION;
		float[] v = field.vertices();
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(field.quadCount() * 4 * format.getVertexSize())) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
			for (int i = 0; i < v.length; i += 3) {
				builder.addVertex(v[i], v[i + 1], v[i + 2]);
			}
			try (MeshData mesh = builder.buildOrThrow()) {
				this.adastra$buffer = RenderSystem.getDevice().createBuffer(() -> "Ad Astra stars", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
		this.adastra$field = field;
	}

	/*
	 * The draw itself is vanilla's, which sets up the pipeline (differently in 26.3 and 26.4); only
	 * the buffer, the index count and the draw call are swapped, the last for one draw per colour.
	 */

	@ModifyArg(method = "renderStars", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/systems/RenderSystem$AutoStorageIndexBuffer;getBuffer(I)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"))
	private int adastra$indices(int count) {
		StarField.Built field = this.adastra$field;
		return field != null && this.adastra$buffer != null ? 6 * field.largestGroup() : count;
	}

	@ModifyArg(method = "renderStars", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Vector4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"),
		index = 0)
	private Matrix4f adastra$pose(Matrix4f pose) {
		this.adastra$pose = new Matrix4f(pose);
		return pose;
	}

	@ModifyArg(method = "renderStars", at = @At(value = "INVOKE",
		target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setVertexBuffer(ILcom/mojang/renderpearl/api/buffers/GpuBufferSlice;)V"),
		index = 1)
	private GpuBufferSlice adastra$vertices(GpuBufferSlice vanilla) {
		GpuBuffer buffer = this.adastra$buffer;
		return this.adastra$field != null && buffer != null ? buffer.slice() : vanilla;
	}

	@WrapOperation(method = "renderStars", at = @At(value = "INVOKE",
		target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V"))
	private void adastra$draw(RenderPass pass, int indices, int instances, int firstIndex, int baseVertex, int firstInstance,
		Operation<Void> original, @Local(argsOnly = true) float starBrightness, @Local(argsOnly = true) PoseStack poseStack) {
		// The sky's turn alone, without the camera's: where a star of the catalog is in the world.
		StarPose.last = new Matrix4f(poseStack.last().pose());
		StarField.Built field = this.adastra$field;
		if (field == null || this.adastra$buffer == null || this.adastra$pose == null) {
			original.call(pass, indices, instances, firstIndex, baseVertex, firstInstance);
			return;
		}
		// Our buffer, set here at the draw: another mod (Orbits) may have swapped vanilla's for its own.
		pass.setVertexBuffer(0, this.adastra$buffer.slice());
		for (StarField.Group group : field.groups()) {
			float k = group.intensity() * starBrightness;
			if (k <= 0.0F) {
				continue;
			}
			GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
				.writeTransform(new Matrix4f(this.adastra$pose), new Vector4f(group.red() * k, group.green() * k, group.blue() * k, k));
			pass.setUniform("DynamicTransforms", transforms);
			pass.drawIndexed(6 * group.quads(), instances, 0, group.firstVertex(), firstInstance);
		}
	}

	@Inject(method = "renderSunMoonAndStars", at = @At("HEAD"))
	private void adastra$angles(RenderPass renderPass, PoseStack poseStack, float sunAngle, float moonAngle, float starAngle,
		MoonPhase phase, float rainBrightness, float starBrightness, CallbackInfo ci) {
		// The sky hands them over in radians.
		StarPose.sunAngle = (float) Math.toDegrees(sunAngle);
		StarPose.starAngle = (float) Math.toDegrees(starAngle);
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void adastra$close(CallbackInfo ci) {
		if (this.adastra$buffer != null) {
			this.adastra$buffer.close();
			this.adastra$buffer = null;
		}
	}
}
