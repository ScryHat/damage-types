package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.MobResistances;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Witch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A Witch's own resistance to magic gives way to {@link MobResistances the settings}. */
@Mixin(Witch.class)
abstract class WitchMixin {
	@ModifyExpressionValue(method = "getDamageAfterMagicAbsorb", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/damagesource/DamageSource;is(Lnet/minecraft/tags/TagKey;)Z"))
	private boolean damagetypes$resist(boolean resists, DamageSource source, float damage) {
		return resists && (DamageKind.of(source) != DamageKind.ARCANE
				|| MobResistances.get(((Witch) (Object) this).getType(), DamageKind.ARCANE) == null);
	}
}
