package io.github.waldas1981.sparbot.command;

import java.util.List;
import java.util.UUID;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.Difficulty;

import io.github.waldas1981.sparbot.core.DifficultyProfile;
import io.github.waldas1981.sparbot.core.LoadoutPreset;
import io.github.waldas1981.sparbot.core.PracticeMode;
import io.github.waldas1981.sparbot.core.ServerPolicy;
import io.github.waldas1981.sparbot.core.SparBotConfig;
import io.github.waldas1981.sparbot.entity.SparringBotEntity;
import io.github.waldas1981.sparbot.manager.SparBotManager;

/**
 * Operator-only (gamemaster / level 2) {@code /sparbot} command tree for Minecraft 26.3.
 */
public final class SparBotCommands {
	private SparBotCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, SparBotManager manager) {
		dispatcher.register(Commands.literal("sparbot")
				.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
				.then(Commands.literal("spawn")
						.executes(ctx -> spawn(ctx, manager, null, null, null))
						.then(Commands.argument("difficulty", StringArgumentType.word())
								.suggests((ctx, b) -> SharedSuggestionProvider.suggest(DifficultyProfile.ids(), b))
								.executes(ctx -> spawn(ctx, manager,
										StringArgumentType.getString(ctx, "difficulty"), null, null))
								.then(Commands.argument("mode", StringArgumentType.word())
										.suggests((ctx, b) -> SharedSuggestionProvider.suggest(PracticeMode.ids(), b))
										.executes(ctx -> spawn(ctx, manager,
												StringArgumentType.getString(ctx, "difficulty"),
												StringArgumentType.getString(ctx, "mode"), null))
										.then(Commands.argument("loadout", StringArgumentType.word())
												.suggests((ctx, b) -> SharedSuggestionProvider.suggest(LoadoutPreset.ids(), b))
												.executes(ctx -> spawn(ctx, manager,
														StringArgumentType.getString(ctx, "difficulty"),
														StringArgumentType.getString(ctx, "mode"),
														StringArgumentType.getString(ctx, "loadout")))))))
				.then(Commands.literal("despawn")
						.executes(ctx -> despawn(ctx, manager, false))
						.then(Commands.literal("all")
								.executes(ctx -> despawn(ctx, manager, true))))
				.then(Commands.literal("stop")
						.executes(ctx -> despawn(ctx, manager, true)))
				.then(Commands.literal("mode")
						.then(Commands.argument("mode", StringArgumentType.word())
								.suggests((ctx, b) -> SharedSuggestionProvider.suggest(PracticeMode.ids(), b))
								.executes(ctx -> setMode(ctx, manager, StringArgumentType.getString(ctx, "mode")))))
				.then(Commands.literal("difficulty")
						.then(Commands.argument("difficulty", StringArgumentType.word())
								.suggests((ctx, b) -> SharedSuggestionProvider.suggest(DifficultyProfile.ids(), b))
								.executes(ctx -> setDifficulty(ctx, manager, StringArgumentType.getString(ctx, "difficulty")))))
				.then(Commands.literal("loadout")
						.then(Commands.argument("loadout", StringArgumentType.word())
								.suggests((ctx, b) -> SharedSuggestionProvider.suggest(LoadoutPreset.ids(), b))
								.executes(ctx -> setLoadout(ctx, manager, StringArgumentType.getString(ctx, "loadout")))))
				.then(Commands.literal("status")
						.executes(ctx -> status(ctx, manager)))
				.then(Commands.literal("reload")
						.executes(ctx -> reload(ctx, manager)))
		);
	}

	private static int spawn(
			CommandContext<CommandSourceStack> ctx,
			SparBotManager manager,
			@Nullable String rawDiff,
			@Nullable String rawMode,
			@Nullable String rawLoadout
	) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		SparBotConfig cfg = manager.config();

		DifficultyProfile diff = DifficultyProfile.parse(rawDiff != null ? rawDiff : cfg.defaultDifficulty).orElse(null);
		if (diff == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown difficulty. Choose: " + String.join(", ", DifficultyProfile.ids())));
			return 0;
		}
		PracticeMode mode = PracticeMode.parse(rawMode != null ? rawMode : cfg.defaultMode).orElse(null);
		if (mode == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown mode. Choose: " + String.join(", ", PracticeMode.ids())));
			return 0;
		}
		LoadoutPreset loadout = LoadoutPreset.parse(rawLoadout != null ? rawLoadout : cfg.defaultLoadout).orElse(null);
		if (loadout == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown loadout. Choose: " + String.join(", ", LoadoutPreset.ids())));
			return 0;
		}

		SparBotManager.SpawnResult result = manager.spawnForPlayer(player, diff, mode, loadout);
		if (result.bot() == null) {
			ctx.getSource().sendFailure(Component.literal("[SparBot] " + result.message()));
			return 0;
		}

		ctx.getSource().sendSuccess(() -> Component.literal("[SparBot] " + result.message()).withStyle(ChatFormatting.GREEN), false);
		if (cfg.scaleMobAttackByDifficultyNote && player.level().getDifficulty() != Difficulty.NORMAL) {
			ctx.getSource().sendSystemMessage(Component.literal(
					"[SparBot] Note: world difficulty is " + player.level().getDifficulty().getSerializedName()
							+ ". Vanilla scales mobAttack damage on Easy/Hard and zeroes it on Peaceful; use /difficulty normal for 1:1 weapon damage.")
					.withStyle(ChatFormatting.YELLOW));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int despawn(CommandContext<CommandSourceStack> ctx, SparBotManager manager, boolean all) {
		CommandSourceStack source = ctx.getSource();
		UUID owner = source.getPlayer() != null ? source.getPlayer().getUUID() : null;
		int removed = (all || owner == null)
				? manager.despawnAll(source.getServer(), "command /sparbot stop|despawn all")
				: manager.despawnForOwner(source.getServer(), owner);
		source.sendSuccess(() -> Component.literal("[SparBot] Removed " + removed + " bot(s) and cleared tracked temporary blocks.")
				.withStyle(ChatFormatting.AQUA), false);
		return removed;
	}

	private static int setMode(CommandContext<CommandSourceStack> ctx, SparBotManager manager, String raw) {
		PracticeMode mode = PracticeMode.parse(raw).orElse(null);
		if (mode == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown mode. Choose: " + String.join(", ", PracticeMode.ids())));
			return 0;
		}
		List<SparringBotEntity> bots = ownedBots(ctx.getSource(), manager);
		if (bots.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[SparBot] No active bots to update."));
			return 0;
		}
		for (SparringBotEntity bot : bots) {
			bot.setPracticeMode(mode);
		}
		ctx.getSource().sendSuccess(() -> Component.literal("[SparBot] Updated " + bots.size() + " bot(s) to mode=" + mode.id()), false);
		return bots.size();
	}

	private static int setDifficulty(CommandContext<CommandSourceStack> ctx, SparBotManager manager, String raw) {
		DifficultyProfile diff = DifficultyProfile.parse(raw).orElse(null);
		if (diff == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown difficulty. Choose: " + String.join(", ", DifficultyProfile.ids())));
			return 0;
		}
		List<SparringBotEntity> bots = ownedBots(ctx.getSource(), manager);
		if (bots.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[SparBot] No active bots to update."));
			return 0;
		}
		for (SparringBotEntity bot : bots) {
			bot.setDifficultyProfile(diff);
		}
		ctx.getSource().sendSuccess(() -> Component.literal("[SparBot] Updated " + bots.size() + " bot(s) to difficulty=" + diff.id()), false);
		return bots.size();
	}

	private static int setLoadout(CommandContext<CommandSourceStack> ctx, SparBotManager manager, String raw) {
		LoadoutPreset loadout = LoadoutPreset.parse(raw).orElse(null);
		if (loadout == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown loadout. Choose: " + String.join(", ", LoadoutPreset.ids())));
			return 0;
		}
		List<SparringBotEntity> bots = ownedBots(ctx.getSource(), manager);
		if (bots.isEmpty()) {
			ctx.getSource().sendFailure(Component.literal("[SparBot] No active bots to update."));
			return 0;
		}
		for (SparringBotEntity bot : bots) {
			bot.applyLoadout(loadout);
		}
		ctx.getSource().sendSuccess(() -> Component.literal("[SparBot] Equipped " + bots.size() + " bot(s) with loadout=" + loadout.id()), false);
		return bots.size();
	}

	private static int status(CommandContext<CommandSourceStack> ctx, SparBotManager manager) {
		CommandSourceStack source = ctx.getSource();
		ServerPolicy.PolicyDecision decision = manager.checkPolicy(source.getServer());
		List<SparringBotEntity> bots = manager.listActive(source.getServer());
		source.sendSuccess(() -> Component.literal(
				"[SparBot] Policy: " + (decision.allowed() ? "ALLOWED" : "DENIED") + " — " + decision.reason()
						+ " | Active bots: " + bots.size() + "/" + manager.config().maxActiveBots)
				.withStyle(decision.allowed() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
		for (SparringBotEntity bot : bots) {
			source.sendSystemMessage(Component.literal(String.format(
					" - [BOT] %s | hp=%.1f/%.1f | state=%s | diff=%s | mode=%s | loadout=%s | tempBlocks=%d",
					bot.botLabel(), bot.getHealth(), bot.getMaxHealth(), bot.combatState(),
					bot.difficultyProfile().id(), bot.practiceMode().id(), bot.loadoutPreset().id(),
					bot.trackedBlockCount())));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int reload(CommandContext<CommandSourceStack> ctx, SparBotManager manager) {
		List<String> notices = manager.reloadConfig(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.literal("[SparBot] Reloaded configuration."), false);
		for (String notice : notices) {
			ctx.getSource().sendSystemMessage(Component.literal(" - " + notice).withStyle(ChatFormatting.YELLOW));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static List<SparringBotEntity> ownedBots(CommandSourceStack source, SparBotManager manager) {
		UUID owner = source.getPlayer() != null ? source.getPlayer().getUUID() : null;
		return manager.listForOwner(source.getServer(), owner);
	}
}
