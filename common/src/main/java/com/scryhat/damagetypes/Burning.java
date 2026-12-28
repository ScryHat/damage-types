package com.scryhat.damagetypes;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jspecify.annotations.Nullable;

/**
 * Burns stronger than Minecraft's, which always deals 1 damage a second. A target has one burn, and the strongest wins:
 * <ul>
 * <li>A stronger burn replaces it, with its own damage and time.
 * <li>One that isn't stronger only refreshes it: the time left becomes at least its own. So 20 a second with 4 seconds
 * left, hit by 1 a second for 6 seconds, burns on at 20 a second for 6 seconds.
 * </ul>
 * Vanilla attacks that set fire, such as Fire Aspect, count as burns of 1 a second and refresh too. Standing in fire or
 * lava doesn't: that fire burns on by itself, and takes over when the burn ends.
 *
 * <p>To the player it is ordinary fire: same flames, water puts it out, and Fire Protection, Fire Resistance and
 * fire-immune mobs work as usual. Its damage is {@link DamageKind#FIRE}, once a second, and other hits can't swallow it.
 * It isn't saved: after a restart, what is left is ordinary fire.
 */
public final class Burning {
	/** Whether fire that isn't an attack (fire blocks, lava, lightning, sunlight) also refreshes burns. */
	private static final boolean SURROUNDINGS_REFRESH = false;

	/** What ordinary fire deals each second. */
	private static final float ORDINARY = 1;
	private static final int SECOND = 20;

	private static final ResourceKey<DamageType> BURN = damageType("burn");
	private static final ResourceKey<DamageType> BURN_ATTACK = damageType("burn_attack");

	/** Above {@link #ORDINARY} while there is a burn, and otherwise 0. */
	private float damage;
	private int ticksLeft;
	private int age;
	private @Nullable Entity attacker;
	private boolean fromSurroundings;

	/** Implemented by every living entity. */
	public interface Holder {
		Burning damagetypes$burning();
	}

	/**
	 * Sets fire to the target. {@code attacker} gets the credit for the damage, if there is one. Fire Protection shortens
	 * it, like any fire. Returns false if the target can't burn.
	 */
	public static boolean ignite(LivingEntity target, @Nullable Entity attacker, float damagePerSecond, float seconds) {
		int ticks = scaled(target, Mth.ceil(seconds * SECOND));
		if (!(target.level() instanceof ServerLevel) || target.fireImmune() || damagePerSecond <= 0 || ticks <= 0) {
			return false;
		}
		Burning burning = of(target);
		if (damagePerSecond > damagePerSecond(target) && damagePerSecond > ORDINARY) {
			if (!burning.isActive(target)) {
				burning.age = 0;
			}
			burning.damage = damagePerSecond;
			burning.attacker = attacker;
			burning.ticksLeft = ticks;
			target.setRemainingFireTicks(ticks);
		} else {
			burning.refresh(target, ticks);
			target.setRemainingFireTicks(Math.max(target.getRemainingFireTicks(), ticks));
		}
		target.clearFreeze();
		return true;
	}

	/** What burning deals to the entity each second, before resistances: 0 if it isn't on fire, and 1 for ordinary fire. */
	public static float damagePerSecond(LivingEntity entity) {
		if (entity.getRemainingFireTicks() <= 0) {
			return 0;
		}
		return isStronger(entity) ? of(entity).damage : ORDINARY;
	}

	/** Whether the entity has a burn stronger than ordinary fire. */
	public static boolean isStronger(LivingEntity entity) {
		return of(entity).isActive(entity);
	}

	/** For the mixins: vanilla sets the entity on fire. */
	public static void onVanillaIgnite(LivingEntity entity, int ticks) {
		Burning burning = of(entity);
		if (SURROUNDINGS_REFRESH || !burning.fromSurroundings) {
			burning.refresh(entity, scaled(entity, ticks));
		}
	}

	/** For the mixins: runs {@code ignite}, in which the entity is set on fire by its surroundings. */
	public static void bySurroundings(Entity entity, Runnable ignite) {
		if (!(entity instanceof LivingEntity living)) {
			ignite.run();
			return;
		}
		Burning burning = of(living);
		burning.fromSurroundings = true;
		try {
			ignite.run();
		} finally {
			burning.fromSurroundings = false;
		}
	}

	/** For the mixins: called every tick. */
	public void tick(ServerLevel level, LivingEntity entity) {
		if (!isActive(entity)) {
			damage = 0;
			attacker = null;
			return;
		}
		boolean hurts = ++age % SECOND == 0 && !entity.isInLava();
		float dealt = damage;
		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
				.getOrThrow(attacker == null ? BURN : BURN_ATTACK), null, attacker);
		ticksLeft--;
		// Last, because it can kill the entity, or set off something that ignites it again.
		if (hurts) {
			entity.hurtServer(level, source, dealt);
		}
	}

	/** Water and the like put out the fire, and with it the burn. */
	private boolean isActive(LivingEntity entity) {
		return damage > 0 && ticksLeft > 0 && entity.getRemainingFireTicks() > 0;
	}

	private void refresh(LivingEntity entity, int ticks) {
		if (isActive(entity)) {
			ticksLeft = Math.max(ticksLeft, ticks);
		}
	}

	private static int scaled(LivingEntity entity, int ticks) {
		return Mth.ceil(ticks * entity.getAttributeValue(Attributes.BURNING_TIME));
	}

	private static Burning of(LivingEntity entity) {
		return ((Holder) entity).damagetypes$burning();
	}

	private static ResourceKey<DamageType> damageType(String path) {
		return ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path));
	}
}
