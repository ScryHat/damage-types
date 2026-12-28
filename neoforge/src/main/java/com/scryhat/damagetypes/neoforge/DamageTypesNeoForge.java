package com.scryhat.damagetypes.neoforge;

import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.Lightning;
import com.scryhat.damagetypes.ModAttributes;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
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
				helper -> Lightning.registerGameRules()));
		// Gives every living entity this mod's attributes, other mods' included.
		modBus.addListener((EntityAttributeModificationEvent event) -> event.getTypes().forEach(type ->
				ModAttributes.all().forEach(attribute -> event.add(type, attribute))));
	}
}
