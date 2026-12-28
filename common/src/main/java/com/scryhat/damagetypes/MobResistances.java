package com.scryhat.damagetypes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.monster.Witch;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server owner's settings for how much whole species resist, from {@code config/damagetypes/mob_resistances.json}. What
 * is set there replaces what the species has otherwise: vanilla's rules, such as a Blaze's immunity to fire, and this mod's
 * entity type tags. Attributes, such as from armor, still apply on top.
 *
 * <p>Next to it, {@code default_mob_resistances.json} lists what mobs have without any settings, other mods' included.
 */
public final class MobResistances {
	static final String POISON_DURATION = "poison_duration";
	static final String POISON_SPEED = "poison_speed";
	/** What a Witch takes off magic damage in vanilla, in percent. */
	private static final double WITCH = 85;

	private static final Logger LOGGER = LoggerFactory.getLogger("Damage Types");
	private static final String HELP = """
			// How much each mob resists each type of damage, in percent:
			//   100 is immune, 50 takes half, 0 is normal, -100 takes double. The lowest is -400.
			//
			// Types: physical, fire, frost, lightning, arcane, spirit.
			// Poison has two: poison_duration (100 can't be poisoned, 50 is poisoned for half as long)
			// and poison_speed (50 is hurt half as often, 100 never).
			//
			// Name mobs by their id, other mods' too, or a group of them by a tag with # in front:
			//
			//   "minecraft:cow": { "fire": 50, "frost": -100 },
			//   "#minecraft:undead": { "poison_duration": 0 }
			//
			// A mob's own entry wins over its groups, and later groups over earlier ones. What you don't set stays
			// as it is. See default_mob_resistances.json for what mobs have by default. Copy lines from there to
			// change them here.
			//
			// Changes apply when the server starts, or with /reload.
			""";

	private static volatile Map<EntityType<?>, Map<String, Double>> settings = Map.of();

	private MobResistances() {
	}

	/**
	 * For the entrypoints: reads the settings, and writes the file with the defaults. Whenever a server has started or
	 * reloaded its data packs, because both can change tags.
	 */
	public static void load(MinecraftServer server, Path configFolder) {
		Path folder = configFolder.resolve(DamageKind.MOD_ID);
		Path file = folder.resolve("mob_resistances.json");
		// The defaults are what mobs have without settings.
		settings = Map.of();
		try {
			Files.createDirectories(folder);
			Files.writeString(folder.resolve("default_mob_resistances.json"), describe(defaults(server.overworld())));
			if (Files.notExists(file)) {
				Files.writeString(file, HELP + "{\n}\n");
			}
		} catch (IOException e) {
			LOGGER.error("Can't write to {}", folder, e);
		}
		try {
			settings = Files.exists(file) ? parse(Files.readString(file)) : Map.of();
		} catch (IOException | JsonParseException | IllegalStateException e) {
			LOGGER.error("Can't read {}, so mobs have their default resistances", file, e);
		}
	}

	/** What is set for a species, in percent, or null to leave it as it is. */
	public static @Nullable Double get(EntityType<?> type, DamageKind kind) {
		return get(type, kind.id());
	}

	static @Nullable Double get(EntityType<?> type, String key) {
		Map<EntityType<?>, Map<String, Double>> current = settings;
		return current.isEmpty() ? null : current.getOrDefault(type, Map.of()).get(key);
	}

	private static Map<EntityType<?>, Map<String, Double>> parse(String json) {
		Map<EntityType<?>, Map<String, Double>> groups = new HashMap<>();
		Map<EntityType<?>, Map<String, Double>> single = new HashMap<>();
		// Lenient, so comments are fine.
		for (Map.Entry<String, JsonElement> entry : JsonParser.parseString(json).getAsJsonObject().entrySet()) {
			String name = entry.getKey();
			boolean isGroup = name.startsWith("#");
			List<EntityType<?>> types = types(name);
			if (types.isEmpty()) {
				LOGGER.warn("Ignoring the resistances of {}: there is no such mob{}", name, isGroup ? " tag" : "");
				continue;
			}
			if (!entry.getValue().isJsonObject()) {
				LOGGER.warn("Ignoring the resistances of {}: expected something like {\"fire\": 50}", name);
				continue;
			}
			Map<String, Double> values = values(name, entry.getValue().getAsJsonObject());
			types.forEach(type -> (isGroup ? groups : single).computeIfAbsent(type, t -> new HashMap<>()).putAll(values));
		}
		single.forEach((type, values) -> groups.computeIfAbsent(type, t -> new HashMap<>()).putAll(values));
		return groups;
	}

	private static List<EntityType<?>> types(String name) {
		Identifier id = Identifier.tryParse(name.startsWith("#") ? name.substring(1) : name);
		if (id == null) {
			return List.of();
		}
		if (!name.startsWith("#")) {
			return BuiltInRegistries.ENTITY_TYPE.getOptional(id).<List<EntityType<?>>>map(List::of).orElse(List.of());
		}
		List<EntityType<?>> types = new ArrayList<>();
		for (Holder<EntityType<?>> type : BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(TagKey.create(Registries.ENTITY_TYPE, id))) {
			types.add(type.value());
		}
		return types;
	}

	private static Map<String, Double> values(String name, JsonObject json) {
		Map<String, Double> values = new HashMap<>();
		json.entrySet().forEach(entry -> {
			String key = entry.getKey();
			JsonElement value = entry.getValue();
			if (!keys().contains(key)) {
				LOGGER.warn("Ignoring \"{}\" of {}: the types are {}", key, name, String.join(", ", keys()));
			} else if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
					|| !Double.isFinite(value.getAsDouble())) {
				LOGGER.warn("Ignoring \"{}\" of {}: {} is not a number", key, name, value);
			} else {
				values.put(key, Math.clamp(value.getAsDouble(), Resistances.WEAKEST, Resistances.IMMUNE));
			}
		});
		return values;
	}

	private static List<String> keys() {
		List<String> keys = new ArrayList<>();
		for (DamageKind kind : DamageKind.values()) {
			if (kind.isResistible()) {
				keys.add(kind.id());
			}
		}
		keys.add(POISON_DURATION);
		keys.add(POISON_SPEED);
		return keys;
	}

	/** What species have without settings, if anything. */
	private static Map<String, Map<String, Double>> defaults(ServerLevel level) {
		Map<String, Map<String, Double>> defaults = new TreeMap<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (!DefaultAttributes.hasSupplier(type)) {
				continue;
			}
			Map<String, Double> values = new LinkedHashMap<>();
			// Some rules are in a mob's code, so ask one that is never added to the world.
			LivingEntity mob = example(type, level);
			for (DamageKind kind : DamageKind.values()) {
				double resistance = kind.isResistible() ? 100 - 100 * Resistances.speciesMultiplier(type, kind) : 0;
				if (kind == DamageKind.FIRE && (mob == null ? type.fireImmune() : mob.fireImmune())) {
					resistance = Resistances.IMMUNE;
				} else if (kind == DamageKind.ARCANE && mob instanceof Witch) {
					resistance = 100 - (100 - resistance) * (100 - WITCH) / 100;
				}
				if (resistance != 0) {
					values.put(kind.id(), resistance);
				}
			}
			if (mob != null && !mob.canBeAffected(new MobEffectInstance(MobEffects.POISON))) {
				values.put(POISON_DURATION, Resistances.IMMUNE);
			}
			if (!values.isEmpty()) {
				defaults.put(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), values);
			}
		}
		return defaults;
	}

	private static @Nullable LivingEntity example(EntityType<?> type, ServerLevel level) {
		try {
			Entity entity = type.create(level, EntitySpawnReason.LOAD);
			return entity instanceof LivingEntity living ? living : null;
		} catch (RuntimeException e) {
			// Another mod's mob that can't be made like this.
			LOGGER.debug("Can't look up the resistances of {}", type, e);
			return null;
		}
	}

	private static String describe(Map<String, Map<String, Double>> resistances) {
		return "// What mobs resist without any settings. This file is only for reference: it is written again each time the\n"
				+ "// server starts. Copy lines to mob_resistances.json to change them. Everything not listed is 0.\n"
				+ resistances.entrySet().stream().map(mob -> "\t\"" + mob.getKey() + "\": " + mob.getValue().entrySet().stream()
						.map(value -> "\"" + value.getKey() + "\": " + Math.round(value.getValue()))
						.collect(Collectors.joining(", ", "{ ", " }")))
				.collect(Collectors.joining(",\n", "{\n", "\n}\n"));
	}
}
