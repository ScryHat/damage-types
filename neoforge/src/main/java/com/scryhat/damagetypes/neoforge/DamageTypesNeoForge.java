package com.scryhat.damagetypes.neoforge;

import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Resistances;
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
				helper -> Resistances.register(helper::register)));
		// Gives every living entity the resistance attributes, other mods' included.
		modBus.addListener((EntityAttributeModificationEvent event) -> event.getTypes().forEach(type -> {
			for (DamageKind kind : DamageKind.values()) {
				event.add(type, Resistances.attribute(kind));
			}
		}));
	}
}
