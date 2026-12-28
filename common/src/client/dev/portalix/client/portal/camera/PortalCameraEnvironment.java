package dev.portalix.client.portal.camera;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.minecraft.MinecraftCamera;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.geometry.PortalAperture;
import dev.portalix.portal.geometry.PortalEllipse;
import dev.portalix.portal.query.PortalRaycast;
import dev.portalix.portal.traversal.PortalCollisionWorld;
import dev.portalix.portal.traversal.PortalEntityMovement;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class PortalCameraEnvironment {
  private PortalCameraEnvironment() {}

  public static boolean applies(Player player) {
    var camera = MinecraftRenderAccess.camera(Minecraft.getInstance());
    if (MinecraftCamera.entity(camera) != player) return false;
    if (PortalCameraController.active()) return true;
    var bounds = player.getBoundingBox().inflate(PortalAperture.RIM_THICKNESS);
    return PortalTopology.links(player.level()).stream()
        .anyMatch(
            link ->
                PortalEntityMovement.canTraverse(player, link)
                    && (PortalAperture.touches(link.entrance().endpoint(), bounds)
                        || insideOpening(link, MinecraftCamera.position(camera))));
  }

  public static List<PortalLink> samplingLinks(Camera camera) {
    if (!(MinecraftCamera.entity(camera) instanceof Player player) || !applies(player)) return List.of();
    return PortalTopology.links(player.level()).stream()
        .filter(candidate -> PortalEntityMovement.canTraverse(player, candidate))
        .toList();
  }

  public record BlockingBlock(BlockState state, BlockPos position) {}

  @FunctionalInterface
  public interface ViewBlocking {
    boolean test(BlockState state, BlockPos position, Vec3 eye);
  }

  public static BlockingBlock blockingBlock(Player player, ViewBlocking viewBlocking) {
    if (player.noPhysics) return null;
    var camera = MinecraftRenderAccess.camera(Minecraft.getInstance());
    Vec3 eye = MinecraftCamera.position(camera);
    BlockPos block = BlockPos.containing(eye);
    BlockState state = player.level().getBlockState(block);
    if (state.getRenderShape() == RenderShape.INVISIBLE
        || !viewBlocking.test(state, block, eye)) return null;
    var opening =
        samplingLinks(camera).stream()
            .filter(link -> insideOpening(link, eye))
            .min(
                Comparator.comparingDouble(
                    link -> -PortalAperture.signedDistance(link.entrance().endpoint(), eye)));
    if (opening.isPresent()
        && !PortalCollisionWorld.query(
                player,
                opening.orElseThrow(),
                new AABB(eye, eye).inflate(PortalAperture.PLANE_EPSILON))
            .contains(eye)) return null;
    return new BlockingBlock(state, block);
  }

  private static boolean insideOpening(PortalLink link, Vec3 point) {
    var portal = link.entrance().endpoint();
    double depth = PortalAperture.signedDistance(portal, point);
    return depth <= 0
        && depth >= -PortalAperture.CAVITY_DEPTH
        && PortalAperture.containsPassage(portal, point);
  }

  public static Vec3 sample(Vec3 eye, Vec3 point, List<PortalLink> links) {
    return PortalRaycast.cast(
            eye,
            point.subtract(eye),
            links,
            link -> true,
            (from, to) -> BlockHitResult.miss(to, Direction.NORTH, BlockPos.containing(to)))
        .hit()
        .getLocation();
  }

  public static Vec3 exitSample(PortalEndpoint exit, Vec3 position) {
    if (PortalAperture.signedDistance(exit, position) >= 0) return position;
    Vec3 relative = position.subtract(exit.center());
    double x = Math.clamp(relative.dot(exit.right()), -exit.width() / 2, exit.width() / 2);
    double y = Math.clamp(relative.dot(exit.up()), -exit.height() / 2, exit.height() / 2);
    Vec3 sample = exit.center().add(exit.right().scale(x)).add(exit.up().scale(y)).add(exit.normal().scale(.001));
    return exit.normal().y == 1 ? new PortalEllipse(exit, 0).project(sample) : sample;
  }

  public static FogType nearPlaneFog(BlockGetter level, Vec3 eye, PortalEndpoint exit, Camera.NearPlane plane) {
    for (var offset :
        List.of(
            plane.getPointOnPlane(0, 0),
            plane.getTopLeft(),
            plane.getTopRight(),
            plane.getBottomLeft(),
            plane.getBottomRight())) {
      Vec3 point = eye.add(offset);
      if (PortalAperture.signedDistance(exit, point) < 0) continue;
      var pos = BlockPos.containing(point);
      var sample = level.getFluidState(pos);
      if (sample.is(FluidTags.LAVA) && point.y <= pos.getY() + sample.getHeight(level, pos)) return FogType.LAVA;
      if (level.getBlockState(pos).is(Blocks.POWDER_SNOW)) return FogType.POWDER_SNOW;
    }
    return FogType.NONE;
  }

  public static boolean eyeInFluid(Player player, TagKey<Fluid> tag) {
    return inFluidAt(player.level(), MinecraftCamera.position(Minecraft.getInstance()), tag);
  }

  public static boolean inFluidAt(BlockGetter level, Vec3 eye, TagKey<Fluid> tag) {
    var fluid = fluidAt(level, eye);
    return !fluid.isEmpty() && fluid.is(tag);
  }

  public static FluidState cameraFluid(Minecraft client) {
    return fluidAt(client.level, MinecraftCamera.position(client));
  }

  private static FluidState fluidAt(BlockGetter level, Vec3 eye) {
    BlockPos block = BlockPos.containing(eye);
    var fluid = level.getFluidState(block);
    return !fluid.isEmpty() && eye.y < block.getY() + fluid.getHeight(level, block)
        ? fluid
        : Fluids.EMPTY.defaultFluidState();
  }
}
