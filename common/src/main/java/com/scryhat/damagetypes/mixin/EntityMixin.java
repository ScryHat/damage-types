package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.scryhat.damagetypes.Burning;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.MobResistances;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** How ordinary fire goes together with {@link Burning} and {@link MobResistances the settings}. */
@Mixin(Entity.class)
abstract class EntityMixin {
	/** A stronger burn deals the damage instead of ordinary fire. */
	@WrapWithCondition(method = "baseTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private boolean damagetypes$burnInstead(Entity entity, ServerLevel level, DamageSource source, float damage) {
		return !(entity instanceof LivingEntity living) || !Burning.isStronger(living);
	}

	/** Otherwise, mobs that vanilla makes immune to fire could never be hurt by it. */
	@Inject(method = "fireImmune", at = @At("HEAD"), cancellable = true)
	private void damagetypes$fireImmune(CallbackInfoReturnable<Boolean> cir) {
		Double setting = MobResistances.get(((Entity) (Object) this).getType(), DamageKind.FIRE);
		if (setting != null) {
			cir.setReturnValue(setting >= 100);
		}
	}
}
