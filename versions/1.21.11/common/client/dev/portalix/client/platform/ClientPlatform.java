package dev.portalix.client.platform;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.portalix.client.compat.minecraft.PipelineVariant;
import dev.portalix.client.gun.model.GunMaterialTypes;
import dev.portalix.client.portal.render.PortalSurfaceRenderer;
import dev.portalix.client.render.LinearParticleRenderer;
import dev.portalix.client.render.ParticleRenderTypes;
import dev.portalix.client.render.PortalRenderQueue;
import java.util.Queue;
import java.util.ServiceLoader;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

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

  void registerReloadListener(Identifier id, PreparableReloadListener listener);

  KeyMapping.Category registerKeyCategory(Identifier id);

  void registerKeyMapping(KeyMapping mapping);

  boolean canServerReceive(CustomPacketPayload.Type<?> type);

  default void submit(OrderedSubmitNodeCollector collector, Phase phase, PortalRenderQueue.Submission node) {
    node.enqueue(PortalRenderQueue.of(collector), phase);
  }

  void registerRenderEvents();

  default boolean hasCustomOutline(Entity entity, Player viewer) {
    return false;
  }

  default int openGlTextureId(GpuTexture texture) {
    return ((GlTexture) texture).glId();
  }

  @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group);

  static void registerPipelines(Consumer<RenderPipeline> register) {
    PortalSurfaceRenderer.registerPipelines(register);
    GunMaterialTypes.registerPipelines(register);
    LinearParticleRenderer.registerPipelines(register);
    ParticleRenderTypes.registerPipelines(register);
  }

  RenderPipeline pipeline(PipelineVariant variant);
}
