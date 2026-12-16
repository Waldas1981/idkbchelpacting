package io.github.waldas1981.sparbot;

import org.junit.jupiter.api.Test;

import io.github.waldas1981.sparbot.core.CombatBrain;
import io.github.waldas1981.sparbot.core.CombatMath;
import io.github.waldas1981.sparbot.core.DifficultyProfile;
import io.github.waldas1981.sparbot.core.PracticeMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatBrainTest {
	private static CombatBrain.Observation baseObs() {
		return new CombatBrain.Observation(
				true, true, false, false, true, false,
				2.5, 0.0, 0.0, 2.5,
				2.0, 24.0,
				0.0f, 0.0f,
				true, 0.0, 0.0, false, false, false, false,
				false, false, false, false,
				1.0f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, false
		);
	}

	@Test
	void everyDifficultyStaysWithinVanillaPlayerReachAndSpeed() {
		for (DifficultyProfile profile : DifficultyProfile.values()) {
			assertTrue(profile.params().maxAttackReach() <= CombatMath.VANILLA_PLAYER_REACH);
			assertTrue(profile.params().moveSpeedScale() <= 1.0f);
			assertTrue(profile.params().minAttackCharge() >= CombatMath.SPECIAL_ATTACK_THRESHOLD);
		}
	}

	@Test
	void returnsToAnchorWhenOutsideArenaRadius() {
		CombatBrain brain = new CombatBrain();
		CombatBrain.Observation far = new CombatBrain.Observation(
				true, true, false, false, true, false,
				2.5, 0.0, 0.0, 2.5,
				30.0, 24.0,
				0.0f, 0.0f,
				true, 0.0, 0.0, false, false, false, false,
				false, false, false, false,
				1.0f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, false
		);
		CombatBrain.Intent intent = brain.tick(far, DifficultyProfile.ADVANCED.params(), PracticeMode.DUEL, 0.5, 0.5, 0.5);
		assertEquals(CombatBrain.State.RETURN_TO_ANCHOR, intent.state());
		assertEquals(CombatBrain.AttackStyle.NONE, intent.attackStyle());
	}

	@Test
	void respectsReactionDelayBeforeAttackingAndSwitchingToAxe() {
		CombatBrain brain = new CombatBrain();
		DifficultyProfile.Params beginner = DifficultyProfile.BEGINNER.params();
		CombatBrain.Observation obs = baseObs();

		// First tick is below beginner's 8-tick reaction delay -> no swing.
		CombatBrain.Intent early = brain.tick(obs, beginner, PracticeMode.DUEL, 0.5, 0.5, 0.5);
		assertEquals(CombatBrain.AttackStyle.NONE, early.attackStyle());

		// After reaction delay expires (8th visible tick), beginner swings at full charge.
		CombatBrain.Intent later = early;
		for (int i = 1; i < beginner.reactionDelayTicks(); i++) {
			later = brain.tick(obs, beginner, PracticeMode.DUEL, 0.5, 0.5, 0.5);
		}
		assertNotEquals(CombatBrain.AttackStyle.NONE, later.attackStyle());
	}

	@Test
	void neverAttacksBeyondVanillaReachOrInNonDuelModes() {
		CombatBrain brain = new CombatBrain();
		DifficultyProfile.Params adv = DifficultyProfile.ADVANCED.params();
		CombatBrain.Observation outOfReach = new CombatBrain.Observation(
				true, true, false, false, true, false,
				3.2, 0.0, 0.0, 3.2,
				2.0, 24.0,
				0.0f, 0.0f,
				true, 0.0, 0.0, true, false, false, false,
				false, false, false, false,
				1.0f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, false
		);
		for (int i = 0; i < 5; i++) {
			assertEquals(CombatBrain.AttackStyle.NONE,
					brain.tick(outOfReach, adv, PracticeMode.DUEL, 0.5, 0.5, 0.5).attackStyle());
		}

		for (PracticeMode mode : new PracticeMode[]{PracticeMode.IDLE, PracticeMode.STRAFE_ONLY, PracticeMode.DEFENSIVE}) {
			CombatBrain modeBrain = new CombatBrain();
			for (int i = 0; i < 5; i++) {
				assertEquals(CombatBrain.AttackStyle.NONE,
						modeBrain.tick(baseObs(), adv, mode, 0.1, 0.1, 0.1).attackStyle());
			}
		}
	}

	@Test
	void advancedSwitchesToAxeWhenTargetBlocksAndTriggersSprintReset() {
		CombatBrain brain = new CombatBrain();
		DifficultyProfile.Params adv = DifficultyProfile.ADVANCED.params();
		CombatBrain.Observation blocking = new CombatBrain.Observation(
				true, true, true, false, true, false,
				2.5, 0.0, 0.0, 2.5,
				2.0, 24.0,
				0.0f, 0.0f,
				true, 0.0, 0.0, true, false, false, false,
				false, false, false, false,
				1.0f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, false
		);
		CombatBrain.Intent switchIntent = brain.tick(blocking, adv, PracticeMode.DUEL, 0.5, 0.5, 0.5);
		assertEquals(CombatBrain.WeaponChoice.AXE, switchIntent.weapon());
		// Should not attack on the same tick before weapon is swapped (prevents attribute-swap exploit).
		assertEquals(CombatBrain.AttackStyle.NONE, switchIntent.attackStyle());

		CombatBrain.Observation openSprint = new CombatBrain.Observation(
				true, true, false, false, true, false,
				2.6, 0.0, 0.0, 2.6,
				2.0, 24.0,
				0.0f, 0.0f,
				true, 0.0, 0.0, true, false, false, false,
				false, false, false, false,
				1.0f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, false
		);
		CombatBrain.Intent hit = brain.tick(openSprint, adv, PracticeMode.DUEL, 0.5, 0.1, 0.9);
		assertEquals(CombatBrain.AttackStyle.SPRINT_KB, hit.attackStyle());
		CombatBrain.Intent reset = brain.tick(openSprint, adv, PracticeMode.DUEL, 0.5, 0.9, 0.9);
		assertEquals(CombatBrain.State.SPRINT_RESET, reset.state());
		assertFalse(reset.sprint());
	}

	@Test
	void selectsCriticalHitWhileFallingAndNotSprinting() {
		CombatBrain brain = new CombatBrain();
		DifficultyProfile.Params adv = DifficultyProfile.ADVANCED.params();
		CombatBrain.Observation falling = new CombatBrain.Observation(
				true, true, false, false, true, false,
				2.5, 0.0, 0.0, 2.5,
				2.0, 24.0,
				0.0f, 0.0f,
				false, -0.25, 0.4, false, false, false, false,
				false, false, false, false,
				0.95f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, false
		);
		CombatBrain.Intent intent = brain.tick(falling, adv, PracticeMode.DUEL, 0.5, 0.5, 0.5);
		assertEquals(CombatBrain.AttackStyle.CRIT, intent.attackStyle());
		assertFalse(intent.sprint());
	}

	@Test
	void obstaclePlacementNeverTriggersWhenDisallowed() {
		CombatBrain brain = new CombatBrain();
		DifficultyProfile.Params adv = DifficultyProfile.ADVANCED.params();
		CombatBrain.Observation disallowed = new CombatBrain.Observation(
				true, true, false, false, true, false,
				3.0, 0.0, 0.0, 3.0,
				2.0, 24.0,
				0.0f, 0.0f,
				true, 0.0, 0.0, false, false, false, false,
				false, false, false, false,
				0.5f, CombatBrain.WeaponChoice.SWORD,
				false, true, true, true
		);
		assertEquals(CombatBrain.ObstacleChoice.NONE,
				brain.tick(disallowed, adv, PracticeMode.DUEL, 0.0, 0.0, 0.0).obstacle());
	}
}
