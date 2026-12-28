package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.scryhat.damagetypes.Burning;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** How ordinary fire goes together with {@link Burning}. */
@Mixin(Entity.class)
abstract class EntityMixin {
	/** A stronger burn deals the damage instead of ordinary fire. */
	@WrapWithCondition(method = "baseTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private boolean damagetypes$burnInstead(Entity entity, ServerLevel level, DamageSource source, float damage) {
		return !(entity instanceof LivingEntity living) || !Burning.isStronger(living);
	}
}
