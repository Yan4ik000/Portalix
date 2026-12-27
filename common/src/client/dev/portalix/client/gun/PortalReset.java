package dev.portalix.client.gun;

import dev.portalix.api.PortalColor;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.gun.GunPermissions;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.network.gun.GunCommand;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** A tap resets the whole gun. Once the selector opens, releasing in the center cancels. */
public final class PortalReset {
  private static final long HOLD_NANOS = 250_000_000L;
  private static final long OPEN_NANOS = 200_000_000L;
  private static final double SELECT_PIXELS = 18;
  private static final double RETURN_PIXELS = 11;

  private UUID gun;
  private boolean pressed;
  private long opensAt;
  private long closesAt;
  private double offset;
  private PortalColor selected;

  GunCommand update(Minecraft client, KeyMapping key) {
    boolean clicked = false;
    while (key.consumeClick()) clicked = true;
    if (!pressed && !clicked) return null;
    var animator = PortalixClient.localAnimation();
    if (!client.isWindowActive() || GuiAccess.screen(client) != null || client.isPaused()
        || !GunPermissions.canUse(client.player) || animator.isDrawing() || animator.isHolstering()) {
      clear();
      return null;
    }

    var held = PortalGunIdentity.get(client.player.getMainHandItem());
    long now = System.nanoTime();
    if (!pressed) {
      pressed = true;
      gun = held;
      opensAt = now + HOLD_NANOS;
      offset = 0;
      selected = null;
    } else if (!Objects.equals(held, gun)) {
      clear();
      return null;
    }
    if (key.isDown()) return null;

    pressed = false;
    if (now < opensAt) return GunCommand.RESET;
    closesAt = now + Math.min(now - opensAt, OPEN_NANOS);
    var choice = selection();
    selected = null;
    if (choice == null) return null;
    return choice == PortalColor.BLUE ? GunCommand.RESET_BLUE : GunCommand.RESET_ORANGE;
  }

  public boolean selecting() {
    return pressed && System.nanoTime() >= opensAt;
  }

  public boolean mouse(double horizontal) {
    if (!selecting()) return false;
    // Keep a long swipe reversible without having to travel back across the entire desk.
    offset = Math.clamp(offset + horizontal, -42, 42);
    var side = offset < 0 ? PortalColor.BLUE : PortalColor.ORANGE;
    double threshold = selected == side ? RETURN_PIXELS : SELECT_PIXELS;
    selected = Math.abs(offset) >= threshold ? side : null;
    return true;
  }

  public PortalColor selection() {
    return selected != null && (PortalixClient.portals().activeMask(gun) & selected.mask()) != 0
        ? selected : null;
  }

  public float openness() {
    long now = System.nanoTime();
    long elapsed = pressed && now >= opensAt ? now - opensAt : closesAt - now;
    float t = Math.clamp((float) elapsed / OPEN_NANOS, 0, 1);
    return t * t * (3 - 2 * t);
  }

  public void clear() {
    pressed = false;
    closesAt = 0;
    gun = null;
    selected = null;
  }
}
