package com.scryhat.damagetypes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.scryhat.damagetypes.mixin.GameRulesInvoker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * How Minecraft's Poison effect works with this mod. To poison something, give it that effect as usual.
 * <ul>
 * <li>It deals {@link DamageKind#CHAOS}, which nothing resists, and never kills. Other hits can't swallow its damage.
 * <li>Each time something is poisoned adds a dose, with the speed of its level and its own time. Of all doses, only the
 * strongest hurt at once: as many as the game rule {@code damagetypes:max_poison_doses} says. That is 1 by default, which is
 * how vanilla works: the highest level hurts, then the longest of the others. Areas count as one dose, however many the rule
 * allows: lingering potions by themselves, and others with {@link #keepPoisoned}.
 * <li>What resists poison resists the effect. There are two attributes, in percent, for items, effects and mobs:
 * {@code damagetypes:poison_duration_resistance} makes new poison shorter, and at 100 the entity can't be poisoned, which
 * also ends the poison it has. {@code damagetypes:poison_speed_resistance} makes it hurt less often: at 50 half as often,
 * and at 100 never. Below 0 they do the opposite.
 * <li>Entity types in the tag {@code damagetypes:immune_to/poison} can't be poisoned, like the ones that vanilla exempts.
 * {@link MobResistances The server owner's settings} replace both.
 * </ul>
 */
public final class Poison {
	static final Attribute DURATION_RESISTANCE = attribute("poison_duration_resistance");
	static final Attribute SPEED_RESISTANCE = attribute("poison_speed_resistance");

	private static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE,
			Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, "immune_to/poison"));

	/** Ticks between damage at level I, halved for each level above. As in vanilla. */
	private static final int INTERVAL = 25;
	/**
	 * No level is faster than this. In vanilla that is because hits within half a second are ignored, which would make doses
	 * swallow each other, so poison is in the tag {@code minecraft:bypasses_cooldown}.
	 */
	private static final int SHORTEST_INTERVAL = 10;

	/** How many doses can hurt at once, from {@link #registerGameRules}. */
	private static @Nullable GameRule<Integer> maxDoses;

	private static final String SAVED = "damagetypes:poison";

	private final List<Dose> doses = new ArrayList<>();
	/** While {@link #keepPoisoned} adds a dose. */
	private boolean fromArea;

	/** Implemented by every living entity. */
	public interface Victim {
		Poison damagetypes$poison();
	}

	/** Every living entity has it, at 0 by default. Not before mods are loaded. */
	public static Holder<Attribute> durationResistance() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(DURATION_RESISTANCE);
	}

	/** Every living entity has it, at 0 by default. Not before mods are loaded. */
	public static Holder<Attribute> speedResistance() {
		return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(SPEED_RESISTANCE);
	}

	/** Whether this mod makes the entity immune to poison. Vanilla has its own exemptions. */
	public static boolean isImmune(LivingEntity entity) {
		return setting(entity, MobResistances.POISON_DURATION) == null && entity.is(IMMUNE) || durationShare(entity) <= 0;
	}

	/** For {@link ModGameRules}. */
	static void registerGameRules() {
		maxDoses = GameRulesInvoker.damagetypes$registerInteger(DamageKind.MOD_ID + ":max_poison_doses",
				GameRuleCategory.PLAYER, 1, 1, 100);
	}

	/** For the mixins: whether the entity can be given a poison effect, or null to leave that to vanilla. */
	public static @Nullable Boolean canBePoisoned(LivingEntity entity, MobEffectInstance effect) {
		if (!effect.is(MobEffects.POISON)) {
			return null;
		}
		if (isImmune(entity)) {
			return false;
		}
		return setting(entity, MobResistances.POISON_DURATION) == null ? null : true;
	}

	/**
	 * For areas, such as toxic ground: poisons for at least this long, at least at this level (0 is level I). It counts as one
	 * dose however often it is called, so it is safe every tick. All areas share that dose. Lingering potions do the same.
	 */
	public static void keepPoisoned(LivingEntity target, int ticks, int level) {
		Poison poison = of(target);
		poison.fromArea = true;
		try {
			target.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, level));
		} finally {
			poison.fromArea = false;
		}
	}

	/** How many doses hurt the entity now: 0 if it isn't poisoned. */
	public static int doses(ServerLevel level, LivingEntity entity) {
		Poison poison = of(entity);
		poison.sync(entity);
		return poison.active(max(level)).size();
	}

	/**
	 * For the mixin: adds a dose. The effect itself, which {@code add} gives to the entity, is what players see. Vanilla makes it
	 * show the highest level of all doses that are left.
	 */
	public static boolean add(LivingEntity entity, MobEffectInstance added, @Nullable Entity source,
			Predicate<MobEffectInstance> add) {
		if (!added.is(MobEffects.POISON) || !(entity.level() instanceof ServerLevel level) || !entity.canBeAffected(added)) {
			return add.test(added);
		}
		Poison poison = of(entity);
		poison.sync(entity);
		double share = durationShare(entity);
		int ticks = added.mapDuration(left -> (int) Math.clamp(Math.round(left * share), 1, Integer.MAX_VALUE));
		boolean area = poison.fromArea || source instanceof AreaEffectCloud;
		Dose dose = new Dose(ticks, added.getAmplifier(), 0, area);
		int max = max(level);
		if (poison.isPointless(dose, max)) {
			return false;
		}
		boolean changed = add.test(new MobEffectInstance(MobEffects.POISON, ticks, dose.level, added.isAmbient(),
				added.isVisible(), added.showIcon()));
		if (!entity.hasEffect(MobEffects.POISON)) {
			// Another mod prevented it.
			return changed;
		}
		poison.doses.add(dose);
		for (Dose old : List.copyOf(poison.doses)) {
			if (old != dose && poison.isPointless(old, max)) {
				poison.doses.remove(old);
				// Otherwise, poisoning something again and again would never hurt it.
				dose.progress = Math.max(dose.progress, old.progress);
			}
		}
		// Vanilla thinks that nothing happened if what players see stays the same.
		return changed || !area && poison.active(max).contains(dose);
	}

	private static int max(ServerLevel level) {
		return level.getGameRules().get(maxDoses);
	}

	/** Whether a dose will never hurt, because enough others are at least as strong and last at least as long. */
	private boolean isPointless(Dose dose, int max) {
		int others = 0;
		boolean area = false;
		for (Dose other : doses) {
			if (other == dose || other.level < dose.level || !lastsAsLong(other.ticks, dose.ticks)) {
				continue;
			}
			if (!other.area) {
				others++;
			} else if (dose.area) {
				return true;
			} else {
				area = true;
			}
		}
		return others + (area ? 1 : 0) >= max;
	}

	/** The doses that hurt now: the highest levels, then those that last longest, and only one from areas. */
	private List<Dose> active(int max) {
		List<Dose> active = new ArrayList<>(doses);
		active.sort(Comparator.<Dose>comparingInt(dose -> dose.level)
				.thenComparing((a, b) -> a.ticks == b.ticks ? 0 : lastsAsLong(a.ticks, b.ticks) ? 1 : -1).reversed());
		boolean[] area = {false};
		active.removeIf(dose -> {
			boolean extra = dose.area && area[0];
			area[0] |= dose.area;
			return extra;
		});
		return active.subList(0, Math.min(max, active.size()));
	}

	/** For the mixin: called every tick while the entity is poisoned. Returns false to end the poison. */
	public static boolean tick(ServerLevel level, LivingEntity entity) {
		if (isImmune(entity)) {
			return false;
		}
		Poison poison = of(entity);
		poison.sync(entity);
		double speed = share(entity, speedResistance(), MobResistances.POISON_SPEED);
		int damage = 0;
		for (Dose dose : poison.active(max(level))) {
			damage += dose.hurt(speed);
		}
		poison.doses.removeIf(Dose::runsOut);
		boolean poisoned = !poison.doses.isEmpty();
		// Like vanilla's, it can take the last half heart in part, but never all of it.
		damage = Math.min(damage, Mth.ceil(entity.getHealth()) - 1);
		if (damage > 0) {
			entity.hurtServer(level, DamageKind.poison(level), damage);
		}
		return poisoned;
	}

	/** Forgets the doses if the effect was removed, such as by milk, and makes one from an effect that didn't come with any. */
	private void sync(LivingEntity entity) {
		MobEffectInstance effect = entity.getEffect(MobEffects.POISON);
		if (effect == null) {
			doses.clear();
		} else if (doses.isEmpty()) {
			doses.add(new Dose(effect.getDuration(), effect.getAmplifier(), 0, false));
		}
	}

	/** For the mixin: called every tick, also while the entity isn't poisoned. */
	public void forget(LivingEntity entity) {
		if (!doses.isEmpty() && !entity.hasEffect(MobEffects.POISON)) {
			doses.clear();
		}
	}

	/** For the mixin. */
	public void save(ValueOutput output) {
		if (!doses.isEmpty()) {
			output.store(SAVED, Dose.CODEC.listOf(), doses);
		}
	}

	/** For the mixin. */
	public void load(ValueInput input) {
		doses.clear();
		input.read(SAVED, Dose.CODEC.listOf()).ifPresent(doses::addAll);
	}

	private static Poison of(LivingEntity entity) {
		return ((Victim) entity).damagetypes$poison();
	}

	private static boolean lastsAsLong(int ticks, int others) {
		return ticks == MobEffectInstance.INFINITE_DURATION || others != MobEffectInstance.INFINITE_DURATION && ticks >= others;
	}

	/** One poisoning, with its own speed and time. */
	private static final class Dose {
		static final Codec<Dose> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("ticks").forGetter(dose -> dose.ticks),
				Codec.INT.fieldOf("level").forGetter(dose -> dose.level),
				Codec.DOUBLE.fieldOf("progress").forGetter(dose -> dose.progress),
				Codec.BOOL.fieldOf("area").forGetter(dose -> dose.area)).apply(instance, Dose::new));

		final int level;
		final boolean area;
		/** What is left, or {@link MobEffectInstance#INFINITE_DURATION}. */
		int ticks;
		/** Ticks towards the next damage. */
		double progress;

		Dose(int ticks, int level, double progress, boolean area) {
			this.ticks = ticks;
			this.level = level;
			this.progress = progress;
			this.area = area;
		}

		/** For every tick in which it hurts. Returns the damage to deal now. */
		int hurt(double speed) {
			int interval = Math.max(INTERVAL >> level, SHORTEST_INTERVAL);
			progress += speed;
			if (progress < interval) {
				return 0;
			}
			progress = Math.min(progress - interval, interval);
			return 1;
		}

		/** For every tick, also while others hurt instead. */
		boolean runsOut() {
			return ticks != MobEffectInstance.INFINITE_DURATION && --ticks <= 0;
		}
	}

	private static double durationShare(LivingEntity entity) {
		return share(entity, durationResistance(), MobResistances.POISON_DURATION);
	}

	/** What a resistance and the setting for the species leave: 1 at 0 percent and 0 at 100. */
	private static double share(LivingEntity entity, Holder<Attribute> resistance, String key) {
		Double setting = setting(entity, key);
		double species = setting == null ? 1 : 1 - setting / 100;
		return entity.getAttributes().hasAttribute(resistance)
				? species * (1 - entity.getAttributeValue(resistance) / 100) : species;
	}

	private static @Nullable Double setting(LivingEntity entity, String key) {
		return MobResistances.get(entity.getType(), key);
	}

	private static Attribute attribute(String name) {
		return new RangedAttribute("attribute.name.damagetypes." + name, 0, -400, 100).setSyncable(true);
	}
}
