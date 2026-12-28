package com.scryhat.damagetypes.mixin;

import com.scryhat.damagetypes.Frost;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A slowed mob thinks less often, so everything it does takes longer: attacking, aiming, casting. */
@Mixin(Mob.class)
abstract class MobMixin {
	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void damagetypes$slowActions(CallbackInfo ci) {
		if (!Frost.actsThisTick((Mob) (Object) this)) {
			ci.cancel();
		}
	}
}
