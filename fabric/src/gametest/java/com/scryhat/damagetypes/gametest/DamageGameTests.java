package com.scryhat.damagetypes.gametest;

import com.scryhat.damagetypes.Burning;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.Icicle;
import com.scryhat.damagetypes.Poison;
import com.scryhat.damagetypes.Resistances;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Which kind each damage is, and how resistances change it. For the tests, Husks are weak to frost, Pigs resist it and
 * Cows are immune.
 */
public class DamageGameTests {
	private static final List<DamageKind> RESISTIBLE =
			Arrays.stream(DamageKind.values()).filter(DamageKind::isResistible).toList();

	@GameTest
	public void vanillaDamageHasAKind(GameTestHelper helper) {
		DamageSources sources = helper.getLevel().damageSources();
		LivingEntity mob = spawn(helper, "spider");
		assertKind(helper, sources.mobAttack(mob), DamageKind.PHYSICAL);
		assertKind(helper, sources.fall(), DamageKind.PHYSICAL);
		assertKind(helper, sources.explosion(null, null), DamageKind.PHYSICAL);
		assertKind(helper, sources.onFire(), DamageKind.FIRE);
		assertKind(helper, sources.lava(), DamageKind.FIRE);
		assertKind(helper, sources.freeze(), DamageKind.FROST);
		assertKind(helper, sources.lightningBolt(), DamageKind.LIGHTNING);
		assertKind(helper, sources.magic(), DamageKind.ARCANE);
		assertKind(helper, sources.wither(), DamageKind.SOUL);
		assertKind(helper, sources.drown(), null);
		assertKind(helper, sources.starve(), null);
		assertKind(helper, sources.genericKill(), null);
		helper.succeed();
	}

	@GameTest
	public void eachKindDealsItsOwnDamage(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = spawn(helper, "spider");
		for (DamageKind kind : DamageKind.values()) {
			for (DamageSource source : new DamageSource[] {kind.source(level), kind.source(level, attacker)}) {
				assertKind(helper, source, kind);
				LivingEntity target = spawn(helper, "spider");
				assertLoses(helper, target, source, 4, 4);
			}
		}
		helper.succeed();
	}

	@GameTest
	public void attributeResists(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (DamageKind kind : RESISTIBLE) {
			for (int[] test : new int[][] {{25, 3}, {-100, 8}, {100, 0}}) {
				LivingEntity target = spawn(helper, "spider");
				target.getAttribute(Resistances.attribute(kind)).setBaseValue(test[0]);
				assertLoses(helper, target, kind.source(level), 4, test[1]);
				helper.assertValueEqual(target.hurtTime > 0, test[1] > 0, kind + " flinch at " + test[0]);
			}
		}
		helper.succeed();
	}

	@GameTest
	public void onlyTheRightKindIsResisted(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "spider");
		target.getAttribute(Resistances.attribute(DamageKind.FROST)).setBaseValue(100);
		assertLoses(helper, target, DamageKind.FIRE.source(helper.getLevel()), 4, 4);
		helper.succeed();
	}

	@GameTest
	public void entityTypeTags(GameTestHelper helper) {
		DamageSource frost = DamageKind.FROST.source(helper.getLevel());
		assertLoses(helper, spawn(helper, "husk"), frost, 4, 8);
		assertLoses(helper, spawn(helper, "pig"), frost, 4, 2);
		assertLoses(helper, spawn(helper, "cow"), frost, 4, 0);
		helper.succeed();
	}

	@GameTest
	public void playersHaveResistances(GameTestHelper helper) {
		for (DamageKind kind : RESISTIBLE) {
			helper.assertTrue(helper.makeMockPlayer(GameType.SURVIVAL)
					.getAttribute(Resistances.attribute(kind)) != null, "player has no " + kind + " resistance");
		}
		helper.succeed();
	}

	@GameTest
	public void untypedDamageIsNotResisted(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "spider");
		for (DamageKind kind : RESISTIBLE) {
			target.getAttribute(Resistances.attribute(kind)).setBaseValue(100);
		}
		assertLoses(helper, target, helper.getLevel().damageSources().drown(), 4, 4);
		helper.succeed();
	}

	/** Not armor, the Resistance effect, Protection or a tag either. */
	@GameTest
	public void nothingResistsChaos(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = spawn(helper, "spider");
		// Skeletons can't be poisoned, but chaos hurts them. For the tests they are in resistant_to/chaos.
		LivingEntity target = spawn(helper, "skeleton");
		target.getAttribute(Attributes.ARMOR).setBaseValue(20);
		target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 4));
		ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
		chestplate.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
				.getOrThrow(Enchantments.PROTECTION), 4);
		target.setItemSlot(EquipmentSlot.CHEST, chestplate);
		assertLoses(helper, target, DamageKind.CHAOS.source(level), 4, 4);
		assertLoses(helper, target, DamageKind.CHAOS.source(level, attacker), 4, 4);
		assertLoses(helper, target, DamageKind.CHAOS.source(level, attacker), 40, 12);
		helper.assertTrue(target.isDeadOrDying(), "chaos can't kill");
		helper.succeed();
	}

	/** Poison I hurts every 25 ticks, as in vanilla, and hits in between don't get in the way. */
	@GameTest(maxTicks = 140)
	public void poison(GameTestHelper helper) {
		poison(helper, spawn(helper, "skeleton"), 100, 0, false);
		LivingEntity cow = spawn(helper, "cow");
		poison(helper, cow, 100, 0, true);
		helper.runAfterDelay(20, () -> assertLoses(helper, cow, helper.getLevel().damageSources().generic(), 3, 3));
		helper.runAfterDelay(115, () -> {
			assertLost(helper, cow, 3 + 4);
			helper.assertTrue(!cow.hasEffect(MobEffects.POISON), "still poisoned");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void poisonNeverKills(GameTestHelper helper) {
		LivingEntity cow = spawn(helper, "cow");
		cow.setHealth(1.5F);
		poison(helper, cow, 200, 2, true);
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(cow.getHealth(), 0.5F, "health");
			helper.succeed();
		});
	}

	@GameTest
	public void poisonKeepsTheHighestLevelAndLongestTime(GameTestHelper helper) {
		LivingEntity cow = spawn(helper, "cow");
		poison(helper, cow, 100, 1, true);
		poison(helper, cow, 300, 0, true);
		assertPoison(helper, cow, 300, 1);
		poison(helper, cow, 50, 2, true);
		assertPoison(helper, cow, 300, 2);
		cow.removeEffect(MobEffects.POISON);
		helper.assertTrue(!cow.hasEffect(MobEffects.POISON), "a hidden poison was left");
		helper.succeed();
	}

	@GameTest(maxTicks = 140)
	public void poisonResistance(GameTestHelper helper) {
		LivingEntity shorter = spawn(helper, "cow");
		shorter.getAttribute(Poison.durationResistance()).setBaseValue(75);
		poison(helper, shorter, 200, 0, true);
		assertPoison(helper, shorter, 50, 0);

		LivingEntity slower = spawn(helper, "cow");
		slower.getAttribute(Poison.speedResistance()).setBaseValue(50);
		poison(helper, slower, 100, 0, true);
		assertPoison(helper, slower, 100, 0);

		LivingEntity immune = spawn(helper, "cow");
		poison(helper, immune, 100, 0, true);
		immune.getAttribute(Poison.durationResistance()).setBaseValue(100);
		poison(helper, immune, 100, 0, false);
		// For the tests, Pigs are in immune_to/poison.
		poison(helper, spawn(helper, "pig"), 100, 0, false);

		helper.runAfterDelay(5, () ->
				helper.assertTrue(!immune.hasEffect(MobEffects.POISON), "immunity didn't end the poison"));
		helper.runAfterDelay(115, () -> {
			assertLost(helper, shorter, 2);
			assertLost(helper, slower, 2);
			assertLost(helper, immune, 0);
			helper.succeed();
		});
	}

	private static void poison(GameTestHelper helper, LivingEntity target, int ticks, int level, boolean works) {
		boolean added = target.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, level));
		helper.assertValueEqual(added, works, target + " poisoned");
	}

	private static void assertPoison(GameTestHelper helper, LivingEntity target, int ticks, int level) {
		MobEffectInstance poison = target.getEffect(MobEffects.POISON);
		helper.assertValueEqual(poison.getDuration(), ticks, "time left");
		helper.assertValueEqual(poison.getAmplifier(), level, "level");
	}

	@GameTest
	public void hitsOfDifferentDamageAllCount(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = spawn(helper, "spider");
		LivingEntity other = spawn(helper, "spider");
		LivingEntity target = spawn(helper, "iron_golem");
		assertLoses(helper, target, level.damageSources().mobAttack(attacker), 4, 4);
		assertLoses(helper, target, DamageKind.FROST.source(level, attacker), 3, 3);
		assertLoses(helper, target, DamageKind.FIRE.source(level, attacker), 3, 3);
		assertLoses(helper, target, DamageKind.FROST.source(level, other), 3, 3);
		// The same again counts only for what it deals above the last.
		assertLoses(helper, target, DamageKind.FROST.source(level, attacker), 3, 0);
		assertLoses(helper, target, DamageKind.FROST.source(level, attacker), 5, 2);
		// Vanilla's own rule still holds.
		assertLoses(helper, target, level.damageSources().mobAttack(attacker), 4, 0);
		assertLoses(helper, target, level.damageSources().mobAttack(attacker), 6, 2);
		helper.succeed();
	}

	/** A sword hit with extra frost: both parts count, and it knocks back once. */
	@GameTest
	public void elementalWeapon(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = spawn(helper, "spider");
		attacker.setPos(attacker.position().add(0, 0, 2));
		LivingEntity target = spawn(helper, "cow");
		assertLoses(helper, target, level.damageSources().mobAttack(attacker), 4, 4);
		Vec3 knockback = target.getDeltaMovement();
		helper.assertTrue(knockback.horizontalDistance() > 0, "no knockback");
		assertLoses(helper, target, DamageKind.FIRE.extra(level, attacker), 3, 3);
		helper.assertTrue(target.getDeltaMovement().equals(knockback), "knocked back twice");
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void hittingEveryTickHitsTwiceASecond(GameTestHelper helper) {
		LivingEntity attacker = spawn(helper, "spider");
		LivingEntity target = spawn(helper, "iron_golem");
		for (int tick = 1; tick <= 20; tick++) {
			helper.runAfterDelay(tick, () ->
					target.hurtServer(helper.getLevel(), DamageKind.FROST.source(helper.getLevel(), attacker), 3));
		}
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual(target.getMaxHealth() - target.getHealth(), 6F, "health lost");
			helper.succeed();
		});
	}

	/** 5 a second for 4 seconds, and after 2 of them 1 a second for 3. */
	@GameTest(maxTicks = 140)
	public void weakerBurnRefreshes(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, spawn(helper, "spider"), 5, 4);
		// Hits in between don't get in the way.
		helper.runAfterDelay(15, () -> assertLoses(helper, target, helper.getLevel().damageSources().generic(), 10, 10));
		helper.runAfterDelay(41, () -> {
			assertLost(helper, target, 10 + 2 * 5);
			Burning.ignite(target, null, 1, 3);
			helper.assertValueEqual(Burning.damagePerSecond(target), 5F, "damage a second");
		});
		helper.runAfterDelay(95, () -> helper.assertTrue(target.isOnFire(), "no flames"));
		helper.runAfterDelay(120, () -> {
			assertLost(helper, target, 10 + 5 * 5);
			helper.assertTrue(!target.isOnFire() && Burning.damagePerSecond(target) == 0, "still burning");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 140)
	public void weakerBurnNeverShortens(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, null, 5, 4);
		Burning.ignite(target, null, 2, 1);
		helper.runAfterDelay(100, () -> {
			assertLost(helper, target, 4 * 5);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void strongerBurnKeepsTheLongestTime(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, null, 2, 3);
		Burning.ignite(target, null, 6, 1);
		helper.runAfterDelay(80, () -> {
			assertLost(helper, target, 3 * 6);
			helper.succeed();
		});
	}

	/** Vanilla's igniteForSeconds is what Fire Aspect and lava use. */
	@GameTest(maxTicks = 100)
	public void vanillaFireCounts(GameTestHelper helper) {
		LivingEntity before = spawn(helper, "iron_golem");
		before.igniteForSeconds(3);
		Burning.ignite(before, null, 5, 1);
		LivingEntity after = spawn(helper, "iron_golem");
		Burning.ignite(after, null, 5, 1);
		after.igniteForSeconds(3);
		helper.runAfterDelay(80, () -> {
			assertLost(helper, before, 3 * 5);
			assertLost(helper, after, 3 * 5);
			helper.succeed();
		});
	}

	/** Fire blocks refresh the time every tick, which must not make the burn deal more or less than once a second. */
	@GameTest(maxTicks = 100)
	public void standingInFireKeepsItGoing(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, null, 5, 1);
		for (int tick = 1; tick <= 50; tick++) {
			helper.runAfterDelay(tick, () -> BaseFireBlock.fireIgnite(target));
		}
		helper.runAfterDelay(50, () -> {
			helper.assertValueEqual(Burning.damagePerSecond(target), 5F, "damage a second");
			assertLost(helper, target, 2 * 5);
			helper.succeed();
		});
	}

	/** A fireball and the fire it leaves behind, from the same caster. */
	@GameTest(maxTicks = 80)
	public void burnAndFireHitsDoNotCompete(GameTestHelper helper) {
		LivingEntity caster = spawn(helper, "spider");
		LivingEntity target = spawn(helper, "iron_golem");
		for (int tick = 1; tick <= 40; tick++) {
			helper.runAfterDelay(tick, () -> Burning.ignite(target, caster, 5, 1));
		}
		// Just before the burn deals its damage, and just after.
		for (int tick : new int[] {18, 38}) {
			helper.runAfterDelay(tick, () ->
					assertLoses(helper, target, DamageKind.FIRE.source(helper.getLevel(), caster), 8, 8));
		}
		helper.runAfterDelay(24, () -> {
			assertLost(helper, target, 8 + 5);
			assertLoses(helper, target, DamageKind.FIRE.source(helper.getLevel(), caster), 9, 1);
		});
		helper.runAfterDelay(44, () -> {
			assertLost(helper, target, 8 + 5 + 1 + 8 + 5);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void ordinaryFireIsUnchanged(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		target.igniteForSeconds(2);
		target.igniteForSeconds(2);
		helper.runAfterDelay(60, () -> {
			assertLost(helper, target, 2);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void burnCanBePutOutAndResisted(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, null, 5, 5);
		target.clearFire();
		LivingEntity resistant = spawn(helper, "iron_golem");
		resistant.getAttribute(Resistances.attribute(DamageKind.FIRE)).setBaseValue(50);
		Burning.ignite(resistant, null, 6, 1);
		helper.assertTrue(!Burning.ignite(spawn(helper, "blaze"), null, 5, 5), "a Blaze burned");
		helper.runAfterDelay(30, () -> {
			assertLost(helper, target, 0);
			assertLost(helper, resistant, 3);
			helper.succeed();
		});
	}

	/** An iron golem has 100 health, so damage is percent. */
	@GameTest(maxTicks = 300)
	public void frostChillsAndFreezes(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity golem = spawn(helper, "iron_golem");
		double speed = golem.getAttributeValue(Attributes.MOVEMENT_SPEED);
		golem.hurtServer(level, DamageKind.FROST.source(level, spawn(helper, "spider")), 20);
		assertChill(helper, golem, 40, 4);
		helper.assertTrue(Math.abs(golem.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 0.68) < 0.001, "speed");
		// It drains 10 a second.
		helper.runAfterDelay(20, () -> assertChill(helper, golem, 30, 3));
		helper.runAfterDelay(30, () -> {
			golem.hurtServer(level, DamageKind.FROST.source(level), 30);
			assertChill(helper, golem, 85, 9);
			golem.hurtServer(level, DamageKind.FROST.source(level, spawn(helper, "spider")), 8);
			helper.assertTrue(Frost.isFrozen(golem), "not frozen");
			assertChill(helper, golem, 0, 0);
		});
		helper.runAfterDelay(50, () -> {
			helper.assertTrue(icicles(golem) > 0, "no icicles");
			golem.hurtServer(level, DamageKind.FROST.source(level), 30);
			assertChill(helper, golem, 0, 0);
		});
		helper.runAfterDelay(95, () -> {
			helper.assertTrue(!Frost.isFrozen(golem), "didn't thaw");
			helper.assertValueEqual(icicles(golem), 0, "icicles left");
			// Freezing it again takes as much as the first time.
			golem.setHealth(100);
			golem.hurtServer(level, DamageKind.FROST.source(level), 45);
			helper.assertTrue(!Frost.isFrozen(golem), "frozen again too soon");
			assertChill(helper, golem, 90, 9);
		});
		helper.runAfterDelay(290, () -> {
			assertChill(helper, golem, 0, 0);
			helper.assertTrue(Math.abs(golem.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 0.001, "still slow");
			helper.succeed();
		});
	}

	@GameTest
	public void onlyFrostChills(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity golem = spawn(helper, "iron_golem");
		golem.hurtServer(level, DamageKind.FIRE.source(level), 10);
		golem.hurtServer(level, level.damageSources().freeze(), 20);
		assertChill(helper, golem, 0, 0);
		assertLoses(helper, spawn(helper, "blaze"), DamageKind.FROST.source(level), 2, 4);
		helper.succeed();
	}

	@GameTest
	public void chillStrengthAddsMore(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity golem = spawn(helper, "iron_golem");
		LivingEntity spider = spawn(helper, "spider");
		spider.getAttribute(Frost.chillStrength()).setBaseValue(50);
		golem.hurtServer(level, DamageKind.FROST.source(level, spider), 10);
		assertChill(helper, golem, 30, 3);
		helper.succeed();
	}

	/** Areas can chill every tick without freezing. The effect and the meter follow each other. */
	@GameTest(maxTicks = 60)
	public void chillWithoutDamage(GameTestHelper helper) {
		LivingEntity golem = spawn(helper, "iron_golem");
		for (int i = 0; i < 20; i++) {
			Frost.keepChilled(golem, 50);
		}
		assertChill(helper, golem, 50, 5);
		Frost.keepChilled(golem, 20);
		assertChill(helper, golem, 50, 5);
		golem.removeAllEffects();
		LivingEntity commanded = spawn(helper, "iron_golem");
		commanded.addEffect(new MobEffectInstance(Frost.chillEffect(), 1000, 6));
		helper.runAfterDelay(2, () -> {
			assertChill(helper, golem, 0, 0);
			assertChill(helper, commanded, 69, 7);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void frozenCreepersDoNotExplode(GameTestHelper helper) {
		Creeper creeper = (Creeper) spawn(helper, "creeper");
		creeper.ignite();
		Frost.freeze(creeper);
		helper.runAfterDelay(50, () -> {
			// Not exactly 0, because landing burns a bit of it.
			helper.assertTrue(creeper.isAlive() && creeper.getSwelling(1) < 0.2, "the fuse went on");
			creeper.discard();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	@SuppressWarnings("unchecked")
	public void frozenMobsDoNothing(GameTestHelper helper) {
		Mob husk = helper.spawn((EntityType<? extends Mob>) type("husk"), 1, 2, 1);
		Mob cow = helper.spawnWithNoFreeWill((EntityType<? extends Mob>) type("cow"), 3, 2, 1);
		husk.setTarget(cow);
		husk.addEffect(new MobEffectInstance(Frost.frozenEffect(), 60));
		Vec3 position = husk.position();
		helper.runAfterDelay(50, () -> {
			helper.assertTrue(husk.position().subtract(position).horizontalDistance() < 0.01, "moved");
			assertLost(helper, cow, 0);
			helper.succeed();
		});
	}

	@GameTest
	public void frozenPlayersCannotAttack(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		LivingEntity cow = spawn(helper, "cow");
		player.addEffect(new MobEffectInstance(Frost.frozenEffect(), 60));
		player.attack(cow);
		assertLost(helper, cow, 0);
		player.removeEffect(Frost.frozenEffect());
		player.attack(cow);
		helper.assertTrue(cow.getHealth() < cow.getMaxHealth(), "still can't attack");
		helper.succeed();
	}

	private static int icicles(LivingEntity entity) {
		return entity.level().getEntitiesOfClass(Icicle.class, entity.getBoundingBox().inflate(0.5)).size();
	}

	private static void assertChill(GameTestHelper helper, LivingEntity target, float meter, int level) {
		helper.assertTrue(Math.abs(Frost.meter(target) - meter) < 1.1, "expected " + meter + ", got " + Frost.meter(target));
		MobEffectInstance chill = target.getEffect(Frost.chillEffect());
		helper.assertValueEqual(chill == null ? 0 : chill.getAmplifier() + 1, level, "level");
	}

	private static void assertLost(GameTestHelper helper, LivingEntity target, float expected) {
		helper.assertValueEqual(target.getMaxHealth() - target.getHealth(), expected, "health lost");
	}

	/** By name, because Minecraft 26.1 has the entity types in another class. */
	private static EntityType<?> type(String name) {
		return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(name));
	}

	private static Mob spawn(GameTestHelper helper, String type) {
		@SuppressWarnings("unchecked")
		Mob mob = helper.spawnWithNoFreeWill((EntityType<? extends Mob>) type(type), 1, 2, 1);
		// Zombies have a little armor, which would blur the numbers.
		mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
		return mob;
	}

	private static void assertKind(GameTestHelper helper, DamageSource source, @Nullable DamageKind expected) {
		helper.assertTrue(DamageKind.of(source) == expected, source + " is " + DamageKind.of(source));
	}

	private static void assertLoses(GameTestHelper helper, LivingEntity target, DamageSource source, float damage,
			float expected) {
		float before = target.getHealth();
		target.hurtServer(helper.getLevel(), source, damage);
		helper.assertValueEqual(before - target.getHealth(), expected, target + " health lost to " + source);
	}
}
