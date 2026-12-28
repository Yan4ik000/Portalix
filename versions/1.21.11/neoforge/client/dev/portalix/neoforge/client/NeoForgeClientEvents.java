package dev.portalix.neoforge.client;

import dev.portalix.PortalixMod;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockRenderer;
import dev.portalix.client.gun.model.PortalGunItemModel;
import dev.portalix.client.platform.ClientPlatform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;

abstract class NeoForgeClientEvents implements ClientPlatform {
  static void registerRenderers(IEventBus bus) {
    bus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
        event.registerEntityRenderer(CarriedBlock.TYPE.get(), CarriedBlockRenderer::new));
    bus.addListener((ModelEvent.ModifyBakingResult event) ->
        event.getBakingResult().itemStackModels().replaceAll(PortalGunItemModel::wrap));
  }

  @Override
  public void registerReloadListener(Identifier id, PreparableReloadListener listener) {
    eventBus().addListener((AddClientReloadListenersEvent event) -> {
      event.addListener(id, listener);
      event.addDependency(VanillaClientListeners.TEXTURES, id);
      event.addDependency(VanillaClientListeners.SHADERS, id);
    });
  }

  @Override
  public KeyMapping.Category registerKeyCategory(Identifier id) {
    var category = new KeyMapping.Category(id);
    eventBus().addListener((RegisterKeyMappingsEvent event) -> event.registerCategory(category));
    return category;
  }

  @Override
  public void registerKeyMapping(KeyMapping mapping) {
    eventBus().addListener((RegisterKeyMappingsEvent event) -> event.register(mapping));
  }

  @Override
  public boolean canServerReceive(CustomPacketPayload.Type<?> type) {
    var connection = Minecraft.getInstance().getConnection();
    return connection != null && connection.hasChannel(type);
  }

  static IEventBus eventBus() {
    return ModList.get().getModContainerById(PortalixMod.MOD_ID).orElseThrow().getEventBus();
  }
}
