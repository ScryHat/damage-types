package com.scryhat.damagetypes.mixin;

import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRules.class)
public interface GameRulesInvoker {
	/** Registers a game rule. Making one without this takes different code in each Minecraft version. */
	@Invoker("registerBoolean")
	static GameRule<Boolean> damagetypes$registerBoolean(String id, GameRuleCategory category, boolean defaultValue) {
		throw new AssertionError();
	}
}
