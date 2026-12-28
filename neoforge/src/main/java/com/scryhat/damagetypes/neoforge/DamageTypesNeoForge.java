package com.scryhat.damagetypes.neoforge;

import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.Lightning;
import com.scryhat.damagetypes.MobResistances;
import com.scryhat.damagetypes.ModAttributes;
import com.scryhat.damagetypes.ModGameRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** NeoForge entrypoint. */
@Mod(DamageKind.MOD_ID)
public final class DamageTypesNeoForge {
	public DamageTypesNeoForge(IEventBus modBus) {
		modBus.addListener((RegisterEvent event) -> event.register(Registries.ATTRIBUTE,
				helper -> ModAttributes.register(helper::register)));
		modBus.addListener((RegisterEvent event) -> event.register(Registries.MOB_EFFECT, helper -> {
			Frost.registerEffects(helper::register);
			Lightning.registerEffects(helper::register);
		}));
		modBus.addListener((RegisterEvent event) -> event.register(Registries.GAME_RULE,
				helper -> ModGameRules.register()));
		// Gives every living entity this mod's attributes, other mods' included.
		modBus.addListener((EntityAttributeModificationEvent event) -> event.getTypes().forEach(type ->
				ModAttributes.all().forEach(attribute -> event.add(type, attribute))));
		NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> loadSettings(event.getServer()));
		NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
			// Also for each player who joins, but then with the player.
			if (event.getPlayer() == null) {
				loadSettings(event.getPlayerList().getServer());
			}
		});
	}

	private static void loadSettings(MinecraftServer server) {
		MobResistances.load(server, FMLPaths.CONFIGDIR.get());
	}
}
