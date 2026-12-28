package com.scryhat.damagetypes;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

/**
 * How much of each {@link DamageKind} an entity takes. That comes from two things, which are multiplied:
 * <ul>
 * <li>An attribute for each kind, {@code damagetypes:<kind>_resistance}, in percent: 25 takes a quarter off, 100 is
 * immune, and -100 doubles the damage. For items, effects and single entities.
 * <li>Entity type tags for whole species: {@code damagetypes:weak_to/<kind>} (takes double),
 * {@code resistant_to/<kind>} (0.5x) and {@code immune_to/<kind>}.
 * </ul>
 * It is applied before armor, shields and enchantments. Nothing resists {@link DamageKind#CHAOS}, and for the Poison
 * effect there is {@link Poison}.
 */
public final class Resistances {
	private static final double WEAKEST = -400;
	private static final double IMMUNE = 100;

	private static final Map<DamageKind, Attribute> ATTRIBUTES = new EnumMap<>(DamageKind.class);
	private static final Map<DamageKind, TagKey<EntityType<?>>> WEAK = new EnumMap<>(DamageKind.class);
	private static final Map<DamageKind, TagKey<EntityType<?>>> RESISTANT = new EnumMap<>(DamageKind.class);
	private static final Map<DamageKind, TagKey<EntityType<?>>> IMMUNE_TO = new EnumMap<>(DamageKind.class);

	static {
		for (DamageKind kind : DamageKind.values()) {
			if (!kind.isResistible()) {
				continue;
			}
			ATTRIBUTES.put(kind, new RangedAttribute(
					"attribute.name.damagetypes." + kind.id() + "_resistance", 0, WEAKEST, IMMUNE).setSyncable(true));
			WEAK.put(kind, tag("weak_to/" + kind.id()));
			RESISTANT.put(kind, tag("resistant_to/" + kind.id()));
			IMMUNE_TO.put(kind, tag("immune_to/" + kind.id()));
		}
	}

	/** For {@link ModAttributes}. */
	static Map<DamageKind, Attribute> attributes() {
		return ATTRIBUTES;
	}

	private Resistances() {
	}

	/**
	 * The resistance attribute for a kind. Every living entity has it, at 0 by default. Not before mods are loaded, and not
	 * for kinds that nothing resists.
	 */
	public static Holder<Attribute> attribute(DamageKind kind) {
		if (!kind.isResistible()) {
			throw new IllegalArgumentException("Nothing resists " + kind.id());
		}
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(ATTRIBUTES.get(kind));
	}

	/** What damage of this kind to the entity is multiplied by: 1 is normal and 0 is immune. */
	public static float multiplier(LivingEntity entity, DamageKind kind) {
		if (!kind.isResistible()) {
			return 1;
		}
		if (entity.is(IMMUNE_TO.get(kind))) {
			return 0;
		}
		AttributeInstance resistance = entity.getAttribute(attribute(kind));
		double multiplier = resistance == null ? 1 : 1 - resistance.getValue() / 100;
		if (entity.is(WEAK.get(kind))) {
			multiplier *= 2;
		}
		if (entity.is(RESISTANT.get(kind))) {
			multiplier *= 0.5;
		}
		return (float) multiplier;
	}

	private static TagKey<EntityType<?>> tag(String path) {
		return TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path));
	}
}
