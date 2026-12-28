package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Resistances;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The Poison effect deals {@link DamageKind#POISON}. In vanilla it deals the same magic damage as Harming potions, and
 * on NeoForge its own type. Poison never kills, so weakness to it can't take the last half heart either.
 */
@Mixin(targets = "net.minecraft.world.effect.PoisonMobEffect")
abstract class PoisonMobEffectMixin {
	@WrapOperation(method = "applyEffectTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private boolean damagetypes$poison(LivingEntity entity, ServerLevel level, DamageSource source, float damage,
			Operation<Boolean> hurt) {
		float multiplier = Resistances.multiplier(entity, DamageKind.POISON);
		if (multiplier > 1) {
			damage = Math.min(damage, (entity.getHealth() - 0.5F) / multiplier);
		}
		return hurt.call(entity, level, DamageKind.POISON.source(level), damage);
	}
}
