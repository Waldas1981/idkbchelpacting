package io.github.waldas1981.sparbot;

import org.junit.jupiter.api.Test;

import io.github.waldas1981.sparbot.core.CombatMath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatMathTest {
	@Test
	void swordAndAxeCooldownsMatchJavaEdition() {
		assertEquals(12.5f, CombatMath.cooldownTicks(CombatMath.SWORD_ATTACK_SPEED), 0.001f);
		assertEquals(20.0f, CombatMath.cooldownTicks(CombatMath.DIAMOND_AXE_ATTACK_SPEED), 0.001f);
		assertEquals(0.04f, CombatMath.attackCharge(0, CombatMath.SWORD_ATTACK_SPEED), 0.001f);
		assertEquals(1.0f, CombatMath.attackCharge(12, CombatMath.SWORD_ATTACK_SPEED), 0.001f);
		assertEquals(0.84f, CombatMath.attackCharge(10, CombatMath.SWORD_ATTACK_SPEED), 0.001f);
		assertEquals(0.92f, CombatMath.attackCharge(11, CombatMath.SWORD_ATTACK_SPEED), 0.001f);
	}

	@Test
	void damageMultiplierFollowsQuadraticCurve() {
		assertEquals(0.2f, CombatMath.cooldownDamageMultiplier(0.0f), 0.0001f);
		assertEquals(0.4f, CombatMath.cooldownDamageMultiplier(0.5f), 0.0001f);
		assertEquals(1.0f, CombatMath.cooldownDamageMultiplier(1.0f), 0.0001f);
		assertEquals(1.0f, CombatMath.cooldownDamageMultiplier(1.5f), 0.0001f);
	}

	@Test
	void criticalHitRequiresFallingNotSprintingAndThreshold() {
		assertTrue(CombatMath.canCriticalHit(false, -0.2, 0.3, false, false, false, false, 0.85f));
		assertFalse(CombatMath.canCriticalHit(true, -0.2, 0.3, false, false, false, false, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, 0.1, 0.3, false, false, false, false, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, -0.2, 0.0, false, false, false, false, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, -0.2, 0.3, true, false, false, false, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, -0.2, 0.3, false, true, false, false, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, -0.2, 0.3, false, false, true, false, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, -0.2, 0.3, false, false, false, true, 1.0f));
		assertFalse(CombatMath.canCriticalHit(false, -0.2, 0.3, false, false, false, false, 0.84f));
	}

	@Test
	void distanceToBoxMeasuresNearestPoint() {
		assertEquals(0.0, CombatMath.distanceToBox(0.5, 1.0, 0.5, 0.0, 0.0, 0.0, 1.0, 2.0, 1.0), 1e-6);
		assertEquals(3.0, CombatMath.distanceToBox(4.0, 1.0, 0.5, 0.0, 0.0, 0.0, 1.0, 2.0, 1.0), 1e-6);
		assertEquals(5.0, CombatMath.distanceToBox(4.0, 1.0, 5.0, 0.0, 0.0, 0.0, 1.0, 2.0, 1.0), 1e-6);
	}

	@Test
	void angleWrappingAndShieldArcAreConsistent() {
		assertEquals(-170.0f, CombatMath.wrapDegrees(190.0f), 0.001f);
		assertEquals(170.0f, CombatMath.wrapDegrees(-190.0f), 0.001f);
		assertEquals(-175.0f, CombatMath.stepAngle(175.0f, -170.0f, 10.0f), 0.001f);

		// Facing south (+Z, yaw 0): attacker at +Z is inside frontal arc; -Z is behind.
		assertTrue(CombatMath.isInFrontalShieldArc(0.0f, 0.0, 0.0, 0.0, 2.0));
		assertFalse(CombatMath.isInFrontalShieldArc(0.0f, 0.0, 0.0, 0.0, -2.0));
	}
}
