package com.scryhat.damagetypes.mixin;

import com.scryhat.damagetypes.Frost;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Frozen players can't use items or blocks, or break blocks, whatever their client says. */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
	@Shadow
	@Final
	protected ServerPlayer player;

	@Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			CallbackInfoReturnable<InteractionResult> cir) {
		if (Frost.isFrozen(player)) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}

	@Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenUseOn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		if (Frost.isFrozen(player)) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}

	@Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
	private void damagetypes$frozenBreak(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction direction,
			int maxY, int sequence, CallbackInfo ci) {
		if (action != ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK && Frost.isFrozen(player)) {
			ci.cancel();
		}
	}
}
