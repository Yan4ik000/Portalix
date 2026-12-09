package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.mixin.entity.EntityRendererAccessor;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;

public final class EntityRenderAccess {
  private EntityRenderAccess() {}

  public static AABB cullingBounds(EntityRenderDispatcher dispatcher, Entity entity) {
    return ((EntityRendererAccessor) dispatcher.getRenderer(entity)).portalix$renderBounds(entity, 1.0F);
  }

  public static void rotate(PoseStack poses, Quaternionf rotation) {
    poses.rotate(rotation);
  }
}
