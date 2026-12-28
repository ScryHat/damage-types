package com.scryhat.damagetypes.fabric.mixin;

import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Resistances;
import com.scryhat.damagetypes.fabric.DamageTypesFabric;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives every living entity the resistance attributes. NeoForge has an event for it. */
@Mixin(LivingEntity.class)
abstract class LivingAttributesMixin {
	@Inject(method = "createLivingAttributes", at = @At("RETURN"))
	private static void damagetypes$addResistances(CallbackInfoReturnable<AttributeSupplier.Builder> cir) {
		DamageTypesFabric.registerAttributes();
		for (DamageKind kind : DamageKind.values()) {
			cir.getReturnValue().add(Resistances.attribute(kind));
		}
	}
}
