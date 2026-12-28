package com.scryhat.damagetypes;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.jspecify.annotations.Nullable;

/**
 * How Minecraft's Poison effect works with this mod. To poison something, give it that effect as usual.
 * <ul>
 * <li>It deals {@link DamageKind#CHAOS}, which nothing resists, and never kills. Other hits can't swallow its damage.
 * <li>Poisoning something again keeps the highest level and the longest time left of the two, like {@link Burning}.
 * <li>What resists poison resists the effect. There are two attributes, in percent, for items, effects and mobs:
 * {@code damagetypes:poison_duration_resistance} makes new poison shorter, and at 100 the entity can't be poisoned, which
 * also ends the poison it has. {@code damagetypes:poison_speed_resistance} makes it hurt less often: at 50 half as often,
 * and at 100 never. Below 0 they do the opposite.
 * <li>Entity types in the tag {@code damagetypes:immune_to/poison} can't be poisoned, like the ones that vanilla exempts.
 * {@link MobResistances The server owner's settings} replace both.
 * </ul>
 */
public final class Poison {
	static final Attribute DURATION_RESISTANCE = attribute("poison_duration_resistance");
	static final Attribute SPEED_RESISTANCE = attribute("poison_speed_resistance");

	private static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE,
			Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, "immune_to/poison"));

	/** Ticks between damage at level I, halved for each level above. As in vanilla. */
	private static final int INTERVAL = 25;

	/** Ticks towards the next damage. Doesn't follow the time left, as in vanilla, because poisoning again changes that. */
	private double progress;

	/** Implemented by every living entity. */
	public interface Victim {
		Poison damagetypes$poison();
	}

	/** Every living entity has it, at 0 by default. Not before mods are loaded. */
	public static Holder<Attribute> durationResistance() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(DURATION_RESISTANCE);
	}

	/** Every living entity has it, at 0 by default. Not before mods are loaded. */
	public static Holder<Attribute> speedResistance() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(SPEED_RESISTANCE);
	}

	/** Whether this mod makes the entity immune to poison. Vanilla has its own exemptions. */
	public static boolean isImmune(LivingEntity entity) {
		return setting(entity, MobResistances.POISON_DURATION) == null && entity.is(IMMUNE) || durationShare(entity) <= 0;
	}

	/** For the mixins: whether the entity can be given a poison effect, or null to leave that to vanilla. */
	public static @Nullable Boolean canBePoisoned(LivingEntity entity, MobEffectInstance effect) {
		if (!effect.is(MobEffects.POISON)) {
			return null;
		}
		if (isImmune(entity)) {
			return false;
		}
		return setting(entity, MobResistances.POISON_DURATION) == null ? null : true;
	}

	/** For the mixin: what an entity gets when it is given {@code added}. */
	public static MobEffectInstance onAdded(LivingEntity entity, MobEffectInstance added) {
		if (!added.is(MobEffects.POISON) || isImmune(entity)) {
			return added;
		}
		double share = durationShare(entity);
		int duration = added.mapDuration(ticks -> (int) Math.clamp(Math.round(ticks * share), 1, Integer.MAX_VALUE));
		int level = added.getAmplifier();
		MobEffectInstance current = entity.getEffect(MobEffects.POISON);
		if (current == null) {
			((Victim) entity).damagetypes$poison().progress = 0;
		} else {
			level = Math.max(level, current.getAmplifier());
			duration = added.isInfiniteDuration() || current.isInfiniteDuration()
					? MobEffectInstance.INFINITE_DURATION : Math.max(duration, current.getDuration());
		}
		return new MobEffectInstance(MobEffects.POISON, duration, level, added.isAmbient(), added.isVisible(),
				added.showIcon());
	}

	/** For the mixin: called every tick while the entity is poisoned. Returns false to end the poison. */
	public static boolean tick(ServerLevel level, LivingEntity entity, int amplifier) {
		if (isImmune(entity)) {
			return false;
		}
		Poison poison = ((Victim) entity).damagetypes$poison();
		int interval = Math.max(INTERVAL >> amplifier, 1);
		poison.progress += share(entity, speedResistance(), MobResistances.POISON_SPEED);
		if (poison.progress >= interval) {
			poison.progress = Math.min(poison.progress - interval, interval);
			if (entity.getHealth() > 1) {
				entity.hurtServer(level, DamageKind.poison(level), 1);
			}
		}
		return true;
	}

	private static double durationShare(LivingEntity entity) {
		return share(entity, durationResistance(), MobResistances.POISON_DURATION);
	}

	/** What a resistance and the setting for the species leave: 1 at 0 percent and 0 at 100. */
	private static double share(LivingEntity entity, Holder<Attribute> resistance, String key) {
		Double setting = setting(entity, key);
		double species = setting == null ? 1 : 1 - setting / 100;
		return entity.getAttributes().hasAttribute(resistance)
				? species * (1 - entity.getAttributeValue(resistance) / 100) : species;
	}

	private static @Nullable Double setting(LivingEntity entity, String key) {
		return MobResistances.get(entity.getType(), key);
	}

	private static Attribute attribute(String name) {
		return new RangedAttribute("attribute.name.damagetypes." + name, 0, -400, 100).setSyncable(true);
	}
}
