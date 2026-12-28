package com.scryhat.damagetypes;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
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
 * {@code resistant_to/<kind>} (0.5x) and {@code immune_to/<kind>}. {@link MobResistances The server owner's settings}
 * replace these.
 * </ul>
 * It is applied before armor, shields and enchantments. Nothing resists {@link DamageKind#CHAOS}, and for the Poison
 * effect there is {@link Poison}.
 */
public final class Resistances {
	static final double WEAKEST = -400;
	static final double IMMUNE = 100;
	/** What vanilla's freezing does to {@link EntityTypeTags#FREEZE_HURTS_EXTRA_TYPES}. */
	private static final double VANILLA_FREEZE_MULTIPLIER = 5;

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
		return (float) (speciesMultiplier(entity.getType(), kind) * attributeMultiplier(entity, kind));
	}

	/** For the mixin: what this damage to the entity is multiplied by. */
	public static float multiplier(LivingEntity entity, DamageSource source) {
		DamageKind kind = DamageKind.of(source);
		if (kind == null) {
			return 1;
		}
		if (source.is(DamageTypeTags.IS_FREEZING) && entity.is(EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
			// Vanilla multiplies this itself. Without a setting, leave it at that. Otherwise, take it out.
			double species = MobResistances.get(entity.getType(), kind) == null ? 1
					: speciesMultiplier(entity.getType(), kind) / VANILLA_FREEZE_MULTIPLIER;
			return (float) (species * attributeMultiplier(entity, kind));
		}
		return multiplier(entity, kind);
	}

	/** What the settings make of it, or otherwise the tags. */
	static double speciesMultiplier(EntityType<?> type, DamageKind kind) {
		Double setting = MobResistances.get(type, kind);
		if (setting != null) {
			return 1 - setting / 100;
		}
		Holder<EntityType<?>> species = BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type);
		if (species.is(IMMUNE_TO.get(kind))) {
			return 0;
		}
		return (species.is(WEAK.get(kind)) ? 2 : 1) * (species.is(RESISTANT.get(kind)) ? 0.5 : 1);
	}

	private static double attributeMultiplier(LivingEntity entity, DamageKind kind) {
		AttributeInstance resistance = entity.getAttribute(attribute(kind));
		return resistance == null ? 1 : 1 - resistance.getValue() / 100;
	}

	private static TagKey<EntityType<?>> tag(String path) {
		return TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, path));
	}
}
