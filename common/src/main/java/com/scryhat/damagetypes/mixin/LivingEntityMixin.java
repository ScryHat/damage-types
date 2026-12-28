package com.scryhat.damagetypes.mixin;

import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Resistances;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies {@link Resistances} to all damage. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	/** Immune entities don't flinch, like Blazes in fire. */
	@Inject(method = "isInvulnerableTo", at = @At("HEAD"), cancellable = true)
	private void damagetypes$immune(ServerLevel level, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
		DamageKind kind = DamageKind.of(source);
		if (kind != null && Resistances.multiplier((LivingEntity) (Object) this, kind) <= 0) {
			cir.setReturnValue(true);
		}
	}

	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float damagetypes$resist(float damage, ServerLevel level, DamageSource source) {
		DamageKind kind = DamageKind.of(source);
		return kind == null ? damage : damage * Resistances.multiplier((LivingEntity) (Object) this, kind);
	}
}
