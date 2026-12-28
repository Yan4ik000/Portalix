package dev.portalix.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockRenderer;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.platform.ClientPlatform;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class FabricClientPlatform implements ClientPlatform {
  static void registerRenderers() {
    EntityRendererRegistry.register(CarriedBlock.TYPE.get(), CarriedBlockRenderer::new);
  }

  @Override
  public void registerReloadListener(ResourceLocation id, PreparableReloadListener listener) {
    ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
        new IdentifiableResourceReloadListener() {
          @Override
          public ResourceLocation getFabricId() {
            return id;
          }

          @Override
          public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources,
              ProfilerFiller preparation, ProfilerFiller application, Executor background, Executor game) {
            return listener.reload(barrier, resources, preparation, application, background, game);
          }
        });
  }

  @Override
  public void registerKeyMapping(KeyMapping mapping) {
    KeyBindingHelper.registerKeyBinding(mapping);
  }

  @Override
  public boolean canServerReceive(CustomPacketPayload.Type<?> type) {
    return ClientPlayNetworking.canSend(type);
  }

  @Override
  public double emittedItemRadius(BakedModel model, ItemStack stack, ItemDisplayContext context) {
    if (model.isCustomRenderer() || ((FabricBakedModel) model).isVanillaAdapter()) return -1;
    var bounds = new ItemVertexBounds();
    Minecraft.getInstance().getItemRenderer().render(stack, context, context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
        new PoseStack(), ignored -> bounds, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
    return bounds.radius();
  }

  @Override
  public void registerRenderEvents() {
    HudRenderCallback.EVENT.register((graphics, delta) -> {
      if (!Minecraft.getInstance().options.hideGui) GunRenderEvents.renderCrosshair(graphics);
    });
  }
}
