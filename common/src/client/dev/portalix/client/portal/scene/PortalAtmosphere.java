package dev.portalix.client.portal.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Converts the integer chunk distance used by vanilla into the current view's terrain fog. */
public record PortalAtmosphere(double radius, double offset) {
  public static PortalAtmosphere at(Vec3 eye) {
    int limit = Minecraft.getInstance().options.getEffectiveRenderDistance();
    return at(eye, PortalSceneManager.fogRadius(limit));
  }

  static PortalAtmosphere at(Vec3 eye, double radius) {
    // Minecraft measures from the virtual eye. Visible terrain starts at the exit.
    var origin = PortalSceneManager.terrainOrigin(eye);
    double offset = Math.max(Math.hypot(origin.x - eye.x, origin.z - eye.z), Math.abs(origin.y - eye.y));
    return new PortalAtmosphere(radius, offset);
  }

  public float position(float distance) {
    double scale = radius / Math.ceil(radius);
    return (float) (distance * scale + offset);
  }

  // Hidden views can be culled before LevelRenderer has installed their fog in RenderSystem.
  public static float renderDistanceEnd(Vec3 eye) {
    var fog = at(eye);
    return fog.position((float) Math.ceil(fog.radius) * 16);
  }
}
