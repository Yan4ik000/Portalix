package dev.portalix.client.portal.entity;

import com.google.common.collect.MapMaker;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.carry.CarriedBlockHandoff;
import dev.portalix.client.compat.minecraft.MinecraftEntityMotion;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.geometry.PortalAperture;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntBiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** The model's attitude in its visible space, shared by both clipped views. */
public final class PortalBodyPose {
  // A new tracking lifetime can reuse the same numeric Entity ID and restart tickCount.
  private static final Map<Entity, PortalBodyPose> poses = new MapMaker().weakKeys().makeMap();
  private static final double TURN_TICKS = 4;
  private final Quaternionf attitude = new Quaternionf();
  private double progress;
  private double crossedAt = Double.NEGATIVE_INFINITY;

  private PortalBodyPose() {}

  public static void crossed(Entity entity, PortalLink link) {
    var pose = poses.get(entity);
    if (pose == null) {
      if (!(entity instanceof CarriedBlock)) return;
      // The previous frame may never have seen the block touch the aperture.
      pose = new PortalBodyPose();
      pose.attitude.set(upright(entity, 1));
      poses.put(entity, pose);
    }
    // Carry the actual displayed attitude through the seam, including a partial
    // turn if a second crossing happens before the first turn finishes.
    pose.attitude.premul(link.transform().rotation()).normalize();
    pose.progress = 0;
    pose.crossedAt = entity.tickCount + (double) PortalixClient.partialTick();
  }

  public static AABB blockBounds(AABB hull) {
    // The thin axis of a door can face the exit while its long axis is still
    // rotating through the plane. Bound the rotating corners around their shared pivot.
    var model = CarriedBlock.modelBounds(hull);
    double diameter = Math.hypot(Math.hypot(model.getXsize(), model.getZsize()), model.getYsize());
    return AABB.ofSize(hull.getCenter(), diameter, diameter, diameter);
  }

  public static double pivotHeight(Entity entity) {
    return entity instanceof CarriedBlock || entity instanceof LivingEntity || entity instanceof VehicleEntity
        ? entity.getBbHeight() * .5 : 0;
  }

  // Match the upright orientation the server will send for the visible side.
  // The tilt through the aperture is already part of the animated attitude.
  public static Quaternionf uprightRotation(Entity entity, List<PortalLink> route) {
    if (entity instanceof CarriedBlock block) {
      int steps = 0;
      for (var link : route) steps += block.portalSteps(link);
      return new Quaternionf().rotationY((float) Math.toRadians(-90 * steps));
    }
    float start = entity instanceof LivingEntity living ? living.yBodyRot : entity.getYRot();
    float yaw = start;
    for (var link : route) yaw = PortalLookAngles.transform(link.transform(), yaw, 0).yaw();
    return new Quaternionf().rotationY((float) Math.toRadians(MinecraftEntityMotion.modelYaw(entity, yaw - start)));
  }

  static @Nullable Quaternionf rotation(Entity entity, float partial, @Nullable Quaternionf cart) {
    if (entity instanceof CarriedBlock block && CarriedBlockHandoff.gridCenter(block) != null) return null;
    var frame = PortalixClient.carryController().renderRotation(entity, partial);
    if (pivotHeight(entity) == 0 || entity == Minecraft.getInstance().getCameraEntity()) return frame;
    var pose = poses.get(entity);
    double now = entity.tickCount + (double) partial;
    if (frame == null && !PortalEntityScenes.isManaged(entity) && (pose == null || now >= pose.crossedAt + TURN_TICKS)) {
      if (pose != null) poses.remove(entity);
      return frame;
    }
    if (pose == null) {
      pose = new PortalBodyPose();
      poses.put(entity, pose);
    }
    var upright = cart != null ? cart : upright(entity, partial);
    var target = frame == null ? upright : new Quaternionf(frame).mul(upright);
    double t = Math.clamp((now - pose.crossedAt) / TURN_TICKS, 0, 1);
    if (t >= 1) {
      pose.attitude.set(target);
      return frame;
    }
    // Vanilla can change the cart's pitch and yaw while it is in flight.
    // Advance only the remaining arc, once even if multiple views draw this frame.
    double progress = t * t * (3 - 2 * t);
    if (progress > pose.progress) {
      pose.attitude.slerp(target, (float) ((progress - pose.progress) / (1 - pose.progress))).normalize();
      pose.progress = progress;
    }
    return new Quaternionf(pose.attitude).div(upright).normalize();
  }

  private static Quaternionf upright(Entity entity, float partial) {
    // The block renderer already animates the holder's 90-degree turns.
    float yaw = entity instanceof CarriedBlock block ? block.portalTurns() * 90
        : entity instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot)
        : Mth.rotLerp(partial, entity.yRotO, entity.getYRot());
    return new Quaternionf().rotationY((float) Math.toRadians(-yaw));
  }

  public static Vec3 origin(Vec3 feet, float height, @Nullable Quaternionf rotation) {
    if (rotation == null) return feet;
    float half = height * .5f;
    var axis = rotation.transform(0, half, 0, new Vector3f());
    return feet.add(-axis.x, half - axis.y, -axis.z);
  }

  static Vec3 lightProbe(Entity entity, Vec3 feet, @Nullable Quaternionf rotation) {
    var offset = entity.getLightProbePosition(1).subtract(entity.position());
    if (rotation == null) return feet.add(offset);
    var local = rotation.transform(offset.toVector3f());
    return origin(feet, entity.getBbHeight(), rotation).add(local.x, local.y, local.z);
  }

  public static BlockPos lightPosition(PortalEntitySlice slice, Vec3 probe) {
    return BlockPos.containing(lightPoint(slice.portal(), slice.position(probe)));
  }

  public static ToIntBiFunction<LightLayer, BlockPos> blockLighting(Level level, @Nullable PortalEntitySlice slice) {
    if (slice == null || slice.portal() == null) return level::getBrightness;
    var portal = slice.portal();
    // AO probes reach past the visible model. In a one-cell passage, turning
    // the model can put them inside the opposite portal's backing wall too.
    var other = oppositeOpening(PortalTopology.intersecting(level, slice.bounds()), portal, slice.anchor());
    return (layer, pos) -> {
      var point = lightPoint(portal, Vec3.atCenterOf(pos));
      if (other != null) point = lightPoint(other.entrance().endpoint(), point);
      return level.getBrightness(layer, BlockPos.containing(point));
    };
  }

  static @Nullable PortalLink oppositeOpening(List<PortalLink> candidates, PortalEndpoint first, Vec3 joint) {
    if (!PortalAperture.containsPassage(first, joint)
        || PortalAperture.signedDistance(first, joint) >= 1) return null;
    for (var candidate : candidates) {
      var other = candidate.entrance().endpoint();
      if (first.normal().dot(other.normal()) > -1 + PortalAperture.PLANE_EPSILON) continue;
      double distance = PortalAperture.signedDistance(other, joint);
      if (distance >= 0 && distance < 1 && PortalAperture.containsPassage(other, joint)) return candidate;
    }
    return null;
  }

  private static Vec3 lightPoint(@Nullable PortalEndpoint portal, Vec3 point) {
    if (portal != null) {
      // The hidden part of the model occupies the backing wall in this view.
      double distance = PortalAperture.signedDistance(portal, point);
      if (distance < .001) point = point.add(portal.normal().scale(.001 - distance));
    }
    return point;
  }

  public static void clear() {
    poses.clear();
  }

  public static void reset(Entity entity) {
    poses.remove(entity);
  }
}
