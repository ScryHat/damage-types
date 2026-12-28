package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.scryhat.damagetypes.Burning;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.HitWindows;
import com.scryhat.damagetypes.Resistances;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies {@link Resistances}, {@link HitWindows} and {@link Burning}. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin implements Burning.Holder, HitWindows.LastHurt {
	@Shadow
	protected float lastHurt;

	@Unique
	private final Burning damagetypes$burning = new Burning();

	@Unique
	private final HitWindows damagetypes$hitWindows = new HitWindows();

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

	@WrapMethod(method = "hurtServer")
	private boolean damagetypes$ownWindow(ServerLevel level, DamageSource source, float damage,
			Operation<Boolean> hurt) {
		return damagetypes$hitWindows.hurt((LivingEntity) (Object) this, source,
				() -> hurt.call(level, source, damage));
	}

	@Inject(method = "baseTick", at = @At("HEAD"))
	private void damagetypes$burn(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level() instanceof ServerLevel level) {
			damagetypes$burning.tick(level, self);
		}
	}

	@Inject(method = "igniteForTicks", at = @At("HEAD"))
	private void damagetypes$refreshBurn(int ticks, CallbackInfo ci) {
		Burning.onVanillaIgnite((LivingEntity) (Object) this, ticks);
	}

	@Override
	public Burning damagetypes$burning() {
		return damagetypes$burning;
	}

	@Override
	public float damagetypes$getLastHurt() {
		return lastHurt;
	}

	@Override
	public void damagetypes$setLastHurt(float damage) {
		lastHurt = damage;
	}
}
