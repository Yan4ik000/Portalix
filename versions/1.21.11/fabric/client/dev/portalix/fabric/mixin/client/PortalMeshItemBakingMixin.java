package dev.portalix.fabric.mixin.client;

import com.google.common.base.Suppliers;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.portalix.client.portal.entity.ItemMeshBoundsAccess;
import java.util.ArrayList;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.model.MeshBakedGeometry;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.resources.model.QuadCollection;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockModelWrapper.Unbaked.class)
abstract class PortalMeshItemBakingMixin {
  @ModifyExpressionValue(method = "bake", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/client/resources/model/ResolvedModel;bakeTopGeometry(Lnet/minecraft/client/renderer/block/model/TextureSlots;Lnet/minecraft/client/resources/model/ModelBaker;Lnet/minecraft/client/resources/model/ModelState;)Lnet/minecraft/client/resources/model/QuadCollection;"))
  private QuadCollection portalix$meshGeometry(QuadCollection geometry, @Share("mesh") LocalRef<Mesh> mesh) {
    if (geometry instanceof MeshBakedGeometry baked) mesh.set(baked.getMesh());
    return geometry;
  }

  @ModifyExpressionValue(method = "bake", at = @At(value = "NEW", target =
      "net/minecraft/client/renderer/item/BlockModelWrapper"))
  private BlockModelWrapper portalix$meshBounds(BlockModelWrapper model, @Share("mesh") LocalRef<Mesh> mesh) {
    var geometry = mesh.get();
    if (geometry != null) {
      ((ItemMeshBoundsAccess) model).portalix$meshExtents(Suppliers.memoize(() -> {
        var positions = new ArrayList<Vector3fc>();
        geometry.forEach(quad -> {
          for (int i = 0; i < 4; i++) positions.add(quad.copyPos(i, null));
        });
        return positions.toArray(Vector3fc[]::new);
      }));
    }
    return model;
  }
}
