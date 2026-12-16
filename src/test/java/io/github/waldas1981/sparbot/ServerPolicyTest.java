package io.github.waldas1981.sparbot;

import org.junit.jupiter.api.Test;

import io.github.waldas1981.sparbot.core.ServerPolicy;
import io.github.waldas1981.sparbot.core.SparBotConfig;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerPolicyTest {
	@Test
	void allowsOfflineSingleplayerByDefault() {
		SparBotConfig cfg = new SparBotConfig();
		ServerPolicy.EnvironmentSnapshot env = new ServerPolicy.EnvironmentSnapshot(
				false, true, false, false, "", 8);
		assertTrue(ServerPolicy.evaluate(env, cfg).allowed());
	}

	@Test
	void blocksPublishedLanUnlessExplicitlyEnabled() {
		SparBotConfig cfg = new SparBotConfig();
		ServerPolicy.EnvironmentSnapshot lan = new ServerPolicy.EnvironmentSnapshot(
				false, true, true, false, "", 8);
		assertFalse(ServerPolicy.evaluate(lan, cfg).allowed());

		cfg.allowLanIntegratedServer = true;
		assertTrue(ServerPolicy.evaluate(lan, cfg).allowed());
	}

	@Test
	void blocksDedicatedServerUnlessAllSafeguardsPass() {
		SparBotConfig cfg = new SparBotConfig();
		ServerPolicy.EnvironmentSnapshot dedicatedWhitelisted = new ServerPolicy.EnvironmentSnapshot(
				true, false, true, true, "", 8);

		assertFalse(ServerPolicy.evaluate(dedicatedWhitelisted, cfg).allowed());

		cfg.allowDedicatedServer = true;
		assertFalse(ServerPolicy.evaluate(dedicatedWhitelisted, cfg).allowed());

		cfg.acknowledgePrivateAuthorizedOnly = true;
		assertTrue(ServerPolicy.evaluate(dedicatedWhitelisted, cfg).allowed());

		ServerPolicy.EnvironmentSnapshot unwhitelisted = new ServerPolicy.EnvironmentSnapshot(
				true, false, true, false, "", 8);
		assertFalse(ServerPolicy.evaluate(unwhitelisted, cfg).allowed());

		ServerPolicy.EnvironmentSnapshot loopback = new ServerPolicy.EnvironmentSnapshot(
				true, false, true, false, "127.0.0.1", 4);
		assertTrue(ServerPolicy.evaluate(loopback, cfg).allowed());

		ServerPolicy.EnvironmentSnapshot ipv6Loopback = new ServerPolicy.EnvironmentSnapshot(
				true, false, true, false, "[::1]", 4);
		assertTrue(ServerPolicy.evaluate(ipv6Loopback, cfg).allowed());

		ServerPolicy.EnvironmentSnapshot spoofedLoopback = new ServerPolicy.EnvironmentSnapshot(
				true, false, true, false, "127.evil.example", 4);
		assertFalse(ServerPolicy.evaluate(spoofedLoopback, cfg).allowed());

		ServerPolicy.EnvironmentSnapshot tooManySlots = new ServerPolicy.EnvironmentSnapshot(
				true, false, true, true, "", 50);
		assertFalse(ServerPolicy.evaluate(tooManySlots, cfg).allowed());
	}
}
