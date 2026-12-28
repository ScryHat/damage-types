package com.scryhat.damagetypes.mixin.client;

import com.scryhat.damagetypes.Frost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The server ignores what frozen players do. This keeps their own screen from showing it. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	public @Nullable LocalPlayer player;

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenAttack(CallbackInfoReturnable<Boolean> cir) {
		if (damagetypes$isFrozen()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = {"continueAttack", "startUseItem"}, at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenUse(CallbackInfo ci) {
		if (damagetypes$isFrozen()) {
			ci.cancel();
		}
	}

	@Unique
	private boolean damagetypes$isFrozen() {
		return player != null && Frost.isFrozen(player);
	}
}
