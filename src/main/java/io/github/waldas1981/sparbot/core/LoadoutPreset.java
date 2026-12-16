package io.github.waldas1981.sparbot.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Built-in sparring gear kits. Dropped loot and item pickup are always disabled.
 */
public enum LoadoutPreset {
	TRAINING("training", false, false, false),
	SWORD("sword", false, false, false),
	AXE_SHIELD("axe_shield", true, true, false),
	DIAMOND_FULL("diamond_full", true, true, true);

	private final String id;
	private final boolean hasAxe;
	private final boolean hasShield;
	private final boolean hasTemporaryObstacles;

	LoadoutPreset(String id, boolean hasAxe, boolean hasShield, boolean hasTemporaryObstacles) {
		this.id = id;
		this.hasAxe = hasAxe;
		this.hasShield = hasShield;
		this.hasTemporaryObstacles = hasTemporaryObstacles;
	}

	public String id() {
		return this.id;
	}

	public boolean hasAxe() {
		return this.hasAxe;
	}

	public boolean hasShield() {
		return this.hasShield;
	}

	public boolean hasTemporaryObstacles() {
		return this.hasTemporaryObstacles;
	}

	public static Optional<LoadoutPreset> parse(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (LoadoutPreset preset : values()) {
			if (preset.id.equals(normalized)) {
				return Optional.of(preset);
			}
		}
		return Optional.empty();
	}

	public static List<String> ids() {
		return Arrays.stream(values()).map(LoadoutPreset::id).toList();
	}
}
