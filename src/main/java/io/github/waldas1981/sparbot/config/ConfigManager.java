package io.github.waldas1981.sparbot.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.slf4j.Logger;

import net.fabricmc.loader.api.FabricLoader;

import io.github.waldas1981.sparbot.core.SparBotConfig;

/**
 * Loads, validates, clamps, and persists {@code config/sparbot.json}.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "sparbot.json";

	private final Path configPath;
	private final Logger logger;
	private SparBotConfig current = new SparBotConfig();

	public ConfigManager(Logger logger) {
		this(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME), logger);
	}

	public ConfigManager(Path configPath, Logger logger) {
		this.configPath = configPath;
		this.logger = logger;
	}

	public SparBotConfig get() {
		return this.current;
	}

	public Path path() {
		return this.configPath;
	}

	/**
	 * Reads and validates the configuration file, writing defaults on first run.
	 * On corrupt JSON, keeps safe defaults and reports the error without crashing.
	 */
	public List<String> reload() {
		List<String> notices = new ArrayList<>();
		SparBotConfig raw = new SparBotConfig();
		boolean shouldWrite = false;

		if (Files.notExists(this.configPath)) {
			shouldWrite = true;
			notices.add("Created default configuration at " + this.configPath.toAbsolutePath());
		} else {
			try (Reader reader = Files.newBufferedReader(this.configPath, StandardCharsets.UTF_8)) {
				SparBotConfig parsed = GSON.fromJson(reader, SparBotConfig.class);
				if (parsed == null) {
					notices.add("Config file was empty; loaded safe defaults.");
					shouldWrite = true;
				} else {
					raw = parsed;
				}
			} catch (IOException | JsonParseException ex) {
				this.logger.error("[SparBot] Failed to read {}: {}. Falling back to safe defaults.", this.configPath, ex.getMessage());
				notices.add("Invalid or unreadable config (" + ex.getMessage() + "); using safe fail-closed defaults.");
			}
		}

		SparBotConfig.ValidationResult result = raw.validateAndClamp();
		this.current = result.config();
		notices.addAll(result.warnings());
		for (String warning : result.warnings()) {
			this.logger.warn("[SparBot] Config warning: {}", warning);
		}

		if (shouldWrite) {
			saveQuietly(this.current);
		}
		return notices;
	}

	private void saveQuietly(SparBotConfig config) {
		try {
			Path parent = this.configPath.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			try (Writer writer = Files.newBufferedWriter(this.configPath, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException ex) {
			this.logger.warn("[SparBot] Could not write {}: {}", this.configPath, ex.getMessage());
		}
	}
}
