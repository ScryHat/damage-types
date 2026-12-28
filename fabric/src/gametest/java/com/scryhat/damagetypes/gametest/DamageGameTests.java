package com.scryhat.damagetypes.gametest;

import com.scryhat.damagetypes.Burning;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Resistances;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Which kind each damage is, and how resistances change it. For the tests, Husks are weak to frost, Pigs resist it and
 * Cows are immune.
 */
public class DamageGameTests {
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
		for (DamageKind kind : DamageKind.values()) {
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
		assertLoses(helper, spawn(helper, "husk"), frost, 4, 6);
		assertLoses(helper, spawn(helper, "pig"), frost, 4, 2);
		assertLoses(helper, spawn(helper, "cow"), frost, 4, 0);
		helper.succeed();
	}

	@GameTest
	public void playersHaveResistances(GameTestHelper helper) {
		for (DamageKind kind : DamageKind.values()) {
			helper.assertTrue(helper.makeMockPlayer(GameType.SURVIVAL)
					.getAttribute(Resistances.attribute(kind)) != null, "player has no " + kind + " resistance");
		}
		helper.succeed();
	}

	@GameTest
	public void untypedDamageIsNotResisted(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "spider");
		for (DamageKind kind : DamageKind.values()) {
			target.getAttribute(Resistances.attribute(kind)).setBaseValue(100);
		}
		assertLoses(helper, target, helper.getLevel().damageSources().drown(), 4, 4);
		helper.succeed();
	}

	/** Poison's damage in vanilla is indistinguishable from other magic. */
	@GameTest(maxTicks = 60)
	public void poisonEffectDealsPoison(GameTestHelper helper) {
		LivingEntity resistsArcane = spawn(helper, "pig");
		resistsArcane.getAttribute(Resistances.attribute(DamageKind.ARCANE)).setBaseValue(100);
		LivingEntity resistsPoison = spawn(helper, "pig");
		resistsPoison.getAttribute(Resistances.attribute(DamageKind.POISON)).setBaseValue(100);
		for (LivingEntity pig : new LivingEntity[] {resistsArcane, resistsPoison}) {
			pig.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
		}
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(resistsArcane.getHealth() < resistsArcane.getMaxHealth(), "poison did nothing");
			helper.assertValueEqual(resistsPoison.getHealth(), resistsPoison.getMaxHealth(), "health with poison resistance");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void poisonNeverKills(GameTestHelper helper) {
		LivingEntity pig = spawn(helper, "pig");
		pig.getAttribute(Resistances.attribute(DamageKind.POISON)).setBaseValue(-400);
		pig.setHealth(1.5F);
		pig.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 2));
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(pig.isAlive() && pig.getHealth() < 1.5F, "health left: " + pig.getHealth());
			helper.succeed();
		});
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
	public void strongerBurnReplaces(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		target.igniteForSeconds(8);
		Burning.ignite(target, null, 2, 5);
		Burning.ignite(target, null, 6, 2);
		helper.runAfterDelay(80, () -> {
			assertLost(helper, target, 2 * 6);
			helper.succeed();
		});
	}

	/** What Fire Aspect does. */
	@GameTest(maxTicks = 100)
	public void vanillaAttackRefreshes(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, null, 5, 1);
		target.igniteForSeconds(3);
		helper.runAfterDelay(80, () -> {
			assertLost(helper, target, 3 * 5);
			helper.succeed();
		});
	}

	/** The burn ends on time, and then what is left of the ordinary fire goes on. */
	@GameTest(maxTicks = 100)
	public void surroundingsDoNotRefresh(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		Burning.ignite(target, null, 5, 1);
		Burning.bySurroundings(target, () -> target.igniteForSeconds(3));
		helper.runAfterDelay(80, () -> {
			assertLost(helper, target, 5 + 2);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void standingInFireDoesNotRefresh(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "cow");
		Burning.ignite(target, null, 2, 1);
		BaseFireBlock.fireIgnite(target);
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(Burning.damagePerSecond(target), 1F, "damage a second");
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

	private static void assertLost(GameTestHelper helper, LivingEntity target, float expected) {
		helper.assertValueEqual(target.getMaxHealth() - target.getHealth(), expected, "health lost");
	}

	/** By name, because Minecraft 26.1 has the entity types in another class. */
	private static Mob spawn(GameTestHelper helper, String type) {
		EntityType<?> entityType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type));
		@SuppressWarnings("unchecked")
		Mob mob = helper.spawnWithNoFreeWill((EntityType<? extends Mob>) entityType, 1, 2, 1);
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
