package com.scryhat.damagetypes.mixin;

import com.scryhat.damagetypes.Poison;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** {@link Poison} decides when the Poison effect hurts, and what it deals. */
@Mixin(targets = "net.minecraft.world.effect.PoisonMobEffect")
abstract class PoisonMobEffectMixin {
	@Inject(method = "shouldApplyEffectTickThisTick", at = @At("HEAD"), cancellable = true)
	private void damagetypes$everyTick(int tickCount, int amplifier, CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(true);
	}

	@Inject(method = "applyEffectTick", at = @At("HEAD"), cancellable = true)
	private void damagetypes$tick(ServerLevel level, LivingEntity entity, int amplifier,
			CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(Poison.tick(level, entity, amplifier));
	}
}
