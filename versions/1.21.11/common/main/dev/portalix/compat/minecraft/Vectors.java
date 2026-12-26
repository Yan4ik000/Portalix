package dev.portalix.compat.minecraft;

import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

public final class Vectors {
  public static final StreamCodec<FriendlyByteBuf, Vec3> STREAM_CODEC = Vec3.STREAM_CODEC.cast();
  public static final Vec3 X_AXIS = Vec3.X_AXIS;
  public static final Vec3 Y_AXIS = Vec3.Y_AXIS;
  public static final Vec3 Z_AXIS = Vec3.Z_AXIS;

  private Vectors() {}

  public static boolean isFinite(Vec3 vector) {
    return vector.isFinite();
  }

  public static Vec3 unit(Direction direction) {
    return Vec3.atLowerCornerOf(direction.getUnitVec3i());
  }

  public static Direction nearestDirection(Vec3 vector) {
    return Direction.getApproximateNearest(vector);
  }
}
