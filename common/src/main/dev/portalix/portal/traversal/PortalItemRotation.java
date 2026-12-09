package dev.portalix.portal.traversal;

import dev.portalix.portal.geometry.PortalTransform;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

public final class PortalItemRotation {
  private PortalItemRotation() {}

  // The stored heading is also used for items loaded from worlds that saved a tilted model.
  public static Quaternionf rotation(ItemEntity item) {
    return upright(((Access) item).portalix$rotation());
  }

  static Quaternionf upright(Quaternionfc rotation) {
    float norm = rotation.y() * rotation.y() + rotation.w() * rotation.w();
    return norm < 1e-12f ? new Quaternionf()
        : new Quaternionf(0, rotation.y(), 0, rotation.w()).normalize();
  }

  public static Quaternionf modelRotation(ItemEntity item, float partial) {
    var heading = rotation(item);
    var state = EntityPortalState.of(item);
    var tilt = state.itemTilt;
    if (tilt != null && item.tickCount - 1 >= tilt.time + Tilt.DURATION) {
      state.itemTilt = null;
      return heading;
    }
    return tilt == null ? heading : heading.premul(tilt.at(item.tickCount - 1 + (double) partial));
  }

  static void crossed(ItemEntity item, PortalTransform transform, double fraction) {
    var turn = transform.rotation();
    var heading = upright(turn);
    if (!item.level().isClientSide()) {
      ((Access) item).portalix$rotation(rotation(item).premul(heading).normalize());
      return;
    }
    var state = EntityPortalState.of(item);
    double time = item.tickCount - 1 + fraction;
    if (state.itemTilt != null) turn.mul(state.itemTilt.at(time));
    var tilt = turn.mul(heading.conjugate()).normalize();
    state.itemTilt = Math.abs(tilt.w()) > .999999f ? null : new Tilt(time, tilt);
  }

  record Tilt(double time, Quaternionf rotation) {
    static final int DURATION = 4;

    Quaternionf at(double now) {
      return new Quaternionf(rotation).slerp(new Quaternionf(), (float) Math.clamp((now - time) / DURATION, 0, 1));
    }
  }

  public interface Access {
    Quaternionfc portalix$rotation();

    void portalix$rotation(Quaternionfc rotation);
  }
}
