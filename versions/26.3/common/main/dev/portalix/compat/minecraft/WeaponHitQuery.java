package dev.portalix.compat.minecraft;

import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class WeaponHitQuery {
  private WeaponHitQuery() {}

  public static Collection<EntityHitResult> entities(Entity source, Vec3 from, Vec3 to,
      Predicate<Entity> matching, float margin, ClipContext.Block blocks) {
    var search = AABB.ofSize(from, margin, margin, margin).expandTowards(to.subtract(from)).inflate(1);
    return ProjectileUtil.getManyEntityHitResult(
        source.level(), source, from, to, search, matching, margin, blocks, true, true);
  }
}
