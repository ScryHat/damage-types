package com.scryhat.damagetypes;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

/**
 * Spirit damage only drains: it heals the attacker by a share of the health it takes, up to a limit each second, and can't
 * take more than the attacker can heal from. An attacker at full health deals none.
 *
 * <p>Damage types in the tag {@code damagetypes:drains} do this: this mod's spirit damage, but not vanilla's Wither effect.
 * Entity types in {@code damagetypes:cannot_drain} can't be drained, so they take none of it: undead, and things that aren't
 * alive. Spirit damage that no living thing caused has nobody to heal, and just hurts.
 */
public final class Spirit {
	private static final int LIMIT_TICKS = 20;

	static final Attribute DRAIN = attribute("spirit_drain", 20, 1000);
	static final Attribute DRAIN_LIMIT = attribute("spirit_drain_limit", 2, 1024);

	private static final TagKey<DamageType> DRAINS = TagKey.create(Registries.DAMAGE_TYPE, id("drains"));
	private static final TagKey<EntityType<?>> CANNOT_DRAIN = TagKey.create(Registries.ENTITY_TYPE, id("cannot_drain"));

	/** What this attacker has healed since {@link #limitStart}. */
	private float healed;
	private long limitStart;

	/** Implemented by every living entity. */
	public interface Attacker {
		Spirit damagetypes$spirit();
	}

	/** The attribute for how much of the health a target loses heals the attacker, in percent. */
	public static Holder<Attribute> drain() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(DRAIN);
	}

	/** The attribute for the most health an attacker can drain in a second, from all targets together. */
	public static Holder<Attribute> drainLimit() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(DRAIN_LIMIT);
	}

	/**
	 * For the mixin: how much of some damage an entity can be dealt. Protection and the like can still lower it, and with it
	 * what the attacker heals.
	 */
	public static float limit(LivingEntity entity, DamageSource source, float damage) {
		if (!source.is(DRAINS)) {
			return damage;
		}
		if (entity.is(CANNOT_DRAIN) || source.getEntity() == entity) {
			return 0;
		}
		if (!(source.getEntity() instanceof LivingEntity attacker)) {
			return damage;
		}
		double share = attacker.getAttributeValue(drain()) / 100;
		float canHeal = Math.min(attacker.getMaxHealth() - attacker.getHealth(),
				((Attacker) attacker).damagetypes$spirit().leftToDrain(attacker));
		DamageKind kind = DamageKind.of(source);
		float multiplier = kind == null ? 1 : Resistances.multiplier(entity, kind);
		if (share <= 0 || canHeal <= 0 || multiplier <= 0) {
			return 0;
		}
		return (float) Math.min(damage, canHeal / share / multiplier);
	}

	/** For the mixin: called after something hurt the entity. */
	public static void onHurt(LivingEntity entity, DamageSource source, float healthLost) {
		if (healthLost > 0 && source.is(DRAINS) && source.getEntity() instanceof LivingEntity attacker
				&& attacker.isAlive()) {
			((Attacker) attacker).damagetypes$spirit().heal(attacker,
					(float) (healthLost * attacker.getAttributeValue(drain()) / 100));
		}
	}

	private void heal(LivingEntity attacker, float amount) {
		float allowed = Math.min(amount, leftToDrain(attacker));
		if (allowed > 0) {
			float before = attacker.getHealth();
			attacker.heal(allowed);
			healed += attacker.getHealth() - before;
		}
	}

	private float leftToDrain(LivingEntity attacker) {
		long now = attacker.level().getGameTime();
		if (now - limitStart >= LIMIT_TICKS || now < limitStart) {
			limitStart = now;
			healed = 0;
		}
		return (float) attacker.getAttributeValue(drainLimit()) - healed;
	}

	private static Attribute attribute(String name, double defaultValue, double max) {
		return new RangedAttribute("attribute.name.damagetypes." + name, defaultValue, 0, max);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path);
	}
}
