package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.scryhat.damagetypes.Burning;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;

/** Sunlight isn't an attack: see {@link Burning}. */
@Mixin(Mob.class)
abstract class MobMixin {
	@WrapMethod(method = "burnUndead")
	private void damagetypes$sunlight(Operation<Void> burn) {
		Burning.bySurroundings((Mob) (Object) this, burn::call);
	}
}
