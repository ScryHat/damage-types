package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.scryhat.damagetypes.Frost;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A Creeper's fuse burns even if it can't move or think, so pause it separately. */
@Mixin(Creeper.class)
abstract class CreeperMixin {
	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/monster/Creeper;getSwellDir()I"))
	private int damagetypes$pauseFuse(int direction) {
		return Frost.isFrozen((Creeper) (Object) this) ? 0 : direction;
	}
}
