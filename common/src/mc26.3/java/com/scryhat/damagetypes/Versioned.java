package com.scryhat.damagetypes;

import net.minecraft.world.entity.LivingEntity;

/** What differs between Minecraft versions. */
public final class Versioned {
	private Versioned() {
	}

	/** Ticks left of the time after a hit in which others are ignored, which is while it is above 10. */
	public static int cooldown(LivingEntity entity) {
		return entity.damageCooldownTime;
	}

	public static void setCooldown(LivingEntity entity, int ticks) {
		entity.damageCooldownTime = ticks;
	}
}
