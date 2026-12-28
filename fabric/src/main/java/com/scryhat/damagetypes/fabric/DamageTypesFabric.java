package com.scryhat.damagetypes.fabric;

import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.Lightning;
import com.scryhat.damagetypes.ModAttributes;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Fabric entrypoint. */
public final class DamageTypesFabric implements ModInitializer {
	private static boolean registered;

	@Override
	public void onInitialize() {
		registerAttributes();
		Lightning.registerGameRules();
		Lightning.registerEffects((id, effect) -> Registry.register(BuiltInRegistries.MOB_EFFECT, id, effect));
		Frost.registerEffects((id, effect) -> Registry.register(BuiltInRegistries.MOB_EFFECT, id, effect));
	}

	/** Safe to call again: a mod that loads before this one can need the attributes first, for its own mobs. */
	public static void registerAttributes() {
		if (!registered) {
			registered = true;
			ModAttributes.register((id, attribute) -> Registry.register(BuiltInRegistries.ATTRIBUTE, id, attribute));
		}
	}
}
