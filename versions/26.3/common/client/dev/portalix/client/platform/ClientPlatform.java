package dev.portalix.client.platform;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.ParticleRenderTypes;
import java.util.ServiceLoader;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.joml.Vector3fc;

public interface ClientPlatform {
  ClientPlatform INSTANCE =
      ServiceLoader.load(ClientPlatform.class, ClientPlatform.class.getClassLoader())
          .findFirst()
          .orElseThrow();

  enum Phase {
    SOLID,
    AFTER_TERRAIN,
    TRANSLUCENT_CUSTOM_GEOMETRY
  }

  void registerReloadListener(Identifier id, PreparableReloadListener listener);

  KeyMapping.Category registerKeyCategory(Identifier id);

  void registerKeyMapping(KeyMapping mapping);

  boolean canServerReceive(CustomPacketPayload.Type<?> type);

  void submit(OrderedSubmitNodeCollector collector, Phase phase, SubmitNode node);

  void registerRenderEvents();

  static void registerPipelines(Consumer<RenderPipeline> register) {
    PortalSurfaceRenderer.registerPipelines(register);
    GunMaterialTypes.registerPipelines(register);
    LinearParticleRenderer.registerPipelines(register);
    ParticleRenderTypes.registerPipelines(register);
  }

  RenderPipeline pipeline(PipelineVariant variant);

  default Supplier<Vector3fc[]> itemExtents(QuadCollection quads, Supplier<Vector3fc[]> original) {
    return original;
  }
}
