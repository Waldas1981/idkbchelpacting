package io.github.waldas1981.sparbot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import io.github.waldas1981.sparbot.command.SparBotCommands;
import io.github.waldas1981.sparbot.config.ConfigManager;
import io.github.waldas1981.sparbot.entity.ModEntityTypes;
import io.github.waldas1981.sparbot.manager.SparBotManager;

/**
 * Common/server entrypoint for SparBot (Minecraft Java Edition 26.3, Fabric).
 */
public final class SparBotMod implements ModInitializer {
	public static final String MOD_ID = "sparbot";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static ConfigManager configManager;
	private static SparBotManager botManager;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		configManager = new ConfigManager(LOGGER);
		configManager.reload();
		botManager = new SparBotManager(configManager, LOGGER);

		ModEntityTypes.register();

		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
				SparBotCommands.register(dispatcher, botManager));

		ServerTickEvents.END_SERVER_TICK.register(botManager::onServerTick);

		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) ->
				botManager.onPlayerDisconnect(listener.getPlayer(), server));

		ServerLifecycleEvents.SERVER_STOPPING.register(server ->
				botManager.despawnAll(server, "server stopping"));

		LOGGER.info("[SparBot] Initialized for Minecraft 26.3 (private authorized sparring only).");
	}
}
