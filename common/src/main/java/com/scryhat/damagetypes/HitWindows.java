package com.scryhat.damagetypes;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * For half a second after a hit, Minecraft ignores others, except for what they deal above it. Damage types in the tag
 * {@code damagetypes:own_cooldown}, such as all of this mod's, have that half second to themselves, for each attacker:
 * they aren't swallowed by a sword hit, by another kind of damage or by another attacker, and don't swallow those. Damage
 * nobody caused has one for each damage type.
 *
 * <p>Works by giving the entity the state of the right window while it is hurt.
 */
public final class HitWindows {
	private static final TagKey<DamageType> OWN_COOLDOWN = TagKey.create(Registries.DAMAGE_TYPE,
			Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, "own_cooldown"));

	private final Map<Key, Window> windows = new HashMap<>();

	/** The part of an entity that remembers the last hit. The time left is in {@link Versioned}. */
	public interface LastHurt {
		float damagetypes$getLastHurt();

		void damagetypes$setLastHurt(float damage);
	}

	private record Key(Holder<DamageType> type, @Nullable Entity attacker) {
	}

	private record Window(long end, float lastHurt) {
	}

	/** For the mixin: runs {@code hurt} with the window for this damage. */
	public boolean hurt(LivingEntity entity, DamageSource source, BooleanSupplier hurt) {
		if (!source.is(OWN_COOLDOWN)) {
			return hurt.getAsBoolean();
		}
		long now = entity.level().getGameTime();
		windows.values().removeIf(window -> window.end <= now);
		Key key = new Key(source.typeHolder(), source.getEntity());
		Window window = windows.get(key);

		LastHurt last = (LastHurt) entity;
		int sharedCooldown = Versioned.cooldown(entity);
		float sharedLastHurt = last.damagetypes$getLastHurt();
		Versioned.setCooldown(entity, window == null ? 0 : (int) (window.end - now));
		last.damagetypes$setLastHurt(window == null ? 0 : window.lastHurt);
		try {
			return hurt.getAsBoolean();
		} finally {
			if (Versioned.cooldown(entity) > 0) {
				windows.put(key, new Window(now + Versioned.cooldown(entity), last.damagetypes$getLastHurt()));
			}
			Versioned.setCooldown(entity, sharedCooldown);
			last.damagetypes$setLastHurt(sharedLastHurt);
		}
	}
}
