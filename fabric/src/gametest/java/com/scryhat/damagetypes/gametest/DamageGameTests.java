package com.scryhat.damagetypes.gametest;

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
