package io.github.waldas1981.sparbot.core;

/**
 * Deterministic per-tick finite state machine driving a sparring bot's movement, aiming,
 * weapon switching, shield defense, and melee timing.
 *
 * <p>Intentionally excluded:
 * <ul>
 *   <li>"dtapping" — ambiguous across PvP sub-communities; left unimplemented pending user choice.</li>
 *   <li>1-tick attribute swapping — known Java Edition bug/exploit temporarily reverted in 26.2-pre3.</li>
 *   <li>Any reach, speed, or packet behavior exceeding vanilla Survival player rules.</li>
 * </ul>
 */
public final class CombatBrain {
	public enum State {
		IDLE,
		RETURN_TO_ANCHOR,
		APPROACH,
		ENGAGE,
		SPRINT_RESET,
		BLOCK
	}

	public enum WeaponChoice {
		SWORD,
		AXE
	}

	public enum AttackStyle {
		NONE,
		NORMAL,
		CRIT,
		SPRINT_KB
	}

	public enum ObstacleChoice {
		NONE,
		COBWEB,
		PLANK
	}

	public record Observation(
			boolean targetValid,
			boolean targetInLineOfSight,
			boolean targetBlocking,
			boolean targetHoldingAxe,
			boolean targetLookingAtBot,
			boolean targetInInvulnerability,
			double eyeToTargetBoxDist,
			double dxToTarget,
			double dyToTargetEye,
			double dzToTarget,
			double distanceFromAnchor,
			double arenaRadius,
			float currentYaw,
			float currentPitch,
			boolean onGround,
			double velocityY,
			double fallDistance,
			boolean sprinting,
			boolean inWater,
			boolean onClimbable,
			boolean riding,
			boolean hurtThisTick,
			boolean stuck,
			boolean shieldActive,
			boolean shieldDisabled,
			float attackCharge,
			WeaponChoice equippedWeapon,
			boolean blockPlacementAllowed,
			boolean hasAxe,
			boolean hasShield,
			boolean hasObstacles
	) {
	}

	public record Intent(
			State state,
			float forward,
			float strafe,
			boolean sprint,
			boolean jump,
			WeaponChoice weapon,
			boolean raiseShield,
			AttackStyle attackStyle,
			ObstacleChoice obstacle,
			float aimYaw,
			float aimPitch
	) {
		public static Intent idle(float yaw, float pitch, WeaponChoice weapon) {
			return new Intent(State.IDLE, 0.0f, 0.0f, false, false, weapon, false,
					AttackStyle.NONE, ObstacleChoice.NONE, yaw, pitch);
		}
	}

	private State state = State.IDLE;
	private int strafeDir = 1;
	private int strafeTimer = 0;
	private int sprintResetTicks = 0;
	private int blockTicksRemaining = 0;
	private int blockCooldownTicks = 0;
	private int targetShieldSeenTicks = 0;
	private int targetVisibleTicks = 0;
	private int obstacleCooldownTicks = 0;
	private int critJumpCooldownTicks = 0;

	public State state() {
		return this.state;
	}

	public void reset() {
		this.state = State.IDLE;
		this.strafeDir = 1;
		this.strafeTimer = 0;
		this.sprintResetTicks = 0;
		this.blockTicksRemaining = 0;
		this.blockCooldownTicks = 0;
		this.targetShieldSeenTicks = 0;
		this.targetVisibleTicks = 0;
		this.obstacleCooldownTicks = 0;
		this.critJumpCooldownTicks = 0;
	}

	/**
	 * Advances the FSM by one server tick.
	 *
	 * @param rollA uniform random value in [0, 1)
	 * @param rollB uniform random value in [0, 1)
	 * @param rollC uniform random value in [0, 1)
	 */
	public Intent tick(
			Observation obs,
			DifficultyProfile.Params params,
			PracticeMode mode,
			double rollA,
			double rollB,
			double rollC
	) {
		decrementTimers();

		if (obs.distanceFromAnchor() > obs.arenaRadius()) {
			this.state = State.RETURN_TO_ANCHOR;
			return new Intent(State.RETURN_TO_ANCHOR, 1.0f, 0.0f, true, obs.stuck(),
					WeaponChoice.SWORD, false, AttackStyle.NONE, ObstacleChoice.NONE,
					obs.currentYaw(), 0.0f);
		}

		if (!obs.targetValid()) {
			this.state = State.IDLE;
			this.targetVisibleTicks = 0;
			this.targetShieldSeenTicks = 0;
			return Intent.idle(obs.currentYaw(), 0.0f, WeaponChoice.SWORD);
		}

		this.targetVisibleTicks = obs.targetInLineOfSight() ? this.targetVisibleTicks + 1 : 0;
		this.targetShieldSeenTicks = obs.targetBlocking() ? this.targetShieldSeenTicks + 1 : 0;

		float jitterYaw = (float) ((rollA - 0.5) * 2.0 * params.aimJitterDeg());
		float jitterPitch = (float) ((rollB - 0.5) * params.aimJitterDeg());
		float rawYaw = CombatMath.yawTo(obs.dxToTarget(), obs.dzToTarget());
		float rawPitch = CombatMath.pitchTo(obs.dxToTarget(), obs.dyToTargetEye(), obs.dzToTarget());
		float nextYaw = CombatMath.stepAngle(obs.currentYaw(), rawYaw + jitterYaw, params.maxTurnDegPerTick());
		float nextPitch = Math.clamp(
				CombatMath.stepAngle(obs.currentPitch(), rawPitch + jitterPitch, params.maxTurnDegPerTick()),
				-60.0f, 60.0f);

		if (mode == PracticeMode.IDLE) {
			this.state = State.IDLE;
			return Intent.idle(nextYaw, nextPitch, WeaponChoice.SWORD);
		}

		updateStrafe(params, obs.stuck(), rollC);

		// Vanilla jump-reset timing on taking hurt ticks (does not alter knockback packets).
		boolean jumpReset = params.useJumpResetOnHurt()
				&& obs.hurtThisTick()
				&& obs.onGround()
				&& !obs.shieldActive()
				&& mode != PracticeMode.IDLE;

		double dist = obs.eyeToTargetBoxDist();

		if (mode == PracticeMode.STRAFE_ONLY) {
			this.state = dist > params.preferredSpacing() + 1.0 ? State.APPROACH : State.ENGAGE;
			float fwd = computeSpacingForward(dist, params.preferredSpacing());
			return new Intent(this.state, fwd, this.strafeDir * params.strafeStrength(),
					fwd > 0.6f, jumpReset || obs.stuck(), WeaponChoice.SWORD, false,
					AttackStyle.NONE, ObstacleChoice.NONE, nextYaw, nextPitch);
		}

		boolean canShield = obs.hasShield() && !obs.shieldDisabled();
		boolean avoidAxeStun = params.useAxeShieldBreak() && params.reactionDelayTicks() <= 1 && obs.targetHoldingAxe();

		if (mode == PracticeMode.DEFENSIVE) {
			boolean shouldBlock = canShield && !avoidAxeStun && dist <= 3.8 && obs.targetLookingAtBot()
					&& (this.blockTicksRemaining > 0 || (this.blockCooldownTicks == 0 && rollA < Math.max(0.5, params.shieldBlockChance())));
			if (shouldBlock && this.blockTicksRemaining == 0) {
				this.blockTicksRemaining = params.shieldHoldTicks();
			}
			this.state = shouldBlock ? State.BLOCK : (dist > params.preferredSpacing() + 1.2 ? State.APPROACH : State.ENGAGE);
			float fwd = shouldBlock ? -0.15f : computeSpacingForward(dist, params.preferredSpacing() + 0.35);
			return new Intent(this.state, fwd, this.strafeDir * params.strafeStrength() * (shouldBlock ? 0.5f : 1.0f),
					!shouldBlock && fwd > 0.6f, jumpReset || (!shouldBlock && obs.stuck()),
					WeaponChoice.SWORD, shouldBlock, AttackStyle.NONE, ObstacleChoice.NONE, nextYaw, nextPitch);
		}

		// DUEL mode
		boolean reactedToShield = obs.targetBlocking() && this.targetShieldSeenTicks >= params.reactionDelayTicks();
		WeaponChoice desiredWeapon = (reactedToShield && params.useAxeShieldBreak() && obs.hasAxe() && dist <= 4.0)
				? WeaponChoice.AXE
				: WeaponChoice.SWORD;

		if (this.sprintResetTicks > 0) {
			this.state = State.SPRINT_RESET;
			float resetFwd = (params.useSTapReset() && dist < params.preferredSpacing() - 0.25) ? -0.35f : 0.0f;
			return new Intent(State.SPRINT_RESET, resetFwd, this.strafeDir * params.strafeStrength() * 0.6f,
					false, jumpReset, desiredWeapon, false, AttackStyle.NONE, ObstacleChoice.NONE, nextYaw, nextPitch);
		}

		// Shield defensively between swings when the opponent threatens a hit.
		boolean continueBlock = canShield && !avoidAxeStun && this.blockTicksRemaining > 0 && dist <= 4.0 && !reactedToShield;
		boolean startBlock = canShield && !avoidAxeStun && this.blockCooldownTicks == 0
				&& dist <= 3.6 && obs.targetLookingAtBot() && !reactedToShield
				&& obs.attackCharge() < 0.70f && rollB < params.shieldBlockChance();
		if (startBlock) {
			this.blockTicksRemaining = params.shieldHoldTicks();
			this.blockCooldownTicks = params.shieldHoldTicks() + 12;
			continueBlock = true;
		}
		if (continueBlock) {
			this.state = State.BLOCK;
			return new Intent(State.BLOCK, -0.1f, this.strafeDir * params.strafeStrength() * 0.45f,
					false, false, desiredWeapon, true, AttackStyle.NONE, ObstacleChoice.NONE, nextYaw, nextPitch);
		}

		boolean canCritNow = CombatMath.canCriticalHit(
				obs.onGround(), obs.velocityY(), obs.fallDistance(),
				false, obs.inWater(), obs.onClimbable(), obs.riding(), obs.attackCharge());

		// Consider initiating a timed crit jump slightly before cooldown completes.
		boolean critJump = false;
		if (!jumpReset && obs.onGround() && this.critJumpCooldownTicks == 0
				&& dist <= params.maxAttackReach() + 0.25 && dist >= 1.4
				&& !reactedToShield && obs.attackCharge() >= 0.55f && obs.attackCharge() <= 0.82f
				&& rollC < params.critAttemptChance() * 0.35) {
			critJump = true;
			this.critJumpCooldownTicks = 18;
		}

		// Optional temporary obstacle placement (strictly gated by config + mob_griefing).
		ObstacleChoice obstacle = ObstacleChoice.NONE;
		if (obs.blockPlacementAllowed() && obs.hasObstacles() && this.obstacleCooldownTicks == 0
				&& params.obstaclePlaceChance() > 0.0 && dist >= 2.2 && dist <= 4.0
				&& obs.targetInLineOfSight() && rollA < params.obstaclePlaceChance() * 0.04) {
			obstacle = rollB < 0.65 ? ObstacleChoice.COBWEB : ObstacleChoice.PLANK;
			this.obstacleCooldownTicks = 120;
		}

		float yawErr = Math.abs(CombatMath.wrapDegrees(rawYaw - nextYaw));
		boolean aimAligned = yawErr <= Math.max(18.0f, params.aimJitterDeg() + 12.0f);
		boolean reactedToTarget = this.targetVisibleTicks >= params.reactionDelayTicks();
		boolean weaponMatches = desiredWeapon == obs.equippedWeapon();
		boolean readyToSwing = reactedToTarget
				&& obs.targetInLineOfSight()
				&& aimAligned
				&& weaponMatches
				&& !obs.shieldActive()
				&& !obs.targetInInvulnerability()
				&& dist <= params.maxAttackReach()
				&& obs.attackCharge() >= params.minAttackCharge();

		if (dist > params.maxAttackReach() + 0.6) {
			this.state = State.APPROACH;
			return new Intent(State.APPROACH, 1.0f, this.strafeDir * params.strafeStrength() * 0.35f,
					true, jumpReset || obs.stuck(), desiredWeapon, false,
					AttackStyle.NONE, obstacle, nextYaw, nextPitch);
		}

		this.state = State.ENGAGE;
		float forward = computeSpacingForward(dist, params.preferredSpacing());
		boolean preparingCrit = canCritNow || (!obs.onGround() && obs.velocityY() < 0.0 && obs.fallDistance() > 0.05);
		boolean sprint = forward > 0.5f && !critJump && !preparingCrit;
		AttackStyle style = AttackStyle.NONE;

		if (readyToSwing) {
			if (canCritNow && !reactedToShield) {
				sprint = false;
				style = AttackStyle.CRIT;
			} else if (CombatMath.canSprintKnockback(obs.sprinting() || sprint, obs.attackCharge()) && !reactedToShield) {
				style = AttackStyle.SPRINT_KB;
				if (rollB < params.sprintResetChance()) {
					this.sprintResetTicks = params.useSTapReset() ? 3 : 2;
				}
			} else {
				style = AttackStyle.NORMAL;
			}
		}

		return new Intent(State.ENGAGE, forward, this.strafeDir * params.strafeStrength(),
				sprint, jumpReset || critJump || obs.stuck(), desiredWeapon, false,
				style, obstacle, nextYaw, nextPitch);
	}

	private void decrementTimers() {
		if (this.sprintResetTicks > 0) this.sprintResetTicks--;
		if (this.blockTicksRemaining > 0) this.blockTicksRemaining--;
		if (this.blockCooldownTicks > 0) this.blockCooldownTicks--;
		if (this.obstacleCooldownTicks > 0) this.obstacleCooldownTicks--;
		if (this.critJumpCooldownTicks > 0) this.critJumpCooldownTicks--;
	}

	private void updateStrafe(DifficultyProfile.Params params, boolean stuck, double roll) {
		this.strafeTimer--;
		if (stuck || this.strafeTimer <= 0) {
			this.strafeDir = roll < 0.5 ? -this.strafeDir : (this.strafeDir == 0 ? 1 : -this.strafeDir);
			this.strafeTimer = params.strafeSwitchTicks() + (int) (roll * params.strafeSwitchTicks() * 0.5);
		}
	}

	private static float computeSpacingForward(double dist, double preferred) {
		if (dist > preferred + 0.35) {
			return 0.95f;
		}
		if (dist < preferred - 0.55) {
			return -0.65f;
		}
		if (dist < preferred - 0.15) {
			return -0.2f;
		}
		return 0.25f;
	}
}
