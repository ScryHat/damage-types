package com.scryhat.damagetypes.gametest;

import com.scryhat.damagetypes.Burning;
import com.scryhat.damagetypes.DamageKind;
import com.scryhat.damagetypes.Frost;
import com.scryhat.damagetypes.Icicle;
import com.scryhat.damagetypes.Lightning;
import com.scryhat.damagetypes.MobResistances;
import com.scryhat.damagetypes.Poison;
import com.scryhat.damagetypes.Resistances;
import com.scryhat.damagetypes.Spirit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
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
		assertKind(helper, sources.wither(), DamageKind.SPIRIT);
		assertKind(helper, sources.drown(), null);
		assertKind(helper, sources.starve(), null);
		assertKind(helper, sources.genericKill(), null);
		helper.succeed();
	}

	@GameTest
	public void eachKindDealsItsOwnDamage(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = spawn(helper, "spider");
		// So that it can drain with spirit damage.
		attacker.setHealth(1);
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

	/** Without the game rule: the highest level hurts, then what is left of a longer one. */
	@GameTest(maxTicks = 130)
	public void poisonDoesNotStackByDefault(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		poison(helper, target, 125, 0, true);
		poison(helper, target, 100, 0, false);
		poison(helper, target, 48, 1, true);
		assertPoison(helper, target, 48, 1);
		// As in vanilla, this waits without being seen.
		poison(helper, target, 124, 0, false);
		helper.assertValueEqual(Poison.doses(helper.getLevel(), target), 1, "doses");
		// Poisoned again before it can hurt, it still hurts.
		LivingEntity again = spawn(helper, "iron_golem");
		for (int i = 0; i < 5; i++) {
			helper.runAfterDelay(i * 20, () -> poison(helper, again, 100, 0, true));
		}
		helper.runAfterDelay(50, () -> {
			assertLost(helper, target, 4);
			assertPoison(helper, target, target.getEffect(MobEffects.POISON).getDuration(), 0);
		});
		helper.runAfterDelay(90, () -> assertLost(helper, again, 3));
		helper.runAfterDelay(128, () -> {
			// 77 more ticks at level I.
			assertLost(helper, target, 4 + 3);
			helper.assertTrue(!target.hasEffect(MobEffects.POISON), "still poisoned");
			helper.succeed();
		});
	}

	/** Each dose hurts at its own speed and runs out by itself. */
	@GameTest(environment = "damagetypes_tests:poison_stacks", maxTicks = 170)
	public void poisonStacks(GameTestHelper helper) {
		LivingEntity cow = spawn(helper, "iron_golem");
		poison(helper, cow, 50, 1, true);
		poison(helper, cow, 150, 0, true);
		poison(helper, cow, 100, 0, true);
		assertPoison(helper, cow, 50, 1);
		helper.assertValueEqual(Poison.doses(helper.getLevel(), cow), 3, "doses");
		LivingEntity cured = spawn(helper, "iron_golem");
		poison(helper, cured, 150, 0, true);
		poison(helper, cured, 150, 0, true);
		cured.removeEffect(MobEffects.POISON);
		helper.assertTrue(!cured.hasEffect(MobEffects.POISON), "a hidden poison was left");
		poison(helper, cured, 25, 0, true);
		helper.assertValueEqual(Poison.doses(helper.getLevel(), cured), 1, "doses after a cure");
		helper.runAfterDelay(55, () -> {
			// Level II hurts every 12 ticks.
			assertLost(helper, cow, 4 + 2 + 2);
			helper.assertValueEqual(cow.getEffect(MobEffects.POISON).getAmplifier(), 0, "level after the strongest ran out");
			helper.assertValueEqual(Poison.doses(helper.getLevel(), cow), 2, "doses left");
			assertLost(helper, cured, 1);
		});
		helper.runAfterDelay(160, () -> {
			assertLost(helper, cow, 4 + 6 + 4);
			helper.assertTrue(!cow.hasEffect(MobEffects.POISON), "still poisoned");
			helper.succeed();
		});
	}

	@GameTest(environment = "damagetypes_tests:poison_stacks", maxTicks = 60)
	public void poisonStacksUpToFiveDoses(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		for (int i = 0; i < 5; i++) {
			poison(helper, target, 100, 0, true);
		}
		poison(helper, target, 100, 0, false);
		poison(helper, target, 60, 0, false);
		// A higher level hurts instead of one of them.
		poison(helper, target, 60, 1, true);
		helper.assertValueEqual(Poison.doses(helper.getLevel(), target), 5, "doses");
		LivingEntity weak = spawn(helper, "cow");
		weak.setHealth(3);
		for (int i = 0; i < 5; i++) {
			poison(helper, weak, 100, 0, true);
		}
		helper.runAfterDelay(30, () -> {
			assertLost(helper, target, 4 + 2);
			helper.assertValueEqual(weak.getHealth(), 1F, "five doses at once killed or didn't hurt");
			helper.succeed();
		});
	}

	/** As in vanilla, no level hurts more than twice a second. */
	@GameTest(maxTicks = 60)
	public void highLevelsOfPoison(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		poison(helper, target, 40, 4, true);
		helper.runAfterDelay(45, () -> {
			assertLost(helper, target, 4);
			helper.succeed();
		});
	}

	@GameTest(environment = "damagetypes_tests:poison_stacks", maxTicks = 80)
	public void areasAreOneDoseOfPoison(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		poison(helper, target, 100, 0, true);
		AreaEffectCloud cloud = new AreaEffectCloud(helper.getLevel(), 0, 0, 0);
		for (int i = 0; i < 50; i++) {
			helper.runAfterDelay(i, () -> {
				Poison.keepPoisoned(target, 40, 0);
				target.addEffect(new MobEffectInstance(MobEffects.POISON, 40), cloud);
			});
		}
		helper.runAfterDelay(55, () -> {
			helper.assertValueEqual(Poison.doses(helper.getLevel(), target), 2, "doses");
			// Refreshing doesn't start its 25 ticks over.
			assertLost(helper, target, 4);
			helper.succeed();
		});
	}

	@GameTest(environment = "damagetypes_tests:poison_stacks", maxTicks = 60)
	public void dosesOfPoisonAreSaved(GameTestHelper helper) {
		LivingEntity target = spawn(helper, "iron_golem");
		for (int i = 0; i < 3; i++) {
			poison(helper, target, 200, 0, true);
		}
		ServerLevel level = helper.getLevel();
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		target.saveWithoutId(output);
		LivingEntity loaded = spawn(helper, "iron_golem");
		loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
		helper.assertValueEqual(Poison.doses(helper.getLevel(), loaded), 3, "doses after loading");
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

	@GameTest
	public void vanillaResistancesStay(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		DamageSources sources = level.damageSources();
		// Vanilla multiplies this by 5, and this mod's weakness to frost doesn't add to that.
		assertLoses(helper, still(helper, "blaze", 1), sources.freeze(), 1, 5);
		assertLoses(helper, still(helper, "blaze", 1), sources.lava(), 4, 0);
		LivingEntity witch = still(helper, "witch", 1);
		witch.hurtServer(level, sources.magic(), 10);
		assertLost(helper, witch, 1.5F);
		for (String type : new String[] {"spider", "zombie"}) {
			helper.assertTrue(!still(helper, type, 1).addEffect(new MobEffectInstance(MobEffects.POISON, 100)), type);
		}
		helper.succeed();
	}

	/** Alone in its batch, because the settings are for the whole server. */
	@GameTest(environment = "damagetypes_tests:settings")
	public void settingsChangeResistances(GameTestHelper helper) throws IOException {
		ServerLevel level = helper.getLevel();
		DamageSources sources = level.damageSources();
		Path config = Files.createTempDirectory("damagetypes");
		Path file = config.resolve("damagetypes/mob_resistances.json");
		MobResistances.load(level.getServer(), config);
		helper.assertTrue(MobResistances.get(type("blaze"), DamageKind.FIRE) == null, "the new file should be empty");
		String defaults = Files.readString(config.resolve("damagetypes/default_mob_resistances.json"));
		for (String line : new String[] {"\"minecraft:blaze\": { \"fire\": 100, \"frost\": -100 }",
				"\"minecraft:witch\": { \"arcane\": 85 }", "\"minecraft:spider\": { \"poison_duration\": 100 }",
				"\"minecraft:nautilus\": { \"poison_duration\": 100 }"}) {
			helper.assertTrue(defaults.contains(line), "missing in the defaults: " + line + "\n" + defaults);
		}
		helper.assertTrue(!defaults.contains("minecraft:sheep"), "sheep have no resistances");

		Files.writeString(file, """
				// A comment
				{
					"minecraft:blaze": { "fire": 50, "frost": 0 },
					"minecraft:sheep": { "fire": 100, "physical": -100, "chaos": 100, "frost": "a lot" },
					"minecraft:witch": { "arcane": 50 },
					"minecraft:spider": { "poison_duration": 50 },
					"minecraft:zombie": { "fire": 25 },
					"#minecraft:undead": { "poison_duration": 0, "fire": 75 },
					"minecraft:chicken": { "poison_duration": 100 },
					"othermod:missing": { "fire": 100 },
					"#othermod:missing": { "fire": 100 }
				}
				""");
		MobResistances.load(level.getServer(), config);
		try {
			LivingEntity blaze = still(helper, "blaze", 1);
			helper.assertTrue(!blaze.fireImmune(), "blaze still immune to fire");
			assertLoses(helper, blaze, sources.lava(), 4, 2);
			assertLoses(helper, still(helper, "blaze", 1), DamageKind.FROST.source(level), 4, 4);
			assertLoses(helper, still(helper, "blaze", 1), sources.freeze(), 4, 4);
			LivingEntity sheep = still(helper, "sheep", 1);
			helper.assertTrue(sheep.fireImmune(), "sheep not immune to fire");
			assertLoses(helper, sheep, sources.onFire(), 2, 0);
			assertLoses(helper, sheep, sources.cactus(), 1, 2);
			assertLoses(helper, still(helper, "sheep", 1), DamageKind.CHAOS.source(level), 4, 4);
			assertLoses(helper, still(helper, "sheep", 1), DamageKind.FROST.source(level), 4, 4);
			assertLoses(helper, still(helper, "witch", 1), sources.magic(), 10, 5);
			// Its own entry wins over the tag's, whatever the order.
			assertLoses(helper, still(helper, "zombie", 1), sources.onFire(), 4, 3);
			assertLoses(helper, still(helper, "skeleton", 1), sources.onFire(), 4, 1);
			MobEffectInstance poison = new MobEffectInstance(MobEffects.POISON, 100);
			LivingEntity spider = still(helper, "spider", 1);
			helper.assertTrue(spider.addEffect(poison), "spider can't be poisoned");
			helper.assertValueEqual(spider.getEffect(MobEffects.POISON).getDuration(), 50, "duration");
			helper.assertTrue(still(helper, "zombie", 1).addEffect(poison), "zombie can't be poisoned");
			helper.assertTrue(!still(helper, "chicken", 1).addEffect(poison), "chicken can be poisoned");
			helper.assertTrue(defaults.equals(Files.readString(config.resolve("damagetypes/default_mob_resistances.json"))),
					"the defaults changed with the settings");

			Files.writeString(file, "{ oops");
			MobResistances.load(level.getServer(), config);
			helper.assertTrue(still(helper, "blaze", 1).fireImmune(), "a broken file should mean defaults");
			helper.assertValueEqual(Files.readString(file), "{ oops", "a broken file should be kept");
		} finally {
			Files.delete(file);
			MobResistances.load(level.getServer(), config);
		}
		helper.succeed();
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

	/** Both husks hit something that can't die, and one of them is kept at half speed. */
	@GameTest(maxTicks = 260)
	@SuppressWarnings("unchecked")
	public void chillSlowsAttacks(GameTestHelper helper) {
		int[] hits = new int[2];
		for (int i = 0; i < 2; i++) {
			int index = i;
			Mob husk = helper.spawn((EntityType<? extends Mob>) type("husk"), 1, 2, 1 + 4 * i);
			LivingEntity target = helper.spawnWithNoFreeWill((EntityType<? extends Mob>) type("iron_golem"), 2, 2, 1 + 4 * i);
			husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
			husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
			if (i == 1) {
				husk.getAttribute(Frost.actionSpeed()).setBaseValue(0.5);
			}
			helper.onEachTick(() -> {
				husk.setTarget(target);
				if (target.getHealth() < target.getMaxHealth()) {
					hits[index]++;
					target.setHealth(target.getMaxHealth());
				}
			});
		}
		helper.runAfterDelay(240, () -> {
			helper.assertTrue(hits[0] >= 8 && hits[1] >= hits[0] * 0.35 && hits[1] <= hits[0] * 0.65,
					"hits: " + hits[0] + ", slowed: " + hits[1]);
			helper.succeed();
		});
	}

	@GameTest
	public void chillSlowsActions(GameTestHelper helper) {
		LivingEntity player = helper.makeMockPlayer(GameType.SURVIVAL);
		double speed = player.getAttributeValue(Attributes.ATTACK_SPEED);
		Frost.addChill(player, 50);
		helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.ATTACK_SPEED) - speed * 0.6) < 0.001, "attack speed");
		helper.assertTrue(Math.abs(player.getAttributeValue(Frost.actionSpeed()) - 0.6) < 0.001, "action speed");
		helper.succeed();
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

	@GameTest
	public void lightningDamageVaries(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = still(helper, "zombie", 1);
		attacker.getAttribute(Lightning.chainChance()).setBaseValue(0);
		float least = 100;
		float most = 0;
		for (int i = 0; i < 60; i++) {
			LivingEntity golem = still(helper, "iron_golem", 1);
			golem.hurtServer(level, DamageKind.LIGHTNING.source(level, attacker), 20);
			float lost = golem.getMaxHealth() - golem.getHealth();
			helper.assertTrue(lost >= 10 && lost <= 30, "dealt " + lost);
			least = Math.min(least, lost);
			most = Math.max(most, lost);
			golem.discard();
		}
		helper.assertTrue(least < 14 && most > 26, "only from " + least + " to " + most);
		LivingEntity golem = still(helper, "iron_golem", 1);
		golem.hurtServer(level, level.damageSources().lightningBolt(), 20);
		assertLost(helper, golem, 20);
		helper.assertTrue(!golem.hasEffect(Lightning.shockedEffect()), "a lightning bolt shocked");
		helper.succeed();
	}

	@GameTest
	public void shockAddsToTheNextDirectHit(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = lightningAttacker(helper);
		LivingEntity golem = still(helper, "iron_golem", 1);
		golem.hurtServer(level, DamageKind.LIGHTNING.source(level, attacker), 10);
		assertLost(helper, golem, 10);
		// Not used up by damage over time or a fall, nor by a hit that something else swallowed.
		golem.hurtServer(level, burn(level), 4);
		golem.hurtServer(level, DamageKind.LIGHTNING.source(level, attacker), 1);
		assertLost(helper, golem, 14);
		helper.assertTrue(golem.hasEffect(Lightning.shockedEffect()), "the shock was used up");
		golem.hurtServer(level, DamageKind.FROST.source(level, attacker), 8);
		assertLost(helper, golem, 24);
		helper.assertTrue(!golem.hasEffect(Lightning.shockedEffect()), "the shock wasn't used up");
		golem.hurtServer(level, DamageKind.CHAOS.source(level, attacker), 8);
		assertLost(helper, golem, 32);

		attacker.getAttribute(Lightning.shockStrength()).setBaseValue(100);
		Lightning.shock(golem, attacker);
		Lightning.shock(golem, null);
		golem.hurtServer(level, DamageKind.FIRE.source(level, attacker), 5);
		assertLost(helper, golem, 42);
		helper.succeed();
	}

	/** Five in a row, 2 blocks apart: each jump goes to the nearest that wasn't hit, and there are two. */
	@GameTest
	public void lightningChains(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Player player = lightningPlayer(helper);
		LivingEntity[] husks = new LivingEntity[5];
		for (int i = 0; i < husks.length; i++) {
			husks[i] = still(helper, "husk", 1 + 2 * i);
			husks[i].getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
			husks[i].getAttribute(Attributes.ARMOR).setBaseValue(0);
			husks[i].setHealth(100);
		}
		husks[0].hurtServer(level, DamageKind.LIGHTNING.source(level, player), 20);
		float[] expected = {20, 10, 5, 0, 0};
		for (int i = 0; i < husks.length; i++) {
			assertLost(helper, husks[i], expected[i]);
		}
		helper.assertTrue(husks[2].hasEffect(Lightning.shockedEffect()), "jumps should shock");

		player.getAttribute(Lightning.chainRange()).setBaseValue(1);
		husks[4].hurtServer(level, DamageKind.LIGHTNING.source(level, player), 20);
		assertLost(helper, husks[4], 20);
		assertLost(helper, husks[3], 0);
		helper.succeed();
	}

	@GameTest
	public void playersLightningJumpsToHostiles(GameTestHelper helper) {
		Player player = lightningPlayer(helper);
		for (String type : new String[] {"cow", "villager", "iron_golem", "enderman", "wolf", "armor_stand"}) {
			assertJumps(helper, player, type, other -> { }, false);
		}
		assertJumps(helper, player, "husk", other -> { }, true);
		assertJumps(helper, player, "creeper", other -> { }, true);
		assertJumps(helper, player, "enderman", other -> ((Mob) other).setTarget(player), true);
		assertJumps(helper, null, "husk", other -> { }, true);
		assertJumps(helper, null, "cow", other -> { }, false);
		helper.succeed();
	}

	@GameTest
	public void mobsLightningJumpsToWhatTheyAttack(GameTestHelper helper) {
		LivingEntity husk = lightningAttacker(helper);
		husk.getAttribute(Lightning.chainChance()).setBaseValue(100);
		assertJumps(helper, husk, "iron_golem", other -> { }, true);
		assertJumps(helper, husk, "cow", other -> { }, false);
		assertJumps(helper, husk, "husk", other -> { }, false);
		assertJumps(helper, husk, "cow", other -> ((Mob) husk).setTarget(other), true);
		helper.succeed();
	}

	/** Alone in its batch, because a game rule is for the whole world. */
	@GameTest(environment = "damagetypes_tests:chains_hit_anything")
	public void gameRuleLetsLightningJumpToAnything(GameTestHelper helper) {
		Player player = lightningPlayer(helper);
		assertJumps(helper, player, "cow", other -> { }, true);
		assertJumps(helper, player, "armor_stand", other -> { }, false);
		assertJumps(helper, player, "wolf", other -> ((TamableAnimal) other).setOwner(player), false);
		helper.succeed();
	}

	/** Hits a pig, and checks if the lightning jumps on to another mob. */
	private static void assertJumps(GameTestHelper helper, @Nullable LivingEntity attacker, String type,
			Consumer<LivingEntity> setUp, boolean expected) {
		ServerLevel level = helper.getLevel();
		LivingEntity other = (LivingEntity) helper.spawn(type(type), 2, 2, 1);
		setUp.accept(other);
		boolean jumped = false;
		// Without an attacker, it is up to chance.
		for (int i = 0; i < (attacker == null ? 60 : 1); i++) {
			LivingEntity pig = still(helper, "pig", 1);
			pig.hurtServer(level, attacker == null ? DamageKind.LIGHTNING.source(level)
					: DamageKind.LIGHTNING.source(level, attacker), 2);
			pig.discard();
			jumped |= other.hasEffect(Lightning.shockedEffect());
		}
		helper.assertTrue(jumped == expected, "jumped to " + type + ": " + jumped);
		other.discard();
	}

	/** Always deals exactly its damage, and always chains. */
	private static Player lightningPlayer(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.getAttribute(Lightning.minDamage()).setBaseValue(100);
		player.getAttribute(Lightning.maxDamage()).setBaseValue(100);
		player.getAttribute(Lightning.chainChance()).setBaseValue(100);
		return player;
	}

	/** Always deals exactly its damage, and never chains. */
	private static LivingEntity lightningAttacker(GameTestHelper helper) {
		LivingEntity attacker = still(helper, "zombie", 1);
		attacker.getAttribute(Lightning.minDamage()).setBaseValue(100);
		attacker.getAttribute(Lightning.maxDamage()).setBaseValue(100);
		attacker.getAttribute(Lightning.chainChance()).setBaseValue(0);
		return attacker;
	}

	@SuppressWarnings("unchecked")
	private static LivingEntity still(GameTestHelper helper, String type, int x) {
		return helper.spawnWithNoFreeWill((EntityType<? extends Mob>) type(type), x, 2, 1);
	}

	private static DamageSource burn(ServerLevel level) {
		return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ResourceKey.create(
				Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(DamageKind.MOD_ID, "burn"))));
	}

	@GameTest(maxTicks = 60)
	public void spiritDrains(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LivingEntity attacker = still(helper, "iron_golem", 1);
		attacker.setHealth(50);
		LivingEntity[] cows = {still(helper, "cow", 1), still(helper, "cow", 2), still(helper, "cow", 1)};
		// Heals 20% of what it takes, which is only half with a resistance.
		cows[0].getAttribute(Resistances.attribute(DamageKind.SPIRIT)).setBaseValue(50);
		cows[0].hurtServer(level, DamageKind.SPIRIT.source(level, attacker), 8);
		assertLost(helper, cows[0], 4);
		assertHealth(helper, attacker, 50.8F);
		// 2 a second at most, from all targets together, so only 6 more damage now.
		cows[1].hurtServer(level, DamageKind.SPIRIT.source(level, attacker), 1000);
		assertLost(helper, cows[1], 6);
		assertHealth(helper, attacker, 52);
		cows[2].hurtServer(level, DamageKind.SPIRIT.source(level, attacker), 5);
		assertLost(helper, cows[2], 0);
		helper.runAfterDelay(21, () -> {
			for (String type : new String[] {"zombie", "iron_golem"}) {
				LivingEntity undrainable = still(helper, type, 2);
				undrainable.hurtServer(level, DamageKind.SPIRIT.source(level, attacker), 5);
				assertLost(helper, undrainable, 0);
			}
			cows[2].hurtServer(level, level.damageSources().mobAttack(attacker), 5);
			assertHealth(helper, attacker, 52);

			attacker.getAttribute(Spirit.drain()).setBaseValue(100);
			attacker.getAttribute(Spirit.drainLimit()).setBaseValue(4);
			still(helper, "cow", 2).hurtServer(level, DamageKind.SPIRIT.source(level, attacker), 3);
			assertHealth(helper, attacker, 55);
			// Only misses half a heart, and the rest of an attack still lands.
			attacker.setHealth(attacker.getMaxHealth() - 0.5F);
			LivingEntity cow = still(helper, "cow", 2);
			cow.hurtServer(level, level.damageSources().mobAttack(attacker), 2);
			cow.hurtServer(level, DamageKind.SPIRIT.extra(level, attacker), 3);
			assertLost(helper, cow, 2.5F);
			assertHealth(helper, attacker, attacker.getMaxHealth());
			cow.hurtServer(level, DamageKind.SPIRIT.source(level), 1);
			assertLost(helper, cow, 3.5F);
			helper.succeed();
		});
	}

	private static void assertHealth(GameTestHelper helper, LivingEntity entity, float health) {
		helper.assertTrue(Math.abs(entity.getHealth() - health) < 0.01, "expected " + health + " health, got " + entity.getHealth());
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
		float lost = target.getMaxHealth() - target.getHealth();
		helper.assertTrue(Math.abs(lost - expected) < 0.01, "expected " + expected + " health lost, got " + lost);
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
		float lost = before - target.getHealth();
		if (source.is(DamageKind.LIGHTNING.tag())) {
			helper.assertTrue(lost >= expected * 0.5F && lost <= expected * 1.5F, target + " lost " + lost + " to " + source);
		} else {
			helper.assertValueEqual(lost, expected, target + " health lost to " + source);
		}
	}
}
