package com.scryhat.damagetypes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.scryhat.damagetypes.Burning;
import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.HitWindows;
import com.scryhat.damagetypes.Lightning;
import com.scryhat.damagetypes.Poison;
import com.scryhat.damagetypes.Resistances;
import com.scryhat.damagetypes.Spirit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies {@link Resistances}, {@link HitWindows}, {@link Burning}, {@link Poison}, {@link Frost}, {@link Lightning} and
 * {@link Spirit}.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin implements Burning.Holder, HitWindows.LastHurt, Poison.Victim, Frost.Target,
		Lightning.Target, Spirit.Attacker {
	@Shadow
	protected float lastHurt;

	@Unique
	private final Burning damagetypes$burning = new Burning();

	@Unique
	private final HitWindows damagetypes$hitWindows = new HitWindows();

	@Unique
	private final Frost damagetypes$frost = new Frost();

	@Unique
	private final Lightning damagetypes$lightning = new Lightning();

	@Unique
	private final Poison damagetypes$poison = new Poison();

	@Unique
	private final Spirit damagetypes$spirit = new Spirit();

	/** Immune entities don't flinch, like Blazes in fire. */
	@Inject(method = "isInvulnerableTo", at = @At("HEAD"), cancellable = true)
	private void damagetypes$immune(ServerLevel level, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
		if (Resistances.multiplier((LivingEntity) (Object) this, source) <= 0) {
			cir.setReturnValue(true);
		}
	}

	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float damagetypes$resist(float damage, ServerLevel level, DamageSource source) {
		return damage * Resistances.multiplier((LivingEntity) (Object) this, source);
	}

	@WrapMethod(method = "hurtServer")
	private boolean damagetypes$hurt(ServerLevel level, DamageSource source, float damage,
			Operation<Boolean> hurt) {
		LivingEntity self = (LivingEntity) (Object) this;
		float before = self.getHealth();
		boolean wasHurt = Lightning.onHurt(level, self, source, damage, (from, dealt) -> {
			float limited = Spirit.limit(self, from, dealt);
			return (limited > 0 || dealt <= 0)
					&& damagetypes$hitWindows.hurt(self, from, () -> hurt.call(level, from, limited));
		});
		float lost = before - self.getHealth();
		Frost.onHurt(self, source, lost);
		Spirit.onHurt(self, source, lost);
		return wasHurt;
	}

	@Inject(method = "baseTick", at = @At("HEAD"))
	private void damagetypes$tick(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		damagetypes$frost.tickActions(self);
		if (self.level() instanceof ServerLevel level) {
			damagetypes$frost.tick(self, level);
			damagetypes$burning.tick(level, self);
			damagetypes$poison.forget(self);
		}
	}

	@Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
	private void damagetypes$poison(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
		Boolean canBePoisoned = Poison.canBePoisoned((LivingEntity) (Object) this, effect);
		if (canBePoisoned != null) {
			cir.setReturnValue(canBePoisoned);
		}
	}

	/** Neither moves by itself nor thinks. For players, that is on their own client. */
	@Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozen(CallbackInfoReturnable<Boolean> cir) {
		if (Frost.isFrozen((LivingEntity) (Object) this)) {
			cir.setReturnValue(true);
		}
	}

	/** Eating, drawing a bow and the like take longer. */
	@Inject(method = "updatingUsingItem", at = @At("HEAD"), cancellable = true)
	private void damagetypes$slowItemUse(CallbackInfo ci) {
		if (!Frost.actsThisTick((LivingEntity) (Object) this)) {
			ci.cancel();
		}
	}

	@WrapMethod(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z")
	private boolean damagetypes$addPoison(MobEffectInstance effect, @Nullable Entity source, Operation<Boolean> add) {
		return Poison.add((LivingEntity) (Object) this, effect, source, dose -> add.call(dose, source));
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void damagetypes$save(ValueOutput output, CallbackInfo ci) {
		damagetypes$poison.save(output);
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void damagetypes$load(ValueInput input, CallbackInfo ci) {
		damagetypes$poison.load(input);
	}

	@Override
	public Frost damagetypes$frost() {
		return damagetypes$frost;
	}

	@Override
	public Lightning damagetypes$lightning() {
		return damagetypes$lightning;
	}

	@Override
	public Poison damagetypes$poison() {
		return damagetypes$poison;
	}

	@Override
	public Spirit damagetypes$spirit() {
		return damagetypes$spirit;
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
