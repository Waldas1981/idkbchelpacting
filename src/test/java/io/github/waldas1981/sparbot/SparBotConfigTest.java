package io.github.waldas1981.sparbot;

import org.junit.jupiter.api.Test;

import io.github.waldas1981.sparbot.core.SparBotConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SparBotConfigTest {
	@Test
	void defaultsAreFailClosedAndValid() {
		SparBotConfig.ValidationResult result = new SparBotConfig().validateAndClamp();
		assertTrue(result.warnings().isEmpty());
		assertFalse(result.config().allowLanIntegratedServer);
		assertFalse(result.config().allowDedicatedServer);
		assertFalse(result.config().acknowledgePrivateAuthorizedOnly);
		assertFalse(result.config().allowBlockPlacement);
		assertEquals(2, result.config().maxActiveBots);
	}

	@Test
	void clampsOutOfRangeAndInvalidEnumValuesWithWarnings() {
		SparBotConfig raw = new SparBotConfig();
		raw.maxActiveBots = 999;
		raw.maxAllowedDedicatedSlots = 100;
		raw.arenaRadius = Double.NaN;
		raw.defaultDifficulty = "godmode";
		raw.defaultMode = "invalid";
		raw.defaultLoadout = "nuke";
		raw.allowDedicatedServer = true;
		raw.acknowledgePrivateAuthorizedOnly = false;

		SparBotConfig.ValidationResult result = raw.validateAndClamp();
		assertEquals(SparBotConfig.HARD_MAX_ACTIVE_BOTS, result.config().maxActiveBots);
		assertEquals(SparBotConfig.HARD_MAX_SERVER_SLOTS, result.config().maxAllowedDedicatedSlots);
		assertEquals(24.0, result.config().arenaRadius);
		assertEquals("intermediate", result.config().defaultDifficulty);
		assertEquals("duel", result.config().defaultMode);
		assertEquals("axe_shield", result.config().defaultLoadout);
		assertFalse(result.warnings().isEmpty());
	}
}
