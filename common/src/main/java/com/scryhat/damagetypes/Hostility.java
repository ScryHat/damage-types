package com.scryhat.damagetypes;

import com.scryhat.damagetypes.mixin.MobAccessor;
import com.scryhat.damagetypes.mixin.TargetGoalAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Who is whose enemy. */
final class Hostility {
	private Hostility() {
	}

	/**
	 * Whether the target is hostile to a player, or something that a mob would attack. Pets go by their owner, and without an
	 * attacker it is about players in general.
	 */
	static boolean isEnemy(ServerLevel level, @Nullable Entity attacker, LivingEntity target) {
		if (attacker instanceof OwnableEntity pet && pet.getOwner() != null) {
			return isEnemy(level, pet.getOwner(), target);
		}
		if (target instanceof Mob mob && mob.getTarget() != null && mob.getTarget() == attacker) {
			return true;
		}
		return attacker instanceof Mob mob ? wouldAttack(level, mob, target)
				: isHostile(level, target, attacker instanceof Player player ? player : null);
	}

	/** Neutral mobs, such as Endermen, are only hostile to who they are angry at. */
	private static boolean isHostile(ServerLevel level, LivingEntity target, @Nullable Player player) {
		return target instanceof NeutralMob neutral ? player != null && neutral.isAngryAt(player, level)
				: target instanceof Enemy;
	}

	private static boolean wouldAttack(ServerLevel level, Mob mob, LivingEntity target) {
		if (mob.getTarget() == target || target instanceof Player player && isHostile(level, mob, player)) {
			return true;
		}
		return ((MobAccessor) mob).damagetypes$targetSelector().getAvailableGoals().stream()
				.anyMatch(goal -> goal.getGoal() instanceof TargetGoalAccessor attacks
						&& attacks.damagetypes$targetType().isInstance(target)
						&& attacks.damagetypes$conditions().test(level, mob, target));
	}
}
