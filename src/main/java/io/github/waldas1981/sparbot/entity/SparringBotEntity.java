package io.github.waldas1981.sparbot.entity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import io.github.waldas1981.sparbot.core.CombatBrain;
import io.github.waldas1981.sparbot.core.CombatMath;
import io.github.waldas1981.sparbot.core.DifficultyProfile;
import io.github.waldas1981.sparbot.core.LoadoutPreset;
import io.github.waldas1981.sparbot.core.PracticeMode;
import io.github.waldas1981.sparbot.core.SparBotConfig;

/**
 * Server-authoritative PvP sparring opponent with a player-sized hitbox (0.6 x 1.8).
 *
 * <p>Identity is permanently enforced as {@code [BOT] <label> (<difficulty>)} with no disguise
 * option. Because this extends {@link PathfinderMob} rather than {@code Player}, vanilla Java
 * Edition attack cooldowns, critical hits, sprint-knockback, and axe shield-disable timers are
 * explicitly enforced here rather than assumed from {@code Player#attack}.
 */
public class SparringBotEntity extends PathfinderMob {
	/**
	 * Conservative MoveControl base speed: vanilla MoveControl squares the speed factor in
	 * travel inputs, so 0.27 with +30% sprint (~0.351, 0.351^2 = 0.123) stays at or below
	 * vanilla player sprint acceleration (0.13). Tune after in-game benchmarking if needed.
	 */
	private static final double CONSERVATIVE_MOB_BASE_SPEED = 0.27;

	private record PlacedBlock(BlockPos pos, Block block, int expireTick) {
	}

	private final CombatBrain brain = new CombatBrain();
	private final List<PlacedBlock> placedBlocks = new ArrayList<>();

	private String botLabel = "Trainer";
	private @Nullable UUID ownerUuid;
	private @Nullable UUID targetUuid;
	private Vec3 anchorPos = Vec3.ZERO;
	private DifficultyProfile difficultyProfile = DifficultyProfile.INTERMEDIATE;
	private PracticeMode practiceMode = PracticeMode.DUEL;
	private LoadoutPreset loadoutPreset = LoadoutPreset.AXE_SHIELD;
	private CombatBrain.WeaponChoice equippedWeapon = CombatBrain.WeaponChoice.SWORD;

	private SparBotConfig config = new SparBotConfig();
	private int ticksSinceAttackOrSwap = 20;
	private int shieldDisableTicks = 0;
	private int sessionAgeTicks = 0;
	private int repathCooldown = 0;
	private int stuckTicks = 0;
	private int pvpWarnCooldown = 0;
	private boolean hurtThisTick = false;
	private Vec3 lastProgressPos = Vec3.ZERO;

	public SparringBotEntity(EntityType<? extends SparringBotEntity> type, Level level) {
		super(type, level);
		this.setCanPickUpLoot(false);
		this.setPersistenceRequired();
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			this.setDropChance(slot, 0.0f);
		}
		this.getNavigation().setCanFloat(true);
		enforceIdentity();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, CONSERVATIVE_MOB_BASE_SPEED)
				.add(Attributes.ATTACK_DAMAGE, 1.0)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.0);
	}

	@Override
	protected void registerGoals() {
		// All combat and locomotion decisions run in customServerAiStep via CombatBrain.
	}

	public void configure(
			String label,
			@Nullable UUID ownerUuid,
			@Nullable UUID targetUuid,
			Vec3 anchorPos,
			DifficultyProfile difficulty,
			PracticeMode mode,
			LoadoutPreset loadout,
			SparBotConfig config
	) {
		this.botLabel = (label == null || label.isBlank()) ? "Trainer" : label.trim();
		this.ownerUuid = ownerUuid;
		this.targetUuid = targetUuid;
		this.anchorPos = anchorPos;
		this.lastProgressPos = anchorPos;
		this.difficultyProfile = difficulty;
		this.practiceMode = mode;
		this.config = config;
		applyLoadout(loadout);
		this.brain.reset();
		this.sessionAgeTicks = 0;
		enforceIdentity();
	}

	public void applyConfig(SparBotConfig newConfig) {
		this.config = newConfig;
		this.setGlowingTag(newConfig.botGlowingOutline);
	}

	public void setDifficultyProfile(DifficultyProfile difficulty) {
		this.difficultyProfile = difficulty;
		enforceIdentity();
	}

	public void setPracticeMode(PracticeMode mode) {
		this.practiceMode = mode;
		if (mode == PracticeMode.IDLE && this.isUsingItem()) {
			this.stopUsingItem();
		}
		this.brain.reset();
	}

	public void applyLoadout(LoadoutPreset loadout) {
		this.loadoutPreset = loadout;
		this.equippedWeapon = CombatBrain.WeaponChoice.SWORD;
		this.ticksSinceAttackOrSwap = 0;
		if (this.isUsingItem()) {
			this.stopUsingItem();
		}

		for (EquipmentSlot slot : EquipmentSlot.values()) {
			this.setItemSlot(slot, ItemStack.EMPTY);
			this.setDropChance(slot, 0.0f);
		}

		switch (loadout) {
			case TRAINING -> {
				this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
				this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
				this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
				this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
			}
			case SWORD -> {
				this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
				this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
			}
			case AXE_SHIELD -> {
				this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
				this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
				this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
			}
			case DIAMOND_FULL -> {
				this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
				this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
				this.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
				this.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
				this.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
			}
		}
		this.setHealth(this.getMaxHealth());
	}

	public @Nullable UUID ownerUuid() {
		return this.ownerUuid;
	}

	public @Nullable UUID targetUuid() {
		return this.targetUuid;
	}

	public String botLabel() {
		return this.botLabel;
	}

	public DifficultyProfile difficultyProfile() {
		return this.difficultyProfile;
	}

	public PracticeMode practiceMode() {
		return this.practiceMode;
	}

	public LoadoutPreset loadoutPreset() {
		return this.loadoutPreset;
	}

	public CombatBrain.State combatState() {
		return this.brain.state();
	}

	public int trackedBlockCount() {
		return this.placedBlocks.size();
	}

	/**
	 * Always keeps the visible [BOT] nameplate active so the entity cannot be disguised.
	 */
	private void enforceIdentity() {
		Component tag = Component.literal("[BOT] ")
				.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal(this.botLabel + " ")
						.withStyle(ChatFormatting.WHITE))
				.append(Component.literal("(" + this.difficultyProfile.id() + ")")
						.withStyle(ChatFormatting.AQUA));
		super.setCustomName(tag);
		super.setCustomNameVisible(true);
		this.setGlowingTag(this.config.botGlowingOutline);
	}

	@Override
	public void setCustomName(@Nullable Component name) {
		// Ignore external renames that would strip the mandatory [BOT] prefix.
		enforceIdentity();
	}

	@Override
	public void setCustomNameVisible(boolean alwaysRenderNameTag) {
		super.setCustomNameVisible(true);
	}

	@Override
	public boolean shouldShowName() {
		return true;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	public boolean shouldDropExperience() {
		return false;
	}

	@Override
	protected boolean shouldDropLoot(ServerLevel level) {
		return false;
	}

	@Override
	protected void dropEquipment(ServerLevel level) {
		// Practice kits never drop items.
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean wasBlocking = this.isBlocking();
		float disableSeconds = 0.0f;
		boolean frontal = false;
		Entity attacker = source.getEntity();
		if (wasBlocking && attacker instanceof LivingEntity livingAttacker) {
			disableSeconds = livingAttacker.getSecondsToDisableBlocking();
			frontal = CombatMath.isInFrontalShieldArc(
					this.getYHeadRot(), this.getX(), this.getZ(), attacker.getX(), attacker.getZ());
		}

		boolean damaged = super.hurtServer(level, source, amount);

		// Mobs lack Player ItemCooldowns, so enforce the vanilla 5-second axe shield stun explicitly.
		if (wasBlocking && frontal && disableSeconds > 0.0f) {
			this.stopUsingItem();
			int ticks = Math.max(20, Math.round(disableSeconds * 20.0f));
			this.shieldDisableTicks = Math.max(ticks, this.config.shieldDisableTicks);
			level.playSound(null, this.getX(), this.getY(), this.getZ(),
					SoundEvents.SHIELD_BREAK.value(), SoundSource.NEUTRAL, 0.9f, 1.0f);
		}
		if (damaged) {
			this.hurtThisTick = true;
		}
		return damaged;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		this.sessionAgeTicks++;
		this.ticksSinceAttackOrSwap++;
		if (this.shieldDisableTicks > 0) this.shieldDisableTicks--;
		if (this.repathCooldown > 0) this.repathCooldown--;
		if (this.pvpWarnCooldown > 0) this.pvpWarnCooldown--;

		pruneExpiredBlocks(level);
		enforceIdentity();

		if (this.config.maxSessionTicks > 0 && this.sessionAgeTicks >= this.config.maxSessionTicks) {
			cleanupTemporaryBlocks(level);
			this.discard();
			return;
		}

		updateStuckDetector();

		ServerPlayer target = resolveTarget(level);
		PracticeMode effectiveMode = this.practiceMode;
		if (target != null && effectiveMode == PracticeMode.DUEL && !level.isPvpAllowed()) {
			effectiveMode = PracticeMode.IDLE;
			if (this.pvpWarnCooldown == 0) {
				target.sendSystemMessage(Component.literal(
						"[SparBot] World PvP gamerule is false; bot is paused in IDLE mode.")
						.withStyle(ChatFormatting.YELLOW));
				this.pvpWarnCooldown = 200;
			}
		}

		float attackSpeed = currentAttackSpeed();
		float attackCharge = CombatMath.attackCharge(this.ticksSinceAttackOrSwap, attackSpeed);
		double distFromAnchor = this.position().distanceTo(this.anchorPos);

		if (distFromAnchor > this.config.arenaRadius + 12.0) {
			this.getNavigation().stop();
			this.snapTo(this.anchorPos.x, this.anchorPos.y, this.anchorPos.z, this.getYRot(), 0.0f);
			this.setDeltaMovement(Vec3.ZERO);
			distFromAnchor = 0.0;
		}

		CombatBrain.Observation obs = buildObservation(level, target, attackCharge, distFromAnchor);
		CombatBrain.Intent intent = this.brain.tick(
				obs,
				this.difficultyProfile.params(),
				effectiveMode,
				this.random.nextDouble(),
				this.random.nextDouble(),
				this.random.nextDouble()
		);

		applyIntent(level, target, intent, attackCharge);
		this.hurtThisTick = false;
	}

	private CombatBrain.Observation buildObservation(
			ServerLevel level,
			@Nullable ServerPlayer target,
			float attackCharge,
			double distFromAnchor
	) {
		boolean targetValid = target != null;
		boolean los = targetValid && this.hasLineOfSight(target);
		boolean targetBlocking = targetValid && target.isBlocking();
		boolean targetHoldingAxe = targetValid && target.getSecondsToDisableBlocking() > 0.0f;
		boolean targetLooking = targetValid && CombatMath.isInFrontalShieldArc(
				target.getYHeadRot(), target.getX(), target.getZ(), this.getX(), this.getZ());
		boolean targetInvuln = targetValid && target.getInvulnerableTime() > 10;

		Vec3 eye = this.getEyePosition();
		double boxDist = 999.0;
		double dx = 0.0;
		double dy = 0.0;
		double dz = 0.0;
		if (targetValid) {
			AABB box = target.getBoundingBox();
			boxDist = CombatMath.distanceToBox(
					eye.x, eye.y, eye.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
			dx = target.getX() - eye.x;
			dy = (target.getY() + target.getBbHeight() * 0.72) - eye.y;
			dz = target.getZ() - eye.z;
		}

		Vec3 vel = this.getDeltaMovement();
		boolean blockAllowed = this.config.allowBlockPlacement && level.getGameRules().get(GameRules.MOB_GRIEFING);

		return new CombatBrain.Observation(
				targetValid,
				los,
				targetBlocking,
				targetHoldingAxe,
				targetLooking,
				targetInvuln,
				boxDist,
				dx,
				dy,
				dz,
				distFromAnchor,
				this.config.arenaRadius,
				this.getYHeadRot(),
				this.getXRot(),
				this.onGround(),
				vel.y,
				this.fallDistance,
				this.isSprinting(),
				this.isInWater(),
				this.onClimbable(),
				this.isPassenger(),
				this.hurtThisTick,
				this.stuckTicks >= 30,
				this.isBlocking(),
				this.shieldDisableTicks > 0,
				attackCharge,
				this.equippedWeapon,
				blockAllowed,
				this.loadoutPreset.hasAxe(),
				this.loadoutPreset.hasShield(),
				this.loadoutPreset.hasTemporaryObstacles()
		);
	}

	private void applyIntent(
			ServerLevel level,
			@Nullable ServerPlayer target,
			CombatBrain.Intent intent,
			float attackCharge
	) {
		if (intent.weapon() != this.equippedWeapon) {
			switchWeapon(intent.weapon());
		}

		// Shield handling
		if (intent.raiseShield() && this.shieldDisableTicks == 0
				&& this.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS)) {
			if (!this.isUsingItem()) {
				this.startUsingItem(InteractionHand.OFF_HAND);
			}
		} else if (this.isUsingItem()) {
			this.stopUsingItem();
		}

		boolean isShielding = this.isUsingItem();
		float speedScale = this.difficultyProfile.params().moveSpeedScale();
		if (isShielding) {
			speedScale *= 0.45f;
		}

		if (intent.state() == CombatBrain.State.RETURN_TO_ANCHOR) {
			this.setSprinting(true);
			if (this.repathCooldown == 0) {
				this.getNavigation().moveTo(this.anchorPos.x, this.anchorPos.y, this.anchorPos.z, speedScale);
				this.repathCooldown = this.config.repathIntervalTicks;
			}
			return;
		}

		// Smooth head/body facing
		this.setYRot(intent.aimYaw());
		this.setYHeadRot(intent.aimYaw());
		this.setYBodyRot(intent.aimYaw());
		this.setXRot(intent.aimPitch());
		if (target != null) {
			this.getLookControl().setLookAt(target, this.difficultyProfile.params().maxTurnDegPerTick(), 30.0f);
		}

		if (intent.state() == CombatBrain.State.IDLE) {
			this.getNavigation().stop();
			this.getMoveControl().setWait();
			this.setSprinting(false);
			return;
		}

		boolean allowSprint = intent.sprint() && !isShielding && intent.forward() > 0.2f;
		this.setSprinting(allowSprint);

		if (intent.state() == CombatBrain.State.APPROACH && target != null) {
			if (this.repathCooldown == 0) {
				this.getNavigation().moveTo(target, speedScale);
				this.repathCooldown = this.config.repathIntervalTicks;
			}
		} else {
			this.getNavigation().stop();
			this.getMoveControl().strafe(intent.forward() * speedScale, intent.strafe() * speedScale);
		}

		if (intent.jump() && this.onGround() && !isShielding) {
			this.getJumpControl().jump();
		}

		if (intent.obstacle() != CombatBrain.ObstacleChoice.NONE && target != null) {
			tryPlaceTemporaryObstacle(level, target, intent.obstacle());
		}

		if (intent.attackStyle() != CombatBrain.AttackStyle.NONE && target != null && !isShielding) {
			performMeleeAttack(level, target, intent.attackStyle(), attackCharge);
		}
	}

	private void switchWeapon(CombatBrain.WeaponChoice next) {
		this.equippedWeapon = next;
		this.ticksSinceAttackOrSwap = 0; // Matches vanilla Java Edition swap cooldown reset.
		if (next == CombatBrain.WeaponChoice.AXE && this.loadoutPreset.hasAxe()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_AXE));
			return;
		}
		ItemStack sword = switch (this.loadoutPreset) {
			case TRAINING -> new ItemStack(Items.WOODEN_SWORD);
			case SWORD -> new ItemStack(Items.IRON_SWORD);
			case AXE_SHIELD, DIAMOND_FULL -> new ItemStack(Items.DIAMOND_SWORD);
		};
		this.setItemSlot(EquipmentSlot.MAINHAND, sword);
	}

	private void performMeleeAttack(
			ServerLevel level,
			ServerPlayer target,
			CombatBrain.AttackStyle style,
			float attackCharge
	) {
		if (!level.isPvpAllowed() || level.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		// Final server-side vanilla reach gate (<= 3.0 blocks).
		Vec3 eye = this.getEyePosition();
		AABB box = target.getBoundingBox();
		double dist = CombatMath.distanceToBox(
				eye.x, eye.y, eye.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
		if (dist > CombatMath.VANILLA_PLAYER_REACH || !this.hasLineOfSight(target)) {
			return;
		}

		float baseDamage = currentWeaponBaseDamage();
		float scaledDamage = baseDamage * CombatMath.cooldownDamageMultiplier(attackCharge);
		if (style == CombatBrain.AttackStyle.CRIT) {
			scaledDamage *= CombatMath.CRITICAL_MULTIPLIER;
		}

		boolean targetWasBlocking = target.isBlocking();
		DamageSource source = this.damageSources().mobAttack(this);

		this.swingForAttack(InteractionHand.MAIN_HAND);
		this.ticksSinceAttackOrSwap = 0;

		boolean hurt = target.hurtServer(level, source, scaledDamage);
		if (!hurt || targetWasBlocking) {
			return;
		}

		if (style == CombatBrain.AttackStyle.CRIT) {
			level.sendParticles(ParticleTypes.CRIT,
					target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
					10, 0.3, 0.3, 0.3, 0.1);
			level.playSound(null, this.getX(), this.getY(), this.getZ(),
					SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.NEUTRAL, 0.9f, 1.0f);
		} else if (style == CombatBrain.AttackStyle.SPRINT_KB) {
			double yawRad = Math.toRadians(this.getYHeadRot());
			target.knockback(0.5, Math.sin(yawRad), -Math.cos(yawRad), source, 0.0f);
			// Entity#hurtMarked was removed in 26.3; sync velocity packet explicitly to ServerPlayer.
			target.connection.send(new ClientboundSetEntityMotionPacket(target));
			// Matches vanilla Java sprint-attack cancel & 0.6x horizontal slowdown (MC-311799).
			this.setSprinting(false);
			Vec3 dm = this.getDeltaMovement();
			this.setDeltaMovement(dm.x * 0.6, dm.y, dm.z * 0.6);
			level.playSound(null, this.getX(), this.getY(), this.getZ(),
					SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 0.9f, 1.0f);
		} else {
			level.playSound(null, this.getX(), this.getY(), this.getZ(),
					SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL, 0.7f, 1.0f);
		}
	}

	private void tryPlaceTemporaryObstacle(
			ServerLevel level,
			ServerPlayer target,
			CombatBrain.ObstacleChoice choice
	) {
		if (!this.config.allowBlockPlacement || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			return;
		}
		if (this.placedBlocks.size() >= this.config.maxTemporaryBlocksPerBot) {
			return;
		}

		Block block = choice == CombatBrain.ObstacleChoice.COBWEB ? Blocks.COBWEB : Blocks.OAK_PLANKS;
		BlockPos pos = choice == CombatBrain.ObstacleChoice.COBWEB
				? target.blockPosition()
				: BlockPos.containing(
						(this.getX() + target.getX()) * 0.5,
						target.getY(),
						(this.getZ() + target.getZ()) * 0.5);

		if (Vec3.atCenterOf(pos).distanceTo(this.anchorPos) > this.config.arenaRadius) {
			return;
		}
		if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
			return;
		}
		AABB blockBox = new AABB(pos);
		if (this.getBoundingBox().intersects(blockBox)) {
			return;
		}
		if (choice == CombatBrain.ObstacleChoice.PLANK && target.getBoundingBox().intersects(blockBox)) {
			return;
		}
		BlockState existing = level.getBlockState(pos);
		if (!existing.canBeReplaced() || !existing.getFluidState().isEmpty()) {
			return;
		}
		if (level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
			return;
		}

		if (level.setBlockAndUpdate(pos, block.defaultBlockState())) {
			this.placedBlocks.add(new PlacedBlock(pos.immutable(), block,
					this.sessionAgeTicks + this.config.temporaryBlockLifetimeTicks));
		}
	}

	private void pruneExpiredBlocks(ServerLevel level) {
		Iterator<PlacedBlock> it = this.placedBlocks.iterator();
		while (it.hasNext()) {
			PlacedBlock pb = it.next();
			if (this.sessionAgeTicks >= pb.expireTick()) {
				removeIfUnchanged(level, pb);
				it.remove();
			}
		}
	}

	public void cleanupTemporaryBlocks(ServerLevel level) {
		for (PlacedBlock pb : this.placedBlocks) {
			removeIfUnchanged(level, pb);
		}
		this.placedBlocks.clear();
	}

	private static void removeIfUnchanged(ServerLevel level, PlacedBlock pb) {
		if (level.isLoaded(pb.pos()) && level.getBlockState(pb.pos()).is(pb.block())) {
			level.removeBlock(pb.pos(), false);
		}
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel serverLevel) {
			cleanupTemporaryBlocks(serverLevel);
		}
		super.die(source);
	}

	@Override
	public void onRemoval(Entity.RemovalReason reason) {
		if (this.level() instanceof ServerLevel serverLevel) {
			cleanupTemporaryBlocks(serverLevel);
		}
		super.onRemoval(reason);
	}

	private @Nullable ServerPlayer resolveTarget(ServerLevel level) {
		if (this.targetUuid == null) {
			return null;
		}
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(this.targetUuid);
		if (player == null || player.level() != level || !player.isAlive()
				|| player.isCreative() || player.isSpectator()) {
			return null;
		}
		if (player.position().distanceTo(this.anchorPos) > this.config.arenaRadius + 6.0) {
			return null;
		}
		return player;
	}

	private void updateStuckDetector() {
		if (this.sessionAgeTicks % 10 != 0) {
			return;
		}
		if (this.practiceMode == PracticeMode.IDLE || this.brain.state() == CombatBrain.State.IDLE) {
			this.stuckTicks = 0;
			this.lastProgressPos = this.position();
			return;
		}
		if (this.position().distanceTo(this.lastProgressPos) < 0.15) {
			this.stuckTicks += 10;
		} else {
			this.stuckTicks = 0;
		}
		this.lastProgressPos = this.position();
	}

	private float currentAttackSpeed() {
		if (this.equippedWeapon == CombatBrain.WeaponChoice.AXE) {
			return CombatMath.DIAMOND_AXE_ATTACK_SPEED;
		}
		return CombatMath.SWORD_ATTACK_SPEED;
	}

	private float currentWeaponBaseDamage() {
		if (this.equippedWeapon == CombatBrain.WeaponChoice.AXE) {
			return 9.0f; // Diamond axe base damage in Java Edition.
		}
		return switch (this.loadoutPreset) {
			case TRAINING -> 4.0f; // Wooden sword
			case SWORD -> 6.0f; // Iron sword
			case AXE_SHIELD, DIAMOND_FULL -> 7.0f; // Diamond sword
		};
	}

	@Override
	public float getSecondsToDisableBlocking() {
		return this.equippedWeapon == CombatBrain.WeaponChoice.AXE ? 5.0f : 0.0f;
	}
}
