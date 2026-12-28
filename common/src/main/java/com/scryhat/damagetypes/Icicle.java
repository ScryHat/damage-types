package com.scryhat.damagetypes;

import com.mojang.math.Transformation;
import com.scryhat.damagetypes.mixin.BlockDisplayInvoker;
import com.scryhat.damagetypes.mixin.DisplayInvoker;
import java.util.function.BooleanSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Icicles that grow out of the ground around something, just for show. They are vanilla block displays, so clients need
 * nothing for them, and they are never saved with the world.
 */
public class Icicle extends Display.BlockDisplay {
	private static final int COUNT = 8;
	private static final int GROW_TICKS = 4;

	private final Transformation grown;
	private final Entity around;
	private final BooleanSupplier stays;

	private Icicle(ServerLevel level, Entity around, Block block, Transformation grown, BooleanSupplier stays) {
		super(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("block_display")), level);
		this.grown = grown;
		this.around = around;
		this.stays = stays;
		setPos(around.position());
		((BlockDisplayInvoker) this).damagetypes$setBlockState(block.defaultBlockState());
		((DisplayInvoker) this).damagetypes$setTransformation(new Transformation(new Vector3f(grown.translation()),
				new Quaternionf(grown.leftRotation()), new Vector3f(grown.scale()).mul(1, 0.05F, 1), new Quaternionf()));
		((DisplayInvoker) this).damagetypes$setMoveDuration(1);
	}

	/** Grows a ring of icicles around the feet of an entity. It moves with the entity, and is there while {@code stays}
	 * is true and the entity is in the world. */
	public static void surround(ServerLevel level, Entity entity, BooleanSupplier stays) {
		RandomSource random = entity.getRandom();
		float radius = entity.getBbWidth() * 0.5F + 0.1F;
		float height = Math.clamp(entity.getBbHeight() * 0.45F, 0.4F, 2.5F);
		for (int i = 0; i < COUNT; i++) {
			float around = (i + random.nextFloat() * 0.5F) * (float) (2 * Math.PI) / COUNT;
			float lean = 0.25F + random.nextFloat() * 0.35F;
			float tall = height * (0.6F + random.nextFloat() * 0.5F);
			// Leans outwards. Blocks in each other, longer the thinner they are, make a point.
			Quaternionf rotation = new Quaternionf().rotateY(around).rotateX(lean);
			Vector3f foot = new Vector3f(0, -0.05F, radius).rotateY(around);
			add(level, entity, Blocks.PACKED_ICE, foot, rotation, tall * 0.3F, tall * 0.4F, stays);
			add(level, entity, Blocks.PACKED_ICE, foot, rotation, tall * 0.21F, tall * 0.72F, stays);
			add(level, entity, Blocks.PACKED_ICE, foot, rotation, tall * 0.1F, tall, stays);
		}
		for (int i = 0; i < 2; i++) {
			add(level, entity, Blocks.SNOW_BLOCK, new Vector3f(),
					new Quaternionf().rotateY(i * (float) Math.PI / 4 + random.nextFloat() * 0.3F),
					radius * 2 + 0.3F, 0.02F + 0.005F * i, stays);
		}
	}

	private static void add(ServerLevel level, Entity entity, Block block, Vector3f foot, Quaternionf rotation,
			float width, float height, BooleanSupplier stays) {
		// Blocks are drawn from their corner.
		Vector3f corner = new Vector3f(-width / 2, 0, -width / 2).rotate(rotation).add(foot);
		level.addFreshEntity(new Icicle(level, entity, block,
				new Transformation(corner, rotation, new Vector3f(width, height, width), new Quaternionf()), stays));
	}

	@Override
	public void tick() {
		super.tick();
		if (around.isRemoved() || around.level() != level() || !stays.getAsBoolean()) {
			discard();
			return;
		}
		setPos(around.position());
		if (tickCount == 2) {
			DisplayInvoker display = (DisplayInvoker) this;
			display.damagetypes$setInterpolationDuration(GROW_TICKS);
			display.damagetypes$setInterpolationDelay(0);
			display.damagetypes$setTransformation(grown);
		}
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
