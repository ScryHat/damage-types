package com.scryhat.damagetypes;

import com.scryhat.damagetypes.mixin.GameRulesInvoker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What lightning damage does besides hurting:
 * <ul>
 * <li>Every hit deals a random share of its damage.
 * <li>It shocks: the next direct hit on the target, of any kind, deals more and ends the shock.
 * <li>It may jump on to another enemy nearby, for less damage.
 * </ul>
 * Damage types in the tag {@code damagetypes:shocks} do this: this mod's lightning, but not vanilla's lightning bolts. The
 * attacker's attributes change the numbers. Damage that nobody caused uses their defaults.
 */
public final class Lightning {
	private static final int SHOCK_TICKS = 60;
	/** How much of its damage a jump keeps. */
	private static final float JUMP_DAMAGE = 0.5F;

	static final Attribute MIN_DAMAGE = attribute("lightning_min_damage", 50, 1000);
	static final Attribute MAX_DAMAGE = attribute("lightning_max_damage", 150, 1000);
	static final Attribute SHOCK_STRENGTH = attribute("shock_strength", 25, 1000);
	static final Attribute CHAIN_CHANCE = attribute("chain_chance", 30, 100);
	static final Attribute CHAIN_RANGE = attribute("chain_range", 4, 64);
	static final Attribute CHAIN_JUMPS = attribute("chain_jumps", 2, 64);

	private static final TagKey<DamageType> SHOCKS = TagKey.create(Registries.DAMAGE_TYPE, id("shocks"));
	private static final TagKey<DamageType> HITS = TagKey.create(Registries.DAMAGE_TYPE, id("own_cooldown"));
	private static final TagKey<DamageType> OVER_TIME = TagKey.create(Registries.DAMAGE_TYPE, id("over_time"));

	private static @Nullable MobEffect shocked;
	/** Whether lightning jumps to anything nearby, instead of only to enemies. */
	private static @Nullable GameRule<Boolean> chainsHitAnything;

	/** How much more the next hit deals, in percent, while the target has the effect. */
	private double strength;

	/** Implemented by every living entity. */
	public interface Target {
		Lightning damagetypes$lightning();
	}

	/** A hit, as the mixin sees it. */
	public interface Hit {
		boolean hurt(DamageSource source, float damage);
	}

	/** The effect that shows a shock. Not before mods are loaded. */
	public static Holder<MobEffect> shockedEffect() {
		return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(shocked);
	}

	/** The least that an attacker's lightning hits can deal, in percent of their damage. */
	public static Holder<Attribute> minDamage() {
		return holder(MIN_DAMAGE);
	}

	/** The most that an attacker's lightning hits can deal, in percent of their damage. */
	public static Holder<Attribute> maxDamage() {
		return holder(MAX_DAMAGE);
	}

	/** How much more the next hit deals to a target that the attacker shocked, in percent. */
	public static Holder<Attribute> shockStrength() {
		return holder(SHOCK_STRENGTH);
	}

	/** How likely an attacker's lightning is to jump on after each hit, in percent. */
	public static Holder<Attribute> chainChance() {
		return holder(CHAIN_CHANCE);
	}

	/** How far an attacker's lightning can jump, in blocks. */
	public static Holder<Attribute> chainRange() {
		return holder(CHAIN_RANGE);
	}

	/** How often an attacker's lightning can jump on from the first target. */
	public static Holder<Attribute> chainJumps() {
		return holder(CHAIN_JUMPS);
	}

	/**
	 * Shocks the target without hurting it. The strength is the attacker's, or the default without one. Of two shocks, the
	 * highest strength and the longest time win.
	 */
	public static void shock(LivingEntity target, @Nullable Entity attacker) {
		Lightning lightning = of(target);
		double current = target.hasEffect(shockedEffect()) ? lightning.strength() : 0;
		if (target.addEffect(new MobEffectInstance(shockedEffect(), SHOCK_TICKS)) || current > 0) {
			lightning.strength = Math.max(current, value(attacker, SHOCK_STRENGTH));
		}
	}

	/** For the mixin: hurts an entity, with everything that lightning and shocks add. */
	public static boolean onHurt(ServerLevel level, LivingEntity entity, DamageSource source, float damage, Hit hit) {
		boolean isLightning = source.is(SHOCKS);
		Entity attacker = source.getEntity();
		if (isLightning && !(source instanceof Jump)) {
			double least = value(attacker, MIN_DAMAGE);
			double most = Math.max(least, value(attacker, MAX_DAMAGE));
			damage *= (float) ((least + (most - least) * entity.getRandom().nextDouble()) / 100);
		}
		boolean usesShock = entity.hasEffect(shockedEffect()) && isDirect(source);
		float dealt = usesShock ? damage * (float) (1 + of(entity).strength() / 100) : damage;
		if (!hit.hurt(source, dealt)) {
			return false;
		}
		if (usesShock) {
			entity.removeEffect(shockedEffect());
		}
		if (isLightning) {
			if (entity.isAlive()) {
				shock(entity, attacker);
			}
			// Without the shock's extra damage, which is only for the target that had it.
			jump(level, entity, source, damage);
		}
		return true;
	}

	/** For the entrypoints: registers the effect. */
	public static void registerEffects(BiConsumer<Identifier, MobEffect> registry) {
		shocked = new MobEffect(MobEffectCategory.HARMFUL, 0xF7E463, ParticleTypes.ELECTRIC_SPARK) {
		};
		registry.accept(id("shocked"), shocked);
	}

	/** For the entrypoints: registers the game rule. */
	public static void registerGameRules() {
		chainsHitAnything = GameRulesInvoker.damagetypes$registerBoolean(DamageKind.MOD_ID + ":lightning_chains_hit_anything",
				GameRuleCategory.PLAYER, false);
	}

	/** Not damage over time, and not from the surroundings either, such as a fall. */
	private static boolean isDirect(DamageSource source) {
		return !source.is(OVER_TIME) && !(source.getDirectEntity() instanceof AreaEffectCloud)
				&& (source.getDirectEntity() != null || source.is(HITS));
	}

	private static void jump(ServerLevel level, LivingEntity from, DamageSource source, float damage) {
		Entity attacker = source.getEntity();
		List<Entity> hit = source instanceof Jump jump ? jump.hit : new ArrayList<>();
		hit.add(from);
		if (hit.size() > (int) value(attacker, CHAIN_JUMPS)
				|| from.getRandom().nextDouble() * 100 >= value(attacker, CHAIN_CHANCE)) {
			return;
		}
		double range = value(attacker, CHAIN_RANGE);
		Jump jump = new Jump(source, hit);
		Optional<LivingEntity> next = level.getEntitiesOfClass(LivingEntity.class, from.getBoundingBox().inflate(range),
				target -> !hit.contains(target) && from.distanceToSqr(target) <= range * range
						&& canJumpTo(level, attacker, target) && !target.isInvulnerableTo(level, jump) && from.hasLineOfSight(target))
				.stream().min(Comparator.comparingDouble(from::distanceToSqr));
		next.ifPresent(target -> {
			spark(level, middle(from), middle(target));
			target.hurtServer(level, jump, damage * JUMP_DAMAGE);
		});
	}

	private static boolean canJumpTo(ServerLevel level, @Nullable Entity attacker, LivingEntity target) {
		if (!target.isAlive() || !target.attackable() || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(target)) {
			return false;
		}
		if (!level.getGameRules().get(chainsHitAnything) && !Hostility.isEnemy(level, attacker, target)) {
			return false;
		}
		if (attacker == null) {
			return true;
		}
		return target != attacker
				// Teammates, and the owner of an attacking pet.
				&& !attacker.isAlliedTo(target) && !target.isAlliedTo(attacker)
				&& !(target instanceof OwnableEntity pet && pet.getOwner() == attacker)
				// Whatever the attacker rides.
				&& target.getRootVehicle() != attacker.getRootVehicle()
				&& !(attacker instanceof Player player && target instanceof Player other && !player.canHarmPlayer(other));
	}

	private static void spark(ServerLevel level, Vec3 from, Vec3 to) {
		int steps = Math.max(4, (int) (from.distanceTo(to) * 6));
		for (int i = 0; i <= steps; i++) {
			Vec3 at = from.lerp(to, (double) i / steps);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.06, 0.06, 0.06, 0);
		}
	}

	private static Vec3 middle(Entity entity) {
		return entity.getBoundingBox().getCenter();
	}

	/** The default if the effect was given by something else, such as a command. */
	private double strength() {
		return strength > 0 ? strength : SHOCK_STRENGTH.getDefaultValue();
	}

	private static double value(@Nullable Entity attacker, Attribute attribute) {
		return attacker instanceof LivingEntity living ? living.getAttributeValue(holder(attribute))
				: attribute.getDefaultValue();
	}

	private static Attribute attribute(String name, double defaultValue, double max) {
		return new RangedAttribute("attribute.name.damagetypes." + name, defaultValue, 0, max);
	}

	private static Holder<Attribute> holder(Attribute attribute) {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
	}

	private static Lightning of(LivingEntity entity) {
		return ((Target) entity).damagetypes$lightning();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path);
	}

	/** Lightning that jumped on from another target. Its damage was rolled for the first one. */
	private static final class Jump extends DamageSource {
		private final DamageSource source;
		private final List<Entity> hit;

		Jump(DamageSource source, List<Entity> hit) {
			super(source.typeHolder(), source.getDirectEntity(), source.getEntity());
			this.source = source;
			this.hit = hit;
		}

		@Override
		public boolean is(TagKey<DamageType> tag) {
			return source.is(tag);
		}
	}
}
