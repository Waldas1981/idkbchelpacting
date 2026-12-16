package io.github.waldas1981.sparbot.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Serializable mod configuration with fail-closed safety defaults and strict clamping.
 * Pure Java (no Minecraft imports) so it can be unit tested without bootstrapping the game.
 */
public final class SparBotConfig {
	public static final int HARD_MAX_ACTIVE_BOTS = 8;
	public static final int HARD_MAX_SERVER_SLOTS = 20;
	public static final double MIN_ARENA_RADIUS = 6.0;
	public static final double MAX_ARENA_RADIUS = 64.0;

	/** Allows spawning on an integrated server that has been published to LAN/multiplayer. */
	public boolean allowLanIntegratedServer = false;

	/** Allows spawning on a dedicated server (also requires acknowledgePrivateAuthorizedOnly). */
	public boolean allowDedicatedServer = false;

	/** Explicit operator attestation that the dedicated server is private and authorized. */
	public boolean acknowledgePrivateAuthorizedOnly = false;

	/** Maximum configured server max-players allowed when running on a dedicated server. */
	public int maxAllowedDedicatedSlots = 10;

	/** Maximum simultaneous active sparring bots across all dimensions. */
	public int maxActiveBots = 2;

	/** Maximum distance a bot may stray from its spawn anchor before returning. */
	public double arenaRadius = 24.0;

	/** Ticks before an active bot automatically despawns (0 disables auto-despawn). */
	public int maxSessionTicks = 12000;

	/** Ticks between full pathfinding recomputations while chasing. */
	public int repathIntervalTicks = 5;

	/** Enables the glowing outline on bots for visibility (does not disable [BOT] label). */
	public boolean botGlowingOutline = true;

	/**
	 * Enables temporary cobweb/plank obstacle placement during advanced sparring.
	 * Also gated by the vanilla mob_griefing game rule.
	 */
	public boolean allowBlockPlacement = false;

	/** Lifetime in ticks before a bot-placed temporary block is automatically removed. */
	public int temporaryBlockLifetimeTicks = 160;

	/** Maximum concurrent temporary blocks tracked per bot. */
	public int maxTemporaryBlocksPerBot = 8;

	/**
	 * Server-specific combat assumption overrides (defaults match vanilla Java Edition 26.3).
	 */
	public boolean scaleMobAttackByDifficultyNote = true;
	public int shieldDisableTicks = 100;

	public String defaultDifficulty = DifficultyProfile.INTERMEDIATE.id();
	public String defaultMode = PracticeMode.DUEL.id();
	public String defaultLoadout = LoadoutPreset.AXE_SHIELD.id();

	public record ValidationResult(SparBotConfig config, List<String> warnings) {
	}

	public SparBotConfig copy() {
		SparBotConfig c = new SparBotConfig();
		c.allowLanIntegratedServer = this.allowLanIntegratedServer;
		c.allowDedicatedServer = this.allowDedicatedServer;
		c.acknowledgePrivateAuthorizedOnly = this.acknowledgePrivateAuthorizedOnly;
		c.maxAllowedDedicatedSlots = this.maxAllowedDedicatedSlots;
		c.maxActiveBots = this.maxActiveBots;
		c.arenaRadius = this.arenaRadius;
		c.maxSessionTicks = this.maxSessionTicks;
		c.repathIntervalTicks = this.repathIntervalTicks;
		c.botGlowingOutline = this.botGlowingOutline;
		c.allowBlockPlacement = this.allowBlockPlacement;
		c.temporaryBlockLifetimeTicks = this.temporaryBlockLifetimeTicks;
		c.maxTemporaryBlocksPerBot = this.maxTemporaryBlocksPerBot;
		c.scaleMobAttackByDifficultyNote = this.scaleMobAttackByDifficultyNote;
		c.shieldDisableTicks = this.shieldDisableTicks;
		c.defaultDifficulty = this.defaultDifficulty;
		c.defaultMode = this.defaultMode;
		c.defaultLoadout = this.defaultLoadout;
		return c;
	}

	/**
	 * Returns a clamped, sanitized copy plus human-readable warnings for any corrected field.
	 */
	public ValidationResult validateAndClamp() {
		SparBotConfig c = copy();
		List<String> warnings = new ArrayList<>();

		c.maxAllowedDedicatedSlots = clampInt("maxAllowedDedicatedSlots", c.maxAllowedDedicatedSlots, 1, HARD_MAX_SERVER_SLOTS, warnings);
		c.maxActiveBots = clampInt("maxActiveBots", c.maxActiveBots, 1, HARD_MAX_ACTIVE_BOTS, warnings);
		c.arenaRadius = clampDouble("arenaRadius", c.arenaRadius, MIN_ARENA_RADIUS, MAX_ARENA_RADIUS, 24.0, warnings);
		c.maxSessionTicks = clampInt("maxSessionTicks", c.maxSessionTicks, 0, 72000, warnings);
		c.repathIntervalTicks = clampInt("repathIntervalTicks", c.repathIntervalTicks, 2, 40, warnings);
		c.temporaryBlockLifetimeTicks = clampInt("temporaryBlockLifetimeTicks", c.temporaryBlockLifetimeTicks, 20, 1200, warnings);
		c.maxTemporaryBlocksPerBot = clampInt("maxTemporaryBlocksPerBot", c.maxTemporaryBlocksPerBot, 1, 16, warnings);
		c.shieldDisableTicks = clampInt("shieldDisableTicks", c.shieldDisableTicks, 20, 400, warnings);

		if (DifficultyProfile.parse(c.defaultDifficulty).isEmpty()) {
			warnings.add("defaultDifficulty '" + c.defaultDifficulty + "' is invalid; reset to 'intermediate'.");
			c.defaultDifficulty = DifficultyProfile.INTERMEDIATE.id();
		} else {
			c.defaultDifficulty = DifficultyProfile.parse(c.defaultDifficulty).get().id();
		}

		if (PracticeMode.parse(c.defaultMode).isEmpty()) {
			warnings.add("defaultMode '" + c.defaultMode + "' is invalid; reset to 'duel'.");
			c.defaultMode = PracticeMode.DUEL.id();
		} else {
			c.defaultMode = PracticeMode.parse(c.defaultMode).get().id();
		}

		if (LoadoutPreset.parse(c.defaultLoadout).isEmpty()) {
			warnings.add("defaultLoadout '" + c.defaultLoadout + "' is invalid; reset to 'axe_shield'.");
			c.defaultLoadout = LoadoutPreset.AXE_SHIELD.id();
		} else {
			c.defaultLoadout = LoadoutPreset.parse(c.defaultLoadout).get().id();
		}

		if (c.allowDedicatedServer && !c.acknowledgePrivateAuthorizedOnly) {
			warnings.add("allowDedicatedServer is true without acknowledgePrivateAuthorizedOnly; dedicated server spawning stays blocked.");
		}

		return new ValidationResult(c, List.copyOf(warnings));
	}

	private static int clampInt(String name, int value, int min, int max, List<String> warnings) {
		if (value < min || value > max) {
			int clamped = Math.clamp(value, min, max);
			warnings.add(name + " (" + value + ") clamped to " + clamped + " (allowed " + min + ".." + max + ").");
			return clamped;
		}
		return value;
	}

	private static double clampDouble(String name, double value, double min, double max, double fallback, List<String> warnings) {
		if (!Double.isFinite(value)) {
			warnings.add(name + " was non-finite; reset to " + fallback + ".");
			return fallback;
		}
		if (value < min || value > max) {
			double clamped = Math.clamp(value, min, max);
			warnings.add(name + " (" + value + ") clamped to " + clamped + " (allowed " + min + ".." + max + ").");
			return clamped;
		}
		return value;
	}
}
