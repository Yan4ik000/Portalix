package dev.portalix.client.carry;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.portal.entity.PortalBodyPose;
import dev.portalix.client.portal.entity.PortalEntitySlice;
import java.util.function.ToIntBiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

final class CarriedBlockLight {
  static final class Frame {
    private final CarriedBlock entity;
    private final Vec3 origin;
    private final Matrix4f rotation;
    private final ToIntBiFunction<LightLayer, BlockPos> brightness;

    Frame(CarriedBlock entity, Vec3 origin, @Nullable Quaternionf orientation,
        @Nullable Matrix4f turn, @Nullable PortalEntitySlice slice) {
      this.entity = entity;
      this.origin = origin;
      if (orientation == null || orientation.equals(new Quaternionf(), 1e-6F)) rotation = turn;
      else {
        rotation = new Matrix4f().rotation(orientation);
        if (turn != null) rotation.mul(turn);
      }
      brightness = PortalBodyPose.blockLighting(entity.level(), slice);
    }

    Vec3 center(int index) {
      return partCenter(origin, CarriedBlockHandoff.offset(entity, index), rotation);
    }

    CarriedBlockLight model(int index) {
      return new CarriedBlockLight(brightness, CarriedBlockHandoff.modelCell(entity, index), center(index), rotation);
    }

    int detail(int index) {
      int packed = atCenter(brightness, center(index));
      // Vanilla chests and block-entity beds combine both halves in the same world view.
      if (entity.parts() == 1) return packed;
      return combine(packed, atCenter(brightness, center(1 - index)));
    }
  }

  static Vec3 partCenter(Vec3 origin, Vec3 offset, @Nullable Matrix4f rotation) {
    var center = offset.add(0, .5, 0);
    if (rotation == null) return origin.add(center);
    var rotated = rotation.transformDirection(center.toVector3f());
    return origin.add(rotated.x, rotated.y, rotated.z);
  }

  static int combine(int a, int b) {
    return Math.max(a & 0xF0, b & 0xF0) | Math.max(a & 0xF00000, b & 0xF00000);
  }

  final BlockPos base;
  private final Matrix4f rotation;
  private final double dx;
  private final double dy;
  private final double dz;
  private final int radius;
  private final int stride;
  private final byte[] block;
  private final byte[] sky;

  CarriedBlockLight(ToIntBiFunction<LightLayer, BlockPos> brightness, BlockPos base, Vec3 center,
      @Nullable Matrix4f rotation) {
    this(brightness, base, center, rotation, rotation == null ? 1 : 2);
  }

  static int atCenter(ToIntBiFunction<LightLayer, BlockPos> brightness, Vec3 center) {
    var light = new CarriedBlockLight(brightness, BlockPos.containing(center), center, null, 0);
    return light.brightness(LightLayer.BLOCK, light.base) << 4
        | light.brightness(LightLayer.SKY, light.base) << 20;
  }

  private CarriedBlockLight(
      ToIntBiFunction<LightLayer, BlockPos> brightness, BlockPos base, Vec3 center,
      @Nullable Matrix4f rotation, int radius) {
    this.base = base;
    this.rotation = rotation;
    // Keep the model's offsets and random seed fixed, sampling the actual world
    // around its moving center. Rotated AO corners reach sqrt(3) cells away.
    var sample = BlockPos.containing(center.x - .5, center.y - .5, center.z - .5);
    dx = center.x - .5 - sample.getX();
    dy = center.y - .5 - sample.getY();
    dz = center.z - .5 - sample.getZ();
    this.radius = radius;
    stride = 2 * radius + 2;
    block = new byte[stride * stride * stride];
    sky = new byte[block.length];
    var pos = new BlockPos.MutableBlockPos();
    int index = 0;
    for (int k = -radius; k <= radius + 1; k++) {
      for (int j = -radius; j <= radius + 1; j++) {
        for (int i = -radius; i <= radius + 1; i++) {
          pos.setWithOffset(sample, i, j, k);
          block[index] = (byte) brightness.applyAsInt(LightLayer.BLOCK, pos);
          sky[index] = (byte) brightness.applyAsInt(LightLayer.SKY, pos);
          index++;
        }
      }
    }
  }

  int brightness(LightLayer layer, BlockPos pos) {
    int x = pos.getX() - base.getX();
    int y = pos.getY() - base.getY();
    int z = pos.getZ() - base.getZ();
    double fx = dx, fy = dy, fz = dz;
    if (rotation != null) {
      fx += rotation.m00() * x + rotation.m10() * y + rotation.m20() * z;
      fy += rotation.m01() * x + rotation.m11() * y + rotation.m21() * z;
      fz += rotation.m02() * x + rotation.m12() * y + rotation.m22() * z;
      x = Mth.floor(fx);
      y = Mth.floor(fy);
      z = Mth.floor(fz);
      fx -= x;
      fy -= y;
      fz -= z;
    }
    int near = x + radius + stride * (y + radius + stride * (z + radius));
    int far = near + stride * stride;
    byte[] values = layer == LightLayer.BLOCK ? block : sky;
    return (int) Math.round(Mth.lerp3(fx, fy, fz,
        values[near], values[near + 1], values[near + stride], values[near + stride + 1],
        values[far], values[far + 1], values[far + stride], values[far + stride + 1]));
  }
}
