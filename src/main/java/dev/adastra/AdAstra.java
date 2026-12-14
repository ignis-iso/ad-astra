package dev.adastra;

import dev.adastra.sky.Skies;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AdAstra implements ClientModInitializer {
	public static final String MOD_ID = "adastra";
	public static final Logger LOGGER = LoggerFactory.getLogger("Ad Astra");

	/** Orbits turns the stars through the year itself. */
	public static boolean orbitsTurnsTheStars() {
		return FabricLoader.getInstance().isModLoaded("orbits");
	}

	@Override
	public void onInitializeClient() {
		AdAstraConfig.load();
		Skies.register();
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> AdAstraCommand.register(dispatcher));
	}
}
