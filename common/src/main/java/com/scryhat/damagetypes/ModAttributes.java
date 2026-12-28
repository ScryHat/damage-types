package com.scryhat.damagetypes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;

/** For the entrypoints: the attributes this mod gives to every living entity. */
public final class ModAttributes {
	private static final Map<String, Attribute> ATTRIBUTES = new LinkedHashMap<>();

	static {
		Resistances.attributes().forEach((kind, attribute) -> ATTRIBUTES.put(kind.id() + "_resistance", attribute));
		ATTRIBUTES.put("poison_duration_resistance", Poison.DURATION_RESISTANCE);
		ATTRIBUTES.put("poison_speed_resistance", Poison.SPEED_RESISTANCE);
		ATTRIBUTES.put("frozen", Frost.FROZEN);
		ATTRIBUTES.put("chill_strength", Frost.CHILL_STRENGTH);
	}

	private ModAttributes() {
	}

	public static void register(BiConsumer<Identifier, Attribute> registry) {
		ATTRIBUTES.forEach((name, attribute) ->
				registry.accept(Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, name), attribute));
	}

	/** Once they are registered. */
	public static List<Holder<Attribute>> all() {
		return ATTRIBUTES.values().stream().map(BuiltInRegistries.ATTRIBUTE::wrapAsHolder).toList();
	}
}
