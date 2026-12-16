package io.github.waldas1981.sparbot.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Tiered sparring profiles. Every preset remains strictly within vanilla Java Edition
 * player limits (<= 3.0 block melee reach, <= 1.0 base player movement scale, vanilla cooldowns).
 */
public enum DifficultyProfile {
	BEGINNER("beginner", new Params(
			8, 12.0f, 6.0f, 0.98f, 2.70, 2.40,
			0.35f, 36, 0.0, 0.0, false,
			0.18, 18, false, false, 0.0, 0.85f
	)),
	INTERMEDIATE("intermediate", new Params(
			4, 24.0f, 2.5f, 0.94f, 2.86, 2.55,
			0.65f, 22, 0.55, 0.25, false,
			0.45, 14, true, false, 0.0, 1.00f
	)),
	ADVANCED("advanced", new Params(
			1, 45.0f, 0.6f, 0.89f, 2.98, 2.68,
			0.90f, 12, 0.88, 0.50, true,
			0.72, 10, true, true, 0.20, 1.00f
	));

	/**
	 * Immutable behavioral parameters for a sparring profile.
	 */
	public record Params(
			int reactionDelayTicks,
			float maxTurnDegPerTick,
			float aimJitterDeg,
			float minAttackCharge,
			double maxAttackReach,
			double preferredSpacing,
			float strafeStrength,
			int strafeSwitchTicks,
			double sprintResetChance,
			double critAttemptChance,
			boolean useSTapReset,
			double shieldBlockChance,
			int shieldHoldTicks,
			boolean useAxeShieldBreak,
			boolean useJumpResetOnHurt,
			double obstaclePlaceChance,
			float moveSpeedScale
	) {
		public Params {
			reactionDelayTicks = Math.max(0, reactionDelayTicks);
			maxTurnDegPerTick = Math.clamp(maxTurnDegPerTick, 1.0f, 90.0f);
			aimJitterDeg = Math.clamp(aimJitterDeg, 0.0f, 25.0f);
			minAttackCharge = Math.clamp(minAttackCharge, 0.85f, 1.0f);
			// Hard cap at vanilla player entity_interaction_range (3.0 blocks).
			maxAttackReach = Math.clamp(maxAttackReach, 1.5, CombatMath.VANILLA_PLAYER_REACH);
			preferredSpacing = Math.clamp(preferredSpacing, 1.2, maxAttackReach);
			strafeStrength = Math.clamp(strafeStrength, 0.0f, 1.0f);
			strafeSwitchTicks = Math.max(4, strafeSwitchTicks);
			sprintResetChance = Math.clamp(sprintResetChance, 0.0, 1.0);
			critAttemptChance = Math.clamp(critAttemptChance, 0.0, 1.0);
			shieldBlockChance = Math.clamp(shieldBlockChance, 0.0, 1.0);
			shieldHoldTicks = Math.clamp(shieldHoldTicks, 6, 60);
			obstaclePlaceChance = Math.clamp(obstaclePlaceChance, 0.0, 0.5);
			moveSpeedScale = Math.clamp(moveSpeedScale, 0.4f, 1.0f);
		}
	}

	private final String id;
	private final Params params;

	DifficultyProfile(String id, Params params) {
		this.id = id;
		this.params = params;
	}

	public String id() {
		return this.id;
	}

	public Params params() {
		return this.params;
	}

	public static Optional<DifficultyProfile> parse(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (DifficultyProfile profile : values()) {
			if (profile.id.equals(normalized)) {
				return Optional.of(profile);
			}
		}
		return Optional.empty();
	}

	public static List<String> ids() {
		return Arrays.stream(values()).map(DifficultyProfile::id).toList();
	}
}
