package dev.portalix.client.gun;

import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.carry.CarryOwnerState;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.gun.GunPermissions;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunCommandPayload;
import dev.portalix.portal.traversal.EntityPortalState;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class GunInputHandler {
  private static KeyMapping grabKey;
  private static KeyMapping resetKey;

  private boolean waitForFireRelease;
  private int nextActionTick;
  private int nextGrabTick;
  private int nextRepeatTick;
  private final CarryOwnerState carry;

  public GunInputHandler(CarryOwnerState carry) {
    this.carry = carry;
  }

  public static void initialize() {
    String category = "key.category.portalix.controls";
    grabKey = new KeyMapping(
        "key.portalix.grab", com.mojang.blaze3d.platform.InputConstants.KEY_F, category);
    resetKey = new KeyMapping(
        "key.portalix.reset", com.mojang.blaze3d.platform.InputConstants.KEY_R, category);
    ClientPlatform.INSTANCE.registerKeyMapping(grabKey);
    ClientPlatform.INSTANCE.registerKeyMapping(resetKey);
  }

  public static KeyMapping resolveSharedKey(KeyMapping mapping) {
    if (mapping == null || grabKey == null || resetKey == null) return mapping;
    Minecraft client = Minecraft.getInstance();
    KeyMapping swap = client.options.keySwapOffhand;
    if (mapping != swap && mapping != grabKey && mapping != resetKey && !irisReload(mapping)) return mapping;
    // Fabric 1.21.1 keeps just one binding per key. A rebind may change
    // which action wins, so also recover Iris when the gun is put away.
    if (gunControlsActive(client)) {
      if (mapping.same(grabKey)) return grabKey;
      if (mapping.same(resetKey)) return resetKey;
    } else if (mapping == grabKey || mapping == resetKey) {
      if (mapping.same(swap)) return swap;
      for (var key : client.options.keyMappings)
        if (irisReload(key) && mapping.same(key)) return key;
    }
    return mapping;
  }

  public static List<KeyMapping> resolveSharedKeys(List<KeyMapping> matches) {
    // NeoForge has already selected the active modifiers and conflict contexts.
    if (matches.size() < 2 || (!matches.contains(resetKey) && !matches.contains(grabKey))
        || matches.stream().noneMatch(GunInputHandler::irisReload)) return matches;
    boolean active = gunControlsActive(Minecraft.getInstance());
    return matches.stream().filter(key -> active ? !irisReload(key) : key != grabKey && key != resetKey).toList();
  }

  private static boolean irisReload(KeyMapping key) {
    return "iris.keybind.reload".equals(key.getName());
  }

  private static boolean gunControlsActive(Minecraft client) {
    return GuiAccess.screen(client) == null && !client.isPaused() && GunPermissions.canUse(client.player);
  }

  public void clear() {
    this.waitForFireRelease = false;
    this.nextActionTick = 0;
    this.nextGrabTick = 0;
    this.nextRepeatTick = 0;
  }

  public void firePressed(GunCommand command) {
    if (!this.waitForFireRelease) send(command);
  }

  public void tick(Minecraft mc, boolean equipped) {
    if (equipped && GuiAccess.screen(mc) == null && !mc.isPaused()) {
      while (grabKey.consumeClick()) {
        send(GunCommand.TOGGLE_GRAB);
      }

      while (resetKey.consumeClick()) {
        send(GunCommand.RESET);
      }

      if (!this.waitForFireRelease && mc.player.tickCount >= this.nextRepeatTick) {
        if (mc.options.keyAttack.isDown()) {
          send(GunCommand.FIRE_BLUE);
        } else if (mc.options.keyUse.isDown()) {
          send(GunCommand.FIRE_ORANGE);
        }
      }

      if (!mc.options.keyAttack.isDown() && !mc.options.keyUse.isDown()) {
        this.nextRepeatTick = 0;
        this.waitForFireRelease = false;
      }
    } else {
      while (grabKey.consumeClick()) {}

      while (resetKey.consumeClick()) {}
    }
  }

  private void send(GunCommand command) {
    if (command == null || command == GunCommand.SYNC_STATE) return;
    Minecraft client = Minecraft.getInstance();
    if (!GunPermissions.canUse(client.player)
        || GuiAccess.screen(client) != null
        || client.isPaused()
        || !ClientNetworking.canServerReceive(GunCommandPayload.TYPE)) return;
    var animation = PortalixClient.localAnimation();
    if (animation.isHolstering() || animation.isDrawing()) return;

    if (command == GunCommand.RESET
        && EntityPortalState.of(client.player).crossedWithin(
            GunFireTiming.RESET_CROSSING_COOLDOWN_NANOS))
      return;
    int tick = client.player.tickCount;
    int nextAllowedTick = command == GunCommand.TOGGLE_GRAB ? nextGrabTick : nextActionTick;
    if (command != GunCommand.RELEASE && command != GunCommand.RESET && tick < nextAllowedTick)
      return;
    int target = carry.localTarget();
    if (command.firing() && target >= 0) {
      if (waitForFireRelease) return;
      waitForFireRelease = true;
    }

    if (command == GunCommand.TOGGLE_GRAB) {
      nextGrabTick = tick + GunFireTiming.ACTION_COOLDOWN_TICKS;
    } else if (command.firing()) {
      nextActionTick = tick + GunFireTiming.ACTION_COOLDOWN_TICKS;
      nextRepeatTick = tick + GunFireTiming.CLIENT_REPEAT_TICKS;
    }
    if (target >= 0 && (command.firing() || command == GunCommand.RELEASE || command == GunCommand.TOGGLE_GRAB))
      PortalixClient.carryController().requestRelease(target);
    ClientNetworking.sendToServer(new GunCommandPayload(command));
  }
}
