package com.scryhat.damagetypes.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayInvoker {
	@Invoker("setTransformation")
	void damagetypes$setTransformation(Transformation transformation);

	@Invoker("setPosRotInterpolationDuration")
	void damagetypes$setMoveDuration(int ticks);

	@Invoker("setTransformationInterpolationDuration")
	void damagetypes$setInterpolationDuration(int ticks);

	@Invoker("setTransformationInterpolationDelay")
	void damagetypes$setInterpolationDelay(int ticks);
}
