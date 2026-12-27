package dev.portalix.portal.traversal;

import com.mojang.serialization.Codec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

final class ProjectileOrientation {
  static final Codec<Quaternionfc> QUATERNION = ExtraCodecs.QUATERNIONF;

  private ProjectileOrientation() {}

  static boolean reversedYaw(Entity entity) {
    return entity instanceof AbstractHurtingProjectile || entity instanceof ShulkerBullet;
  }

  static Quaternionf arrowBasis(Entity entity, float partial) {
    return PortalProjectileRotation.arrowRotation(entity.getYRot(partial), entity.getXRot(partial));
  }
}
