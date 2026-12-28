package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.scryhat.damagetypes.Burning;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;

/** Standing in fire isn't an attack: see {@link Burning}. */
@Mixin(BaseFireBlock.class)
abstract class BaseFireBlockMixin {
	@WrapMethod(method = "fireIgnite")
	private static void damagetypes$fire(Entity entity, Operation<Void> ignite) {
		Burning.bySurroundings(entity, () -> ignite.call(entity));
	}
}
