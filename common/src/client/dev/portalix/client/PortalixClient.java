package dev.portalix.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.portalix.client.carry.ClientCarryController;
import dev.portalix.client.compat.minecraft.MinecraftEntityMotion;
import dev.portalix.client.compat.minecraft.MinecraftSoundOcclusion;
import dev.portalix.client.config.PortalixClientSettings;
import dev.portalix.client.gun.GunInputHandler;
import dev.portalix.client.gun.animation.GunAnimator;
import dev.portalix.client.gun.model.GunModels;
import dev.portalix.client.gun.render.GunRenderEvents;
import dev.portalix.client.particle.GunShotEffects;
import dev.portalix.client.portal.ClientPortalRegistry;
import dev.portalix.client.portal.PortalViewReadiness;
import dev.portalix.client.portal.audio.PortalAudioRouter;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.PortalViewLimits;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

public final class PortalixClient {
  private static PortalClientSession current;

  public static ItemStack displayedGun() {
    return current.equipAnimation.displayed();
  }

  public static GunAnimator localAnimation() {
    return current.localAnimation;
  }

  public static float partialTick() {
    // Minecraft can reset partial tick before draining packets and only then
    // tick the world. An incoming pose cannot predate the last rendered frame.
    return Math.max(current.lastFramePartial, MinecraftEntityMotion.partial(Minecraft.getInstance()));
  }

  public static void beginRenderFrame() {
    current.input.updateReset(Minecraft.getInstance());
    current.lastFramePartial = partialTick();
    current.carryController.beginRenderFrame(current.lastFramePartial);
  }

  public static ClientCarryController carryController() {
    return current.carryController;
  }

  public static GunShotEffects shotEffects() {
    return current.shots;
  }

  public static GunInputHandler input() {
    return current.input;
  }

  public static ClientPortalRegistry portals() {
    return current.portals;
  }

  public static boolean hasPortalTerrain(ClientLevel level) {
    if (!PortalTopology.links(level).isEmpty()) return true;
    // The server prepares the first endpoint before the player fires the second shot.
    if (current == null || current.level != level || current.player == null) return false;
    var gun = PortalGunIdentity.get(current.player.getMainHandItem());
    return gun != null && current.portals.activeMask(gun) != 0;
  }

  public static PortalViewLimits viewLimits() {
    return current == null ? PortalViewLimits.UNRESTRICTED : current.limits();
  }

  public static int portalRecursionDepth() {
    return Math.min(PortalixClientSettings.get().portalRecursionDepth(), viewLimits().maxRecursionDepth());
  }

  public static int portalPreviewRadius(PortalLink view, int limit) {
    return current == null ? PortalViewLimits.preview(limit) : current.previewRadius(view, limit);
  }

  static PortalClientSession session() {
    return current;
  }

  static void replaceSession(ClientLevel level, LocalPlayer player) {
    RenderSystem.assertOnRenderThread();
    if (current != null) {
      if (current.level != level && player != null) PortalPassagePose.set(player, false);
      current.close();
    }
    current = new PortalClientSession(level, player);
  }

  public static void ensureSession(Minecraft mc) {
    if (current == null || current.level != mc.level || current.player != mc.player) {
      replaceSession(mc.level, mc.player);
    }
  }

  public static GunAnimator animation(int playerId) {
    return current.animation(playerId);
  }

  public static void register() {
    GunRenderEvents.register();
    ModResourceReload.register();
    GunInputHandler.initialize();
  }

  public static void initialize() {
    PortalCameraController.setPortalSupplier(
        () -> PortalTopology.links(Minecraft.getInstance().level));
    ModResourceReload.load();
    Minecraft initialClient = Minecraft.getInstance();
    current = new PortalClientSession(initialClient.level, initialClient.player);
    PortalViewReadiness.register();
    PortalAudioRouter.configure(
        () -> PortalTopology.soundRoutes(Minecraft.getInstance().level),
        MinecraftSoundOcclusion::transmission);
  }

  public static void tick(Minecraft client) {
    ensureSession(client);
    current.tick(client);
  }

  static void prepareGunUse() {
    GunModels.view().warmupActiveShaders();
    GunModels.world().warmupActiveShaders();
    PortalSceneManager.requestPipelineWarmup();
  }

  public static void disconnected(LocalPlayer player) {
    Minecraft.getInstance().execute(() -> {
      if (current != null && current.player == player) replaceSession(null, null);
    });
  }
}
