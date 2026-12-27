package dev.portalix.client.platform;

import dev.portalix.client.render.PortalRenderQueue;
import java.util.ServiceLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public interface ClientPlatform {
  ClientPlatform INSTANCE =
      ServiceLoader.load(ClientPlatform.class, ClientPlatform.class.getClassLoader())
          .findFirst()
          .orElseThrow();

  enum Phase {
    BEFORE_ENTITIES,
    SOLID,
    AFTER_TERRAIN,
    TRANSLUCENT_CUSTOM_GEOMETRY
  }

  void registerReloadListener(ResourceLocation id, PreparableReloadListener listener);

  default String registerKeyCategory(ResourceLocation id) {
    return id.toLanguageKey("key.category");
  }

  void registerKeyMapping(KeyMapping mapping);

  boolean canServerReceive(CustomPacketPayload.Type<?> type);

  default void submit(PortalRenderQueue collector, Phase phase, PortalRenderQueue.Submission node) {
    collector.submit(phase, node);
  }

  void registerRenderEvents();

  /** A negative radius delegates to the cached vanilla baked quads. */
  default double emittedItemRadius(BakedModel model, ItemStack stack, ItemDisplayContext context) {
    return -1;
  }
}
