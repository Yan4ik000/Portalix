package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import com.mojang.logging.LogUtils;
import dev.portalix.client.portal.entity.ItemModelBounds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.MeshBakedGeometry;
import net.minecraft.client.renderer.block.model.TextureSlots;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.UnbakedGeometry;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

public final class FabricItemMeshRegression implements ClientModInitializer {
  private static final Identifier ITEM = Identifier.fromNamespaceAndPath("portalix_regression", "bounds_mesh");
  private static final Identifier MODEL = ITEM.withPrefix("item/");
  private boolean checked;

  @Override
  public void onInitializeClient() {
    ModelLoadingPlugin.register(plugin -> plugin.modifyModelOnLoad().register(
        (model, context) -> MODEL.equals(context.id()) ? meshModel(model) : model));
    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      if (checked || client.getOverlay() != null) return;
      var model = client.getModelManager().getItemModel(ITEM);
      var resolver = client.getItemModelResolver();
      var regular = new ItemStackRenderState();
      model.update(regular, ItemStack.EMPTY, resolver, ItemDisplayContext.NONE, null, null, 0);
      var expected = regular.getModelBoundingBox();
      check(expected.equals(new AABB(1.5, 2.5, -.5, 3.5, 4.5, -.5)),
          "Fabric item mesh fixture has unexpected bounds: " + expected);
      var bounds = new ItemModelBounds();
      model.update(bounds, ItemStack.EMPTY, resolver, ItemDisplayContext.NONE, null, null, 0);
      var box = bounds.getModelBoundingBox();
      check(box.equals(expected), "Portalix bounds omitted the Fabric item mesh: " + box);
      LogUtils.getLogger().info("Portalix regression verified custom Fabric item mesh bounds");
      checked = true;
    });
  }

  private static UnbakedModel meshModel(UnbakedModel source) {
    return new UnbakedModel() {
      @Override
      public TextureSlots.Data textureSlots() {
        return source.textureSlots();
      }

      @Override
      public UnbakedGeometry geometry() {
        return (textures, baker, state, name) -> {
          var mesh = Renderer.get().mutableMesh();
          var sprite = baker.sprites().resolveSlot(textures, "particle", name);
          mesh.emitter()
              .pos(0, 2, 3, 0).pos(1, 2, 5, 0).pos(2, 4, 5, 0).pos(3, 4, 3, 0)
              .uvUnitSquare().spriteBake(sprite, QuadEmitter.BAKE_NORMALIZED).emit();
          return new MeshBakedGeometry(mesh.immutableCopy());
        };
      }
    };
  }
}
