package com.scryhat.damagetypes.fabric;

import com.scryhat.damagetypes.Resistances;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Fabric entrypoint. */
public final class DamageTypesFabric implements ModInitializer {
	private static boolean registered;

	@Override
	public void onInitialize() {
		registerAttributes();
	}

	/** Safe to call again: a mod that loads before this one can need the attributes first, for its own mobs. */
	public static void registerAttributes() {
		if (!registered) {
			registered = true;
			Resistances.register((id, attribute) -> Registry.register(BuiltInRegistries.ATTRIBUTE, id, attribute));
		}
	}
}
