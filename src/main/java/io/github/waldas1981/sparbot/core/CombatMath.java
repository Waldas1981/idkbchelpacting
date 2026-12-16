package io.github.waldas1981.sparbot.core;

/**
 * Pure-Java combat math matching verified Minecraft: Java Edition 26.3 rules.
 */
public final class CombatMath {
	/** Default player entity_interaction_range in Survival/Adventure mode (blocks). */
	public static final double VANILLA_PLAYER_REACH = 3.0;

	/** Minimum attack cooldown ratio required for crits, sprint-knockback, and sweep attacks. */
	public static final float SPECIAL_ATTACK_THRESHOLD = 0.848f;

	/** Startup ticks (0.25 s) before a raised shield begins blocking or can be disabled. */
	public static final int SHIELD_RAISE_DELAY_TICKS = 5;

	/** Critical hit base damage multiplier (applied before enchantments). */
	public static final float CRITICAL_MULTIPLIER = 1.5f;

	/** Base player movement speed attribute in Java Edition (walk ~4.317 b/s). */
	public static final double VANILLA_PLAYER_BASE_SPEED = 0.10;

	/** Vanilla Java Edition melee attack speeds (attacks per second). */
	public static final float SWORD_ATTACK_SPEED = 1.6f;
	public static final float DIAMOND_AXE_ATTACK_SPEED = 1.0f;

	private CombatMath() {
	}

	/**
	 * Returns attack cooldown length in game ticks for a given attack speed (20 / speed).
	 */
	public static float cooldownTicks(float attackSpeed) {
		return 20.0f / Math.max(0.1f, attackSpeed);
	}

	/**
	 * Computes Java Edition attack strength scale: clamp((ticks + 0.5) / cooldownTicks, 0, 1).
	 */
	public static float attackCharge(int ticksSinceReset, float attackSpeed) {
		float t = Math.max(0, ticksSinceReset);
		return Math.clamp((t + 0.5f) / cooldownTicks(attackSpeed), 0.0f, 1.0f);
	}

	/**
	 * Computes base melee damage multiplier for an attack charge ratio: 0.2 + 0.8 * p^2.
	 */
	public static float cooldownDamageMultiplier(float charge) {
		float c = Math.clamp(charge, 0.0f, 1.0f);
		return 0.2f + 0.8f * c * c;
	}

	/**
	 * Checks vanilla Java Edition critical hit preconditions.
	 * Note: sprint-knockback takes priority over critical hits, so sprinting must be false.
	 */
	public static boolean canCriticalHit(
			boolean onGround,
			double velocityY,
			double fallDistance,
			boolean sprinting,
			boolean inWater,
			boolean onClimbable,
			boolean riding,
			float attackCharge
	) {
		return !onGround
				&& velocityY < 0.0
				&& fallDistance > 0.0
				&& !sprinting
				&& !inWater
				&& !onClimbable
				&& !riding
				&& attackCharge >= SPECIAL_ATTACK_THRESHOLD;
	}

	/**
	 * Returns true if the attack meets the vanilla threshold for sprint-knockback.
	 */
	public static boolean canSprintKnockback(boolean sprinting, float attackCharge) {
		return sprinting && attackCharge >= SPECIAL_ATTACK_THRESHOLD;
	}

	/**
	 * Shortest 3D Euclidean distance from an eye point to an axis-aligned bounding box.
	 */
	public static double distanceToBox(
			double eyeX, double eyeY, double eyeZ,
			double minX, double minY, double minZ,
			double maxX, double maxY, double maxZ
	) {
		double cx = Math.clamp(eyeX, minX, maxX);
		double cy = Math.clamp(eyeY, minY, maxY);
		double cz = Math.clamp(eyeZ, minZ, maxZ);
		double dx = eyeX - cx;
		double dy = eyeY - cy;
		double dz = eyeZ - cz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Minecraft yaw in degrees from attacker to target delta (+Z = 0, -X = 90). */
	public static float yawTo(double dx, double dz) {
		return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
	}

	/** Minecraft pitch in degrees from attacker eye to target point (down is positive). */
	public static float pitchTo(double dx, double dy, double dz) {
		double horiz = Math.hypot(dx, dz);
		return (float) -Math.toDegrees(Math.atan2(dy, horiz));
	}

	/** Wraps an angle in degrees into [-180, 180). */
	public static float wrapDegrees(float degrees) {
		float wrapped = degrees % 360.0f;
		if (wrapped >= 180.0f) {
			wrapped -= 360.0f;
		}
		if (wrapped < -180.0f) {
			wrapped += 360.0f;
		}
		return wrapped;
	}

	/** Moves {@code current} toward {@code target} by at most {@code maxStepDeg} degrees. */
	public static float stepAngle(float current, float target, float maxStepDeg) {
		float delta = wrapDegrees(target - current);
		float step = Math.clamp(delta, -Math.abs(maxStepDeg), Math.abs(maxStepDeg));
		return wrapDegrees(current + step);
	}

	/**
	 * Returns true if an attacker lies inside the defender's horizontal frontal 180-degree
	 * shield blocking semicylinder (pitch is not considered by vanilla Java shields).
	 */
	public static boolean isInFrontalShieldArc(
			float defenderYawDeg,
			double defenderX, double defenderZ,
			double attackerX, double attackerZ
	) {
		double rad = Math.toRadians(defenderYawDeg);
		double forwardX = -Math.sin(rad);
		double forwardZ = Math.cos(rad);
		double toAttackerX = attackerX - defenderX;
		double toAttackerZ = attackerZ - defenderZ;
		return forwardX * toAttackerX + forwardZ * toAttackerZ > 0.0;
	}
}
