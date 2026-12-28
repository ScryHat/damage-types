package com.scryhat.damagetypes;

import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * What frost damage does besides hurting: it chills, and enough of it freezes.
 * <ul>
 * <li>Every living entity has a chill meter. Frost hits add to it by the share of maximum health they took, and it drains by
 * itself. The fuller it is, the slower the entity moves and acts.
 * <li>A full meter freezes: the target can't move, attack or use anything, and {@link Icicle icicles} hold it. That empties
 * the meter, and nothing fills it until the target thaws.
 * </ul>
 * Damage types in the tag {@code damagetypes:chills} do this: this mod's frost, but not vanilla's freezing.
 */
public final class Frost {
	private static final float FULL = 100;
	/** How much a hit adds to the meter for each percent of maximum health it takes. */
	private static final float CHILL_PER_PERCENT = 2;
	private static final float DRAIN_PER_SECOND = 10;
	private static final int FREEZE_TICKS = 60;

	/** Players see the meter as an effect with this many levels, that each slow movement and actions by
	 * {@link #SLOW_PER_LEVEL}. */
	private static final int LEVELS = 10;
	private static final float SLOW_PER_LEVEL = 0.08F;

	/** How fast an entity acts, from 0 (frozen) to 1. Known to all clients, unlike other entities' effects. */
	static final Attribute ACTION_SPEED =
			new RangedAttribute("attribute.name.damagetypes.action_speed", 1, 0, 1).setSyncable(true);
	/** How much more an attacker's hits chill, in percent. */
	static final Attribute CHILL_STRENGTH =
			new RangedAttribute("attribute.name.damagetypes.chill_strength", 0, -100, 1000);

	private static final TagKey<DamageType> CHILLS = TagKey.create(Registries.DAMAGE_TYPE, id("chills"));

	private static @Nullable MobEffect chill;
	private static @Nullable MobEffect frozen;

	private float meter;
	/** The level of the effect that shows the meter, or 0 without one. */
	private int level;
	private boolean wasFrozen;
	/** Parts of an action that a slowed entity has saved up. It acts when they make a whole one. */
	private double saved;
	private boolean acts = true;
	private boolean evenTick;

	/** Implemented by every living entity. */
	public interface Target {
		Frost damagetypes$frost();
	}

	/** The effect that shows the meter. Not before mods are loaded. */
	public static Holder<MobEffect> chillEffect() {
		return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(chill);
	}

	/** Stops everything. Not before mods are loaded. */
	public static Holder<MobEffect> frozenEffect() {
		return BuiltInRegistries.MOB_EFFECT.wrapAsHolder(frozen);
	}

	/**
	 * The attribute for how much more an attacker's frost hits chill, in percent. 100 doubles it. For weapons, enchantments
	 * and the like.
	 */
	public static Holder<Attribute> chillStrength() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(CHILL_STRENGTH);
	}

	/**
	 * The attribute for how fast an entity acts, from 0 to 1: how often mobs think, and so attack, shoot and cast, and how
	 * fast anyone eats or draws a bow. Players also have vanilla's attack speed.
	 */
	public static Holder<Attribute> actionSpeed() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(ACTION_SPEED);
	}

	/** Works on clients too. */
	public static boolean isFrozen(LivingEntity entity) {
		return speed(entity) <= 0;
	}

	/** For the mixins: false in the ticks that a slowed entity skips. */
	public static boolean actsThisTick(LivingEntity entity) {
		return of(entity).acts;
	}

	/** How full the target's chill meter is, from 0 to 100. Only known to the server. */
	public static float meter(LivingEntity target) {
		return of(target).meter;
	}

	/** Adds to the chill meter, and freezes the target if that fills it. Does nothing to a frozen target. */
	public static void addChill(LivingEntity target, float amount) {
		if (!isFrozen(target)) {
			Frost frost = of(target);
			frost.fill(target, frost.meter + amount);
		}
	}

	/**
	 * Fills the chill meter up to an amount from 0 to 100, unless it is fuller already. For areas on the ground, which can do
	 * this every tick without building up to a freeze.
	 */
	public static void keepChilled(LivingEntity target, float amount) {
		if (!isFrozen(target)) {
			Frost frost = of(target);
			frost.fill(target, Math.max(frost.meter, Math.min(amount, FULL - 1)));
		}
	}

	/** Freezes the target, however full its meter is. Returns whether it did. */
	public static boolean freeze(LivingEntity target) {
		if (isFrozen(target) || !target.addEffect(new MobEffectInstance(frozenEffect(), FREEZE_TICKS))) {
			return false;
		}
		of(target).fill(target, 0);
		return true;
	}

	/** For the mixin: called after something hurt the entity. */
	public static void onHurt(LivingEntity entity, DamageSource source, float healthLost) {
		if (healthLost <= 0 || !entity.isAlive() || !source.is(CHILLS)) {
			return;
		}
		double strength = source.getEntity() instanceof LivingEntity attacker
				? 1 + attacker.getAttributeValue(chillStrength()) / 100 : 1;
		addChill(entity, (float) (healthLost / entity.getMaxHealth() * 100 * CHILL_PER_PERCENT * strength));
	}

	/** For the mixin: called every tick, on servers and clients. */
	public void tickActions(LivingEntity entity) {
		// Two ticks at a time, because mobs do some of their thinking only in even ticks. At half speed, a mob could otherwise
		// miss all of those.
		evenTick = !evenTick;
		if (!evenTick) {
			return;
		}
		saved += speed(entity);
		acts = saved >= 0.999;
		if (acts) {
			saved = Math.max(saved - 1, 0);
		}
	}

	/** For the mixin: called every tick. */
	public void tick(LivingEntity entity, ServerLevel world) {
		boolean isFrozen = isFrozen(entity);
		if (isFrozen && !wasFrozen) {
			entity.stopUsingItem();
			entity.stopFallFlying();
			if (entity instanceof Player) {
				// Its client would go on steering.
				entity.stopRiding();
			}
			Icicle.surround(world, entity, () -> isFrozen(entity));
		} else if (!isFrozen && wasFrozen) {
			entity.setTicksFrozen(0);
		}
		if (isFrozen) {
			// The frost at the edges of the screen, as in powder snow, but short of the cold that hurts.
			entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), entity.getTicksRequiredToFreeze() - 1));
		}
		wasFrozen = isFrozen;

		// The effect can change without the meter: milk, commands, or a player who comes back.
		MobEffectInstance shown = entity.getEffect(chillEffect());
		int shownLevel = shown == null ? 0 : Math.min(shown.getAmplifier() + 1, LEVELS);
		if (shownLevel != level) {
			level = shownLevel;
			meter = Math.min(level * FULL / LEVELS, FULL - 1);
		}
		if (meter > 0) {
			fill(entity, Math.max(meter - DRAIN_PER_SECOND / 20, 0));
		}
	}

	private void fill(LivingEntity entity, float amount) {
		if (amount >= FULL && freeze(entity)) {
			return;
		}
		// Something that can't be frozen gets as cold as possible.
		meter = Math.min(amount, FULL);
		int newLevel = Mth.ceil(meter / FULL * LEVELS);
		if (newLevel == level) {
			return;
		}
		if (newLevel == 0) {
			entity.removeEffect(chillEffect());
		} else {
			// Not addEffect, which wouldn't lower the level. A little too long, because the meter ends it.
			entity.forceAddEffect(new MobEffectInstance(chillEffect(), Mth.ceil(meter / DRAIN_PER_SECOND * 20) + 10,
					newLevel - 1), null);
		}
		level = entity.hasEffect(chillEffect()) ? newLevel : 0;
	}

	/** For the entrypoints: registers the effects. After the attributes. */
	public static void registerEffects(BiConsumer<Identifier, MobEffect> registry) {
		chill = slowing(0x9BD8F0, "chill", -SLOW_PER_LEVEL)
				.addAttributeModifier(Attributes.ATTACK_SPEED, id("chill"), -SLOW_PER_LEVEL,
						AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		frozen = slowing(0x5AA9E6, "frozen", -1)
				.addAttributeModifier(Attributes.JUMP_STRENGTH, id("frozen"), -1,
						AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		registry.accept(id("chill"), chill);
		registry.accept(id("frozen"), frozen);
	}

	private static MobEffect slowing(int color, String name, float amount) {
		MobEffect effect = new MobEffect(MobEffectCategory.HARMFUL, color, ParticleTypes.SNOWFLAKE) {
		};
		return effect
				.addAttributeModifier(actionSpeed(), id(name), amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
				.addAttributeModifier(Attributes.MOVEMENT_SPEED, id(name), amount,
						AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
				.addAttributeModifier(Attributes.FLYING_SPEED, id(name), amount,
						AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static double speed(LivingEntity entity) {
		return entity.getAttributes().hasAttribute(actionSpeed()) ? entity.getAttributeValue(actionSpeed()) : 1;
	}

	private static Frost of(LivingEntity entity) {
		return ((Target) entity).damagetypes$frost();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path);
	}
}
