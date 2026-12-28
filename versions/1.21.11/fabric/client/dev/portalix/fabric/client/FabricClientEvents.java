package dev.portalix.fabric.client;

import dev.portalix.client.gun.model.PortalGunItemModel;
import dev.portalix.client.platform.ClientPlatform;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

abstract class FabricClientEvents implements ClientPlatform {
  static void registerRenderers() {
    ModelLoadingPlugin.register(context -> context.modifyItemModelAfterBake().register(
        (model, item) -> PortalGunItemModel.wrap(item.itemId(), model)));
    FabricRenderBindings.registerCarriedBlock();
  }

  @Override
  public KeyMapping.Category registerKeyCategory(Identifier id) {
    return KeyMapping.Category.register(id);
  }

  @Override
  public boolean canServerReceive(CustomPacketPayload.Type<?> type) {
    return ClientPlayNetworking.canSend(type);
  }
}
