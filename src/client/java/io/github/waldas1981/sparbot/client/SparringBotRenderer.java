package io.github.waldas1981.sparbot.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

import io.github.waldas1981.sparbot.SparBotMod;
import io.github.waldas1981.sparbot.entity.SparringBotEntity;

/**
 * Renders {@link SparringBotEntity} with a fixed high-visibility training-dummy texture and
 * always-visible {@code [BOT]} nameplate. Uses {@link HumanoidRenderState} rather than
 * {@code AvatarRenderState} so it never falls back to default player skins.
 */
public final class SparringBotRenderer
		extends HumanoidMobRenderer<SparringBotEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {

	public static final ModelLayerLocation LAYER =
			new ModelLayerLocation(SparBotMod.id("sparring_bot"), "main");

	private static final Identifier TEXTURE =
			SparBotMod.id("textures/entity/sparring_bot.png");

	public SparringBotRenderer(EntityRendererProvider.Context context) {
		super(context, new HumanoidModel<>(context.bakeLayer(LAYER)), 0.5f);
		// HumanoidMobRenderer already attaches ItemInHandLayer; add armor rendering for loadouts.
		this.addLayer(new HumanoidArmorLayer<>(
				this,
				ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
				context.getEquipmentRenderer()
		));
	}

	public static LayerDefinition createBodyLayer() {
		return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f), 64, 64);
	}

	@Override
	public HumanoidRenderState createRenderState() {
		return new HumanoidRenderState();
	}

	@Override
	public Identifier getTextureLocation(HumanoidRenderState state) {
		return TEXTURE;
	}

	@Override
	protected boolean shouldShowName(SparringBotEntity entity, double distanceToCameraSq) {
		return true;
	}
}
