package dev.portalix.portal.traversal;

import com.mojang.serialization.Codec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

final class ProjectileOrientation {
  static final Codec<Quaternionfc> QUATERNION = ExtraCodecs.QUATERNIONF
      .<Quaternionfc>xmap(rotation -> rotation, Quaternionf::new);

  private ProjectileOrientation() {}

  static boolean reversedYaw(Entity entity) {
    return entity instanceof AbstractHurtingProjectile || entity instanceof ShulkerBullet;
  }

  static Quaternionf arrowBasis(Entity entity, float partial) {
    return PortalProjectileRotation.arrowRotation(
        Mth.rotLerp(partial, entity.yRotO, entity.getYRot()),
        Mth.lerp(partial, entity.xRotO, entity.getXRot()));
  }
}
