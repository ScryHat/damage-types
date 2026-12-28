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
		ATTRIBUTES.put("action_speed", Frost.ACTION_SPEED);
		ATTRIBUTES.put("chill_strength", Frost.CHILL_STRENGTH);
		ATTRIBUTES.put("lightning_min_damage", Lightning.MIN_DAMAGE);
		ATTRIBUTES.put("lightning_max_damage", Lightning.MAX_DAMAGE);
		ATTRIBUTES.put("shock_strength", Lightning.SHOCK_STRENGTH);
		ATTRIBUTES.put("chain_chance", Lightning.CHAIN_CHANCE);
		ATTRIBUTES.put("chain_range", Lightning.CHAIN_RANGE);
		ATTRIBUTES.put("chain_jumps", Lightning.CHAIN_JUMPS);
		ATTRIBUTES.put("spirit_drain", Spirit.DRAIN);
		ATTRIBUTES.put("spirit_drain_limit", Spirit.DRAIN_LIMIT);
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
