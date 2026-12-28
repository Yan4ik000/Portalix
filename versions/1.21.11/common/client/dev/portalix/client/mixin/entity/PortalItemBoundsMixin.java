package dev.portalix.client.mixin.entity;

import dev.portalix.client.portal.entity.ItemMeshBoundsAccess;
import dev.portalix.client.portal.entity.ItemModelBounds;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockModelWrapper.class)
abstract class PortalItemBoundsMixin implements ItemMeshBoundsAccess {
  @Shadow @Final private List<BakedQuad> quads;
  @Shadow @Final private ModelRenderProperties properties;
  @Unique private @Nullable Supplier<Vector3fc[]> portalix$meshExtents;

  @Override
  public void portalix$meshExtents(Supplier<Vector3fc[]> value) {
    portalix$meshExtents = value;
  }

  @Inject(method = "update", at = @At("HEAD"), cancellable = true)
  private void portalix$boundsOnly(
      ItemStackRenderState state,
      ItemStack item,
      ItemModelResolver resolver,
      ItemDisplayContext context,
      ClientLevel level,
      ItemOwner owner,
      int seed,
      CallbackInfo ci) {
    if (!(state instanceof ItemModelBounds)) return;
    state.appendModelIdentityElement(this);
    var layer = state.newLayer();
    if (portalix$meshExtents == null)
      portalix$meshExtents = ItemModelBounds.extents(quads, BakedQuad::position);
    layer.setExtents(portalix$meshExtents);
    properties.applyToLayer(layer, context);
    ci.cancel();
  }
}
