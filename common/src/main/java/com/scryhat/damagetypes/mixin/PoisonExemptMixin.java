package com.scryhat.damagetypes.mixin;

import com.scryhat.damagetypes.Poison;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.monster.spider.Spider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Before 26.4, these can't be poisoned because of their own code. From 26.4, all of that is in {@link LivingEntity}. */
@Mixin({Spider.class, AbstractNautilus.class})
abstract class PoisonExemptMixin {
	@Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true, require = 0)
	private void damagetypes$poison(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
		Boolean canBePoisoned = Poison.canBePoisoned((LivingEntity) (Object) this, effect);
		if (canBePoisoned != null) {
			cir.setReturnValue(canBePoisoned);
		}
	}
}
