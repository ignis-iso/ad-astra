package dev.adastra;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.adastra.sky.Skies;
import dev.adastra.sky.Sky;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** /adastra: the skies there are, which one shows, and where a star is. Client-side. */
final class AdAstraCommand {
	private AdAstraCommand() {
	}

	static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommands.literal("adastra")
			.then(ClientCommands.literal("sky")
				.executes(c -> skies(c.getSource()))
				.then(ClientCommands.argument("id", StringArgumentType.greedyString())
					.suggests((c, builder) -> {
						for (String id : Skies.all().keySet()) {
							if (id.startsWith(builder.getRemainingLowerCase())) {
								builder.suggest(id);
							}
						}
						return builder.buildFuture();
					})
					.executes(c -> sky(c.getSource(), StringArgumentType.getString(c, "id")))))
			.then(ClientCommands.literal("star")
				.then(ClientCommands.argument("name", StringArgumentType.greedyString())
					.suggests((c, builder) -> {
						for (Sky.Star star : Skies.current().stars()) {
							if (star.name.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
								builder.suggest(star.name);
							}
						}
						return builder.buildFuture();
					})
					.executes(c -> star(c.getSource(), StringArgumentType.getString(c, "name")))))
			.then(ClientCommands.literal("reload").executes(c -> {
				AdAstraConfig.load();
				Skies.reloadConfigFolder();
				c.getSource().sendFeedback(Component.translatable("adastra.command.reloaded"));
				return 1;
			})));
	}

	private static int skies(FabricClientCommandSource source) {
		String current = AdAstraConfig.get().sky();
		source.sendFeedback(Component.translatable("adastra.command.skies").withStyle(ChatFormatting.YELLOW));
		Skies.all().forEach((id, sky) -> {
			MutableComponent line = Component.literal(id.equals(current) ? " > " : "   ");
			line.append(Component.literal(id).withStyle(id.equals(current) ? ChatFormatting.AQUA : ChatFormatting.WHITE));
			if (!sky.name.isEmpty()) {
				line.append(Component.literal(" — " + sky.name).withStyle(ChatFormatting.GRAY));
			}
			source.sendFeedback(line);
		});
		return 1;
	}

	private static int sky(FabricClientCommandSource source, String id) {
		String wanted = id.trim().toLowerCase(Locale.ROOT);
		if (Skies.get(wanted) == null) {
			source.sendError(Component.translatable("adastra.command.no_sky", wanted));
			return 0;
		}
		AdAstraConfig config = AdAstraConfig.get().copy();
		config.sky = wanted;
		AdAstraConfig.set(config);
		source.sendFeedback(Component.translatable("adastra.command.sky_set", wanted).withStyle(ChatFormatting.AQUA));
		return 1;
	}

	/** Where a star is: its constellation and coordinates, and how bright. */
	private static int star(FabricClientCommandSource source, String name) {
		for (Sky.Star star : Skies.current().stars()) {
			if (star.name.equalsIgnoreCase(name.trim())) {
				source.sendFeedback(Component.translatable("adastra.command.star", Component.literal(star.name).withStyle(ChatFormatting.AQUA),
					star.constellation, String.format(Locale.ROOT, "%.0fh%02.0fm", Math.floor(star.ra), (star.ra % 1.0) * 60.0),
					String.format(Locale.ROOT, "%+.1f°", star.dec), String.format(Locale.ROOT, "%.2f", star.mag)));
				return 1;
			}
		}
		source.sendError(Component.translatable("adastra.command.no_star", name));
		return 0;
	}
}
