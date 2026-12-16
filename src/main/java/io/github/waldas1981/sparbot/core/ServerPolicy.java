package io.github.waldas1981.sparbot.core;

import java.util.Locale;

/**
 * Fail-closed authorization policy preventing bots from running on public or unapproved servers.
 * Pure Java so every edge case is verified directly in unit tests.
 */
public final class ServerPolicy {
	private ServerPolicy() {
	}

	public record EnvironmentSnapshot(
			boolean dedicatedServer,
			boolean singleplayer,
			boolean published,
			boolean usingWhitelist,
			String localIp,
			int maxPlayers
	) {
	}

	public record PolicyDecision(boolean allowed, String reason) {
		public static PolicyDecision allow(String reason) {
			return new PolicyDecision(true, reason);
		}

		public static PolicyDecision deny(String reason) {
			return new PolicyDecision(false, reason);
		}
	}

	public static PolicyDecision evaluate(EnvironmentSnapshot env, SparBotConfig config) {
		if (env == null || config == null) {
			return PolicyDecision.deny("Missing server environment or configuration.");
		}

		if (!env.dedicatedServer()) {
			if (!env.singleplayer()) {
				return PolicyDecision.deny("Integrated server is not reporting single-player mode.");
			}
			if (env.published() && !config.allowLanIntegratedServer) {
				return PolicyDecision.deny(
						"World is published to LAN/multiplayer. Set allowLanIntegratedServer=true in config/sparbot.json to allow.");
			}
			return PolicyDecision.allow(env.published()
					? "Authorized private LAN integrated server."
					: "Authorized offline single-player world.");
		}

		if (!config.allowDedicatedServer) {
			return PolicyDecision.deny(
					"Dedicated servers are blocked by default. Set allowDedicatedServer=true in config/sparbot.json on a private server you own or are authorized to test.");
		}
		if (!config.acknowledgePrivateAuthorizedOnly) {
			return PolicyDecision.deny(
					"Dedicated server requires acknowledgePrivateAuthorizedOnly=true in config/sparbot.json.");
		}
		int maxSlots = Math.clamp(config.maxAllowedDedicatedSlots, 1, SparBotConfig.HARD_MAX_SERVER_SLOTS);
		if (env.maxPlayers() <= 0 || env.maxPlayers() > maxSlots) {
			return PolicyDecision.deny(
					"Dedicated server max-players (" + env.maxPlayers() + ") exceeds allowed private practice cap (" + maxSlots + ").");
		}
		if (isLoopbackAddress(env.localIp())) {
			return PolicyDecision.allow("Authorized loopback-bound dedicated server (" + env.localIp() + ").");
		}
		if (!env.usingWhitelist()) {
			return PolicyDecision.deny(
					"Non-loopback dedicated servers must enable the whitelist (white-list=true, default in Minecraft 26.3).");
		}
		return PolicyDecision.allow("Authorized whitelisted private dedicated server.");
	}

	public static boolean isLoopbackAddress(String rawIp) {
		if (rawIp == null || rawIp.isBlank()) {
			return false;
		}
		String ip = rawIp.trim().toLowerCase(Locale.ROOT);
		if (ip.startsWith("[") && ip.endsWith("]") && ip.length() > 2) {
			ip = ip.substring(1, ip.length() - 1);
		}
		if (ip.equals("localhost") || ip.equals("::1") || ip.equals("0:0:0:0:0:0:0:1")) {
			return true;
		}
		String[] parts = ip.split("\\.", -1);
		if (parts.length != 4 || !parts[0].equals("127")) {
			return false;
		}
		for (int i = 1; i < 4; i++) {
			try {
				int octet = Integer.parseInt(parts[i]);
				if (octet < 0 || octet > 255) {
					return false;
				}
			} catch (NumberFormatException ignored) {
				return false;
			}
		}
		return true;
	}
}
