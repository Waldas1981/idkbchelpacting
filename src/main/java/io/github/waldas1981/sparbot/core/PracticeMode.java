package io.github.waldas1981.sparbot.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Practice presets controlling how much of the combat state machine is active.
 */
public enum PracticeMode {
	IDLE("idle"),
	STRAFE_ONLY("strafe_only"),
	DEFENSIVE("defensive"),
	DUEL("duel");

	private final String id;

	PracticeMode(String id) {
		this.id = id;
	}

	public String id() {
		return this.id;
	}

	public static Optional<PracticeMode> parse(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (PracticeMode mode : values()) {
			if (mode.id.equals(normalized)) {
				return Optional.of(mode);
			}
		}
		return Optional.empty();
	}

	public static List<String> ids() {
		return Arrays.stream(values()).map(PracticeMode::id).toList();
	}
}
