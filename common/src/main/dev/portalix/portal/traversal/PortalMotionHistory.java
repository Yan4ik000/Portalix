package dev.portalix.portal.traversal;

import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.camera.PortalCameraCorrections;
import dev.portalix.portal.traversal.PortalEntityMovement.Crossing;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class PortalMotionHistory {
  private PortalMotionHistory() {}

  public static Vec3 rebase(Entity entity, PortalLink link, Vec3 before, Vec3 after,
      Vec3 tickFeet, double tickStart, double fraction) {
    Vec3 renderFeet = EntityMotion.previousRenderPosition(entity);
    Vec3 previous = fraction == 0 ? after : PortalCameraCorrections.transformEarlier(
        tickFeet, tickStart, tickStart + fraction, link, before, after);
    Vec3 rendered = fraction == 0 ? after : PortalCameraCorrections.transformEarlier(
        renderFeet, 0, fraction, link, before, after);
    setPreviousPositions(entity, previous, rendered);
    return renderFeet;
  }

  public static void receiveCrossing(Entity entity, Crossing crossing) {
    PortalPassagePose.set(entity, crossing.poseScale());
    entity.setPos(crossing.afterFeet());
    Vec3 previous = crossing.moveFraction() == 0 ? crossing.afterFeet()
        : PortalCameraCorrections.transformEarlier(crossing.previousFeet(), 0,
            crossing.moveFraction(), crossing.link(), crossing.beforeFeet(), crossing.afterFeet());
    setPreviousPositions(entity, previous, previous);
  }

  public static void applyRotation(Entity entity, float yaw, float pitch, float head, float body) {
    entity.setYRot(yaw);
    entity.yRotO = yaw;
    entity.setXRot(pitch);
    entity.xRotO = pitch;
    if (entity instanceof LivingEntity living) {
      living.setYHeadRot(head);
      living.yHeadRotO = head;
      living.yBodyRot = body;
      living.yBodyRotO = body;
    }
  }

  private static void setPreviousPositions(Entity entity, Vec3 tickFeet, Vec3 renderFeet) {
    entity.xo = tickFeet.x;
    entity.yo = tickFeet.y;
    entity.zo = tickFeet.z;
    entity.xOld = renderFeet.x;
    entity.yOld = renderFeet.y;
    entity.zOld = renderFeet.z;
  }
}
