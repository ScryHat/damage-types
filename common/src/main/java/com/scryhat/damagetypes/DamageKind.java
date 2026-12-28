package com.scryhat.damagetypes;

import java.util.Locale;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * The kinds of damage. Each one groups Minecraft's own damage types with a tag, and has damage types for other mods to
 * deal. For example, to hit a target with 4 frost damage:
 * {@snippet :
 * target.hurtServer(level, DamageKind.FROST.source(level, attacker), 4);
 * }
 */
public enum DamageKind {
	/** Weapons, arrows, explosions, falls: anything that isn't special. */
	PHYSICAL,
	/** Fire, lava and fireballs. Also vanilla's fire damage: Fire Resistance and Fire Protection work on it. */
	FIRE,
	/** Powder snow and ice. */
	FROST,
	/** Lightning bolts. */
	LIGHTNING,
	/** Raw magic: Harming potions, Evokers, Guardians, dragon's breath, the Warden's sonic boom. */
	ARCANE,
	/** Life being drained: the Wither effect and wither skulls. */
	SPIRIT,
	/** What the Poison effect deals. Nothing resists it: not armor, Protection, the Resistance effect or a resistance. */
	CHAOS;

	public static final String MOD_ID = "damagetypes";

	/** Damage that has no kind, so nothing resists it, such as drowning, starving and the void. */
	private static final TagKey<DamageType> UNTYPED = tag("untyped");

	private final String id = name().toLowerCase(Locale.ROOT);
	private final TagKey<DamageType> tag = tag(id);
	private final ResourceKey<DamageType> damageType = damageType(id);
	private final ResourceKey<DamageType> attackDamageType = damageType(id + "_attack");

	/** The name used in data packs, such as {@code frost}. */
	public String id() {
		return id;
	}

	/** The name shown to players. */
	public Component displayName() {
		return Component.translatable("damagetypes.kind." + id);
	}

	/** Whether {@link Resistances} work on it. */
	public boolean isResistible() {
		return this != CHAOS;
	}

	/** All damage types of this kind, vanilla's and other mods' included. */
	public TagKey<DamageType> tag() {
		return tag;
	}

	/**
	 * The kind of some damage, or null if it has none. Damage types in none of the tags (from other mods) are physical if
	 * armor protects against them, and otherwise have no kind.
	 */
	public static @Nullable DamageKind of(DamageSource source) {
		if (source.is(UNTYPED)) {
			return null;
		}
		// Physical last, so that a damage type that is also in a special kind's tag is special.
		for (DamageKind kind : values()) {
			if (kind != PHYSICAL && source.is(kind.tag)) {
				return kind;
			}
		}
		return source.is(PHYSICAL.tag) || !source.is(DamageTypeTags.BYPASSES_ARMOR) ? PHYSICAL : null;
	}

	/** Damage of this kind that nobody caused, such as from a trap or an effect. It doesn't knock back. */
	public DamageSource source(ServerLevel level) {
		return source(level, damageType, null, null);
	}

	/** Damage of this kind that {@code attacker} deals directly. */
	public DamageSource source(ServerLevel level, Entity attacker) {
		return source(level, attackDamageType, attacker, attacker);
	}

	/** Damage of this kind from a projectile. {@code shooter} gets the credit, if there is one. */
	public DamageSource source(ServerLevel level, Entity projectile, @Nullable Entity shooter) {
		return source(level, attackDamageType, projectile, shooter);
	}

	/**
	 * An extra part of a hit that already does other damage, such as the frost of an elemental sword. Like
	 * {@link #source(ServerLevel, Entity)}, but doesn't knock back, because the hit itself did.
	 */
	public DamageSource extra(ServerLevel level, Entity attacker) {
		return new DamageSource(holder(level, attackDamageType), attacker, attacker) {
			@Override
			public boolean is(TagKey<DamageType> tag) {
				return tag == DamageTypeTags.NO_KNOCKBACK || super.is(tag);
			}
		};
	}

	/** What the Poison effect deals: chaos, with a death message about poison, in case another mod lets it kill. */
	static DamageSource poison(ServerLevel level) {
		return source(level, damageType("poison"), null, null);
	}

	private static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, @Nullable Entity direct,
			@Nullable Entity attacker) {
		return new DamageSource(holder(level, type), direct, attacker);
	}

	private static Holder<DamageType> holder(ServerLevel level, ResourceKey<DamageType> type) {
		return level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type);
	}

	private static TagKey<DamageType> tag(String path) {
		return TagKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, path));
	}

	private static ResourceKey<DamageType> damageType(String path) {
		return ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, path));
	}
}
