package com.scryhat.damagetypes;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * Burns stronger than Minecraft's, which always deals 1 damage a second. A target has one burn. Whenever it is set on
 * fire again, by anything, it keeps the highest damage and the longest time left of the two. So 20 a second with 4
 * seconds left, hit by 1 a second for 6 seconds, burns on at 20 a second for 6 seconds. Minecraft's own fire counts as 1
 * a second, so Fire Aspect and standing in fire or lava keep a stronger burn going too.
 *
 * <p>To the player it is ordinary fire: same flames, water puts it out, and Fire Protection, Fire Resistance and
 * fire-immune mobs work as usual. Its damage is {@link DamageKind#FIRE}, once a second, and other hits can't swallow it.
 * The strength isn't saved: after a restart, what is left is ordinary fire.
 */
public final class Burning {
	/** What ordinary fire deals each second. */
	private static final float ORDINARY = 1;
	private static final int SECOND = 20;

	private static final ResourceKey<DamageType> BURN = damageType("burn");
	private static final ResourceKey<DamageType> BURN_ATTACK = damageType("burn_attack");

	/** Above {@link #ORDINARY} while there is a stronger burn, and otherwise 0. The time left is the entity's fire ticks. */
	private float damage;
	private int age;
	private @Nullable Entity attacker;

	/** Implemented by every living entity. */
	public interface Holder {
		Burning damagetypes$burning();
	}

	/**
	 * Sets fire to the target. {@code attacker} gets the credit while this is the strongest burn, if there is one. Fire
	 * Protection shortens it, like any fire. Returns false if the target can't burn.
	 */
	public static boolean ignite(LivingEntity target, @Nullable Entity attacker, float damagePerSecond, float seconds) {
		if (!(target.level() instanceof ServerLevel) || target.fireImmune() || damagePerSecond <= 0 || seconds <= 0) {
			return false;
		}
		if (damagePerSecond > ORDINARY && damagePerSecond > damagePerSecond(target)) {
			Burning burning = of(target);
			if (!isStronger(target)) {
				burning.age = 0;
			}
			burning.damage = damagePerSecond;
			burning.attacker = attacker;
		}
		// Keeps the longest time.
		target.igniteForSeconds(seconds);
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
		return of(entity).damage > 0 && entity.getRemainingFireTicks() > 0;
	}

	/** For the mixin: called every tick. */
	public void tick(ServerLevel level, LivingEntity entity) {
		if (!isStronger(entity)) {
			// It burned out, or was put out.
			damage = 0;
			attacker = null;
			return;
		}
		if (++age % SECOND == 0) {
			entity.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
					.getOrThrow(attacker == null ? BURN : BURN_ATTACK), null, attacker), damage);
		}
	}

	private static Burning of(LivingEntity entity) {
		return ((Holder) entity).damagetypes$burning();
	}

	private static ResourceKey<DamageType> damageType(String path) {
		return ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path));
	}
}
