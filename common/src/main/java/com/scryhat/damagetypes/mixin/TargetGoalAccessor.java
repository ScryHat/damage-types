package com.scryhat.damagetypes.mixin;

import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a mob attacks on sight. */
@Mixin(NearestAttackableTargetGoal.class)
public interface TargetGoalAccessor {
	@Accessor("targetType")
	Class<?> damagetypes$targetType();

	@Accessor("targetConditions")
	TargetingConditions damagetypes$conditions();
}
