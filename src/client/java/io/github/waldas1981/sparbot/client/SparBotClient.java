package io.github.waldas1981.sparbot.client;

import net.minecraft.client.renderer.entity.EntityRenderers;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

import io.github.waldas1981.sparbot.entity.ModEntityTypes;

/**
 * Minimal client-only entrypoint: registers the clearly distinguishable training-dummy
 * model layer and renderer. Contains zero combat, movement, aiming, or input automation.
 */
public final class SparBotClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(
				SparringBotRenderer.LAYER,
				SparringBotRenderer::createBodyLayer
		);
		EntityRenderers.register(ModEntityTypes.SPARRING_BOT, SparringBotRenderer::new);
	}
}
