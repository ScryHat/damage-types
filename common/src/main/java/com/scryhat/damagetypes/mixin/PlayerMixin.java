package com.scryhat.damagetypes.mixin;

import com.scryhat.damagetypes.Frost;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Frozen players can't hit or use entities, and frozen Slimes and the like don't hurt players who touch them. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@Inject(method = "attack", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenAttack(Entity target, CallbackInfo ci) {
		if (Frost.isFrozen((Player) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenInteract(Entity target, InteractionHand hand, Vec3 location,
			CallbackInfoReturnable<InteractionResult> cir) {
		if (Frost.isFrozen((Player) (Object) this)) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}

	@Inject(method = "touch", at = @At("HEAD"), cancellable = true)
	private void damagetypes$touchFrozen(Entity entity, CallbackInfo ci) {
		if (entity instanceof LivingEntity living && Frost.isFrozen(living)) {
			ci.cancel();
		}
	}
}
