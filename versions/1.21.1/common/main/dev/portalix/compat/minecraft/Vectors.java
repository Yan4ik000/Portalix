package dev.portalix.compat.minecraft;

import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

public final class Vectors {
  public static final StreamCodec<FriendlyByteBuf, Vec3> STREAM_CODEC =
      StreamCodec.of(FriendlyByteBuf::writeVec3, FriendlyByteBuf::readVec3);
  public static final Vec3 X_AXIS = new Vec3(1, 0, 0);
  public static final Vec3 Y_AXIS = new Vec3(0, 1, 0);
  public static final Vec3 Z_AXIS = new Vec3(0, 0, 1);

  private Vectors() {}

  public static boolean isFinite(Vec3 vector) {
    return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
  }

  public static Vec3 unit(Direction direction) {
    return Vec3.atLowerCornerOf(direction.getNormal());
  }

  public static Direction nearestDirection(Vec3 vector) {
    return Direction.getNearest(vector);
  }
}
