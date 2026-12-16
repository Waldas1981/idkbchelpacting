package io.github.waldas1981.sparbot.entity;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;

import io.github.waldas1981.sparbot.SparBotMod;

/**
 * Registers the server-authoritative {@link SparringBotEntity} with a vanilla player hitbox
 * (0.6 x 1.8 blocks, eye height 1.62). Marked noSummon, noSave, and noLootTable so bots can
 * only be created via the policy-checked {@code /sparbot} command and never persist or drop loot.
 */
public final class ModEntityTypes {
	public static final ResourceKey<EntityType<?>> SPARRING_BOT_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SparBotMod.id("sparring_bot"));

	public static final EntityType<SparringBotEntity> SPARRING_BOT = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			SPARRING_BOT_KEY,
			EntityType.Builder.<SparringBotEntity>of(SparringBotEntity::new, MobCategory.MISC)
					.sized(0.6f, 1.8f)
					.eyeHeight(1.62f)
					.clientTrackingRange(10)
					.updateInterval(2)
					.noSummon()
					.noSave()
					.noLootTable()
					.build(SPARRING_BOT_KEY)
	);

	private ModEntityTypes() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(SPARRING_BOT, SparringBotEntity.createAttributes());
	}
}
