package io.github.waldas1981.sparbot.manager;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

import io.github.waldas1981.sparbot.config.ConfigManager;
import io.github.waldas1981.sparbot.core.DifficultyProfile;
import io.github.waldas1981.sparbot.core.LoadoutPreset;
import io.github.waldas1981.sparbot.core.PracticeMode;
import io.github.waldas1981.sparbot.core.ServerPolicy;
import io.github.waldas1981.sparbot.core.SparBotConfig;
import io.github.waldas1981.sparbot.entity.ModEntityTypes;
import io.github.waldas1981.sparbot.entity.SparringBotEntity;

/**
 * Tracks active sparring bots, enforces {@link ServerPolicy} continuously, and guarantees
 * clean removal of bots and temporary blocks on despawn, disconnect, or server shutdown.
 */
public final class SparBotManager {
	private final ConfigManager configManager;
	private final Logger logger;
	private int sequence = 1;
	private int policyCheckCounter = 0;

	public SparBotManager(ConfigManager configManager, Logger logger) {
		this.configManager = configManager;
		this.logger = logger;
	}

	public SparBotConfig config() {
		return this.configManager.get();
	}

	public ServerPolicy.PolicyDecision checkPolicy(MinecraftServer server) {
		ServerPolicy.EnvironmentSnapshot env = new ServerPolicy.EnvironmentSnapshot(
				server.isDedicatedServer(),
				server.isSingleplayer(),
				server.isPublished(),
				server.isUsingWhitelist(),
				server.getLocalIp(),
				server.getMaxPlayers()
		);
		return ServerPolicy.evaluate(env, this.configManager.get());
	}

	public record SpawnResult(@Nullable SparringBotEntity bot, String message) {
	}

	public SpawnResult spawnForPlayer(
			ServerPlayer player,
			DifficultyProfile difficulty,
			PracticeMode mode,
			LoadoutPreset loadout
	) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return new SpawnResult(null, "Server instance unavailable.");
		}
		ServerPolicy.PolicyDecision decision = checkPolicy(server);
		if (!decision.allowed()) {
			return new SpawnResult(null, "Blocked by safety policy: " + decision.reason());
		}

		List<SparringBotEntity> active = listActive(server);
		int cap = this.configManager.get().maxActiveBots;
		if (active.size() >= cap) {
			return new SpawnResult(null, "Active bot cap reached (" + active.size() + "/" + cap + "). Run /sparbot despawn first.");
		}

		ServerLevel level = player.level();
		SparringBotEntity bot = ModEntityTypes.SPARRING_BOT.create(level, EntitySpawnReason.COMMAND);
		if (bot == null) {
			return new SpawnResult(null, "Failed to instantiate sparring bot entity.");
		}

		double yawRad = Math.toRadians(player.getYRot());
		double spawnX = player.getX() - Math.sin(yawRad) * 4.0;
		double spawnY = player.getY();
		double spawnZ = player.getZ() + Math.cos(yawRad) * 4.0;
		float facingYaw = (player.getYRot() + 180.0f) % 360.0f;

		bot.snapTo(spawnX, spawnY, spawnZ, facingYaw, 0.0f);
		String label = "Trainer-" + (this.sequence++);
		bot.configure(label, player.getUUID(), player.getUUID(),
				new Vec3(spawnX, spawnY, spawnZ), difficulty, mode, loadout, this.configManager.get());

		if (!level.addFreshEntity(bot)) {
			return new SpawnResult(null, "World rejected adding sparring bot entity.");
		}

		this.logger.info("[SparBot] Spawned [BOT] {} ({}, {}, {}) for {} at ({}, {}, {}).",
				label, difficulty.id(), mode.id(), loadout.id(), player.getPlainTextName(),
				Math.round(spawnX), Math.round(spawnY), Math.round(spawnZ));
		return new SpawnResult(bot, "Spawned [BOT] " + label + " | difficulty=" + difficulty.id()
				+ " | mode=" + mode.id() + " | loadout=" + loadout.id());
	}

	public List<SparringBotEntity> listActive(MinecraftServer server) {
		List<SparringBotEntity> found = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof SparringBotEntity bot && !bot.isRemoved()) {
					found.add(bot);
				}
			}
		}
		return found;
	}

	public List<SparringBotEntity> listForOwner(MinecraftServer server, @Nullable UUID ownerUuid) {
		if (ownerUuid == null) {
			return listActive(server);
		}
		return listActive(server).stream()
				.filter(bot -> Objects.equals(bot.ownerUuid(), ownerUuid))
				.toList();
	}

	public int despawnAll(MinecraftServer server, String reason) {
		int removed = 0;
		for (ServerLevel level : server.getAllLevels()) {
			List<SparringBotEntity> bots = new ArrayList<>();
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof SparringBotEntity bot && !bot.isRemoved()) {
					bots.add(bot);
				}
			}
			for (SparringBotEntity bot : bots) {
				bot.cleanupTemporaryBlocks(level);
				bot.discard();
				removed++;
			}
		}
		if (removed > 0) {
			this.logger.info("[SparBot] Despawned {} bot(s): {}", removed, reason);
		}
		return removed;
	}

	public int despawnForOwner(MinecraftServer server, @Nullable UUID ownerUuid) {
		if (ownerUuid == null) {
			return despawnAll(server, "console command");
		}
		int removed = 0;
		for (ServerLevel level : server.getAllLevels()) {
			for (SparringBotEntity bot : listActiveInLevel(level)) {
				if (Objects.equals(bot.ownerUuid(), ownerUuid)) {
					bot.cleanupTemporaryBlocks(level);
					bot.discard();
					removed++;
				}
			}
		}
		return removed;
	}

	public void onPlayerDisconnect(ServerPlayer player, MinecraftServer server) {
		int removed = despawnForOwner(server, player.getUUID());
		if (removed > 0) {
			this.logger.info("[SparBot] Cleaned up {} bot(s) owned by disconnected player {}.",
					removed, player.getPlainTextName());
		}
	}

	/**
	 * Re-checks safety policy once per second so changing whitelist or LAN status mid-session
	 * immediately removes all active bots.
	 */
	public void onServerTick(MinecraftServer server) {
		this.policyCheckCounter++;
		if (this.policyCheckCounter < 20) {
			return;
		}
		this.policyCheckCounter = 0;

		List<SparringBotEntity> active = listActive(server);
		if (active.isEmpty()) {
			return;
		}
		ServerPolicy.PolicyDecision decision = checkPolicy(server);
		if (!decision.allowed()) {
			int removed = despawnAll(server, "policy revoked: " + decision.reason());
			server.getPlayerList().broadcastSystemMessage(
					Component.literal("[SparBot] Removed " + removed + " bot(s): " + decision.reason())
							.withStyle(ChatFormatting.RED),
					false);
		}
	}

	public List<String> reloadConfig(MinecraftServer server) {
		List<String> notices = new ArrayList<>(this.configManager.reload());
		SparBotConfig updated = this.configManager.get();
		ServerPolicy.PolicyDecision decision = checkPolicy(server);
		if (!decision.allowed()) {
			int removed = despawnAll(server, "config reload revoked policy");
			if (removed > 0) {
				notices.add("Despawned " + removed + " bot(s) because policy is now denied: " + decision.reason());
			}
			return notices;
		}
		for (SparringBotEntity bot : listActive(server)) {
			bot.applyConfig(updated);
		}
		return notices;
	}

	private static List<SparringBotEntity> listActiveInLevel(ServerLevel level) {
		List<SparringBotEntity> bots = new ArrayList<>();
		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof SparringBotEntity bot && !bot.isRemoved()) {
				bots.add(bot);
			}
		}
		return bots;
	}
}
