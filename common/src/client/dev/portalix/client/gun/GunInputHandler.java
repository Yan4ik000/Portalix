package dev.portalix.client.gun;

import dev.portalix.PortalixMod;
import dev.portalix.client.ClientNetworking;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.carry.CarryOwnerState;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.mixin.gun.GunGameModeAccessor;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.gun.GunFireTiming;
import dev.portalix.gun.GunPermissions;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunCommandPayload;
import dev.portalix.portal.traversal.EntityPortalState;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class GunInputHandler {
  static KeyMapping grabKey;
  static KeyMapping resetKey;

  public final PortalReset reset = new PortalReset();
  private boolean waitForFireRelease;
  private int nextActionTick;
  private int nextGrabTick;
  private int nextRepeatTick;
  private final CarryOwnerState carry;

  public GunInputHandler(CarryOwnerState carry) {
    this.carry = carry;
  }

  public static void initialize() {
    var category = ClientPlatform.INSTANCE.registerKeyCategory(PortalixMod.id("controls"));
    grabKey = new KeyMapping(
        "key.portalix.grab", com.mojang.blaze3d.platform.InputConstants.KEY_F, category);
    resetKey = new KeyMapping(
        "key.portalix.reset", com.mojang.blaze3d.platform.InputConstants.KEY_R, category);
    ClientPlatform.INSTANCE.registerKeyMapping(grabKey);
    ClientPlatform.INSTANCE.registerKeyMapping(resetKey);
  }

  public void clear() {
    reset.clear();
    this.waitForFireRelease = false;
    this.nextActionTick = 0;
    this.nextGrabTick = 0;
    this.nextRepeatTick = 0;
  }

  public void firePressed(GunCommand command) {
    if (!this.waitForFireRelease && !reset.selecting()) send(command);
  }

  public void updateReset(Minecraft mc) {
    var command = reset.update(mc, resetKey);
    if (command != null) send(command);
  }

  public void tick(Minecraft mc, boolean equipped) {
    updateReset(mc);
    if (equipped && GuiAccess.screen(mc) == null && !mc.isPaused()) {
      while (grabKey.consumeClick()) {
        send(GunCommand.TOGGLE_GRAB);
      }

      if (reset.selecting() && (mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())) {
        this.waitForFireRelease = true;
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

    if (command.resetting()
        && EntityPortalState.of(client.player).crossedWithin(
            GunFireTiming.RESET_CROSSING_COOLDOWN_NANOS))
      return;
    int tick = client.player.tickCount;
    int nextAllowedTick = command == GunCommand.TOGGLE_GRAB ? nextGrabTick : nextActionTick;
    if (command != GunCommand.RELEASE && !command.resetting() && tick < nextAllowedTick)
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
    // Hotbar shortcuts run after the game mode tick. Gun input replaces vanilla attack
    // and use, which would otherwise send the selected slot before acting.
    ((GunGameModeAccessor) client.gameMode).portalix$syncSelectedSlot();
    ClientNetworking.sendToServer(new GunCommandPayload(command));
  }
}
