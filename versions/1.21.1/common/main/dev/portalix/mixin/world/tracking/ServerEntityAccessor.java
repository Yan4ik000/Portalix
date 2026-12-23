package dev.portalix.mixin.world.tracking;

import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerEntity.class)
public interface ServerEntityAccessor {
  @Accessor("positionCodec")
  VecDeltaCodec portalix$positionCodec();

  @Accessor("lastSentMovement")
  void portalix$lastSentMovement(Vec3 velocity);
}
