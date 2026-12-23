package dev.portalix.client.mixin.terrain.vanilla;

import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Frustum.class)
public interface FrustumAccessor {
  @Accessor("camX")
  double portalix$camX();

  @Accessor("camY")
  double portalix$camY();

  @Accessor("camZ")
  double portalix$camZ();

  @Invoker("cubeInFrustum")
  boolean portalix$cubeInFrustum(
      double minX, double minY, double minZ, double maxX, double maxY, double maxZ);
}
