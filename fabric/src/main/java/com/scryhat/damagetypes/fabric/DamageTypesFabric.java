package com.scryhat.damagetypes.fabric;

import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.Lightning;
import com.scryhat.damagetypes.MobResistances;
import com.scryhat.damagetypes.ModAttributes;
import com.scryhat.damagetypes.ModGameRules;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

/** Fabric entrypoint. */
public final class DamageTypesFabric implements ModInitializer {
	private static boolean registered;

	@Override
	public void onInitialize() {
		registerAttributes();
		ModGameRules.register();
		Lightning.registerEffects((id, effect) -> Registry.register(BuiltInRegistries.MOB_EFFECT, id, effect));
		Frost.registerEffects((id, effect) -> Registry.register(BuiltInRegistries.MOB_EFFECT, id, effect));
		ServerLifecycleEvents.SERVER_STARTED.register(DamageTypesFabric::loadSettings);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> loadSettings(server));
	}

	private static void loadSettings(MinecraftServer server) {
		MobResistances.load(server, FabricLoader.getInstance().getConfigDir());
	}

	/** Safe to call again: a mod that loads before this one can need the attributes first, for its own mobs. */
	public static void registerAttributes() {
		if (!registered) {
			registered = true;
			ModAttributes.register((id, attribute) -> Registry.register(BuiltInRegistries.ATTRIBUTE, id, attribute));
		}
	}
}
