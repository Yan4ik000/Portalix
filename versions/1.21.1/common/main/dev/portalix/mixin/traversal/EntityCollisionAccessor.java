package dev.portalix.mixin.traversal;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityCollisionAccessor {
  @Invoker("onInsideBlock")
  void portalix$onInsideBlock(BlockState state);

  @Invoker("collide")
  Vec3 portalix$collide(Vec3 displacement);

  @Invoker("limitPistonMovement")
  Vec3 portalix$limitPistonMovement(Vec3 displacement);
}
