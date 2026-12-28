package dev.portalix.gametest.gun;

import dev.portalix.client.PortalixClient;
import dev.portalix.item.PortalGunIdentity;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.gametest.world.PortalShadows;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class GunScenes {
  static final int X = 48, Y = 48, Z = 24;
  static final Block BLACK_CONCRETE = block("minecraft:black_concrete");
  static final Block LIME_STAINED_GLASS = block("minecraft:lime_stained_glass");

  private GunScenes() {}

  private static Block block(String id) {
    return BuiltInRegistries.BLOCK.stream()
        .filter(b -> id.equals(BuiltInRegistries.BLOCK.getKey(b).toString()))
        .findFirst().orElseThrow();
  }

  public static void run(String name, Course c) {
    try (var probe = new GunProbe(c.readClient(mc -> mc.player.getUUID()), name.equals("beam"))) {
      switch (name) {
        case "connection" -> ConnectionScene.run(c, probe);
        case "model" -> GunModelsScene.run(c, probe);
        case "animation" -> GunAnimations.run(c, probe);
        case "beam" -> GunEffects.beams(c, probe);
        case "shader" -> {
          c.client(mc -> probe.backdrop = BlackTarget.create());
          try {
            GunEffects.surfaces(c, probe);
          } finally {
            c.client(mc -> {
              probe.layer = GunProbe.Layer.NORMAL;
              probe.backdrop.target().destroyBuffers();
            });
          }
          PortalShadows.check(c);
        }
        case "water" -> WaterScene.run(c, probe);
        case "audio" -> JukeboxScene.run(c, probe);
        default -> throw new IllegalArgumentException(name);
      }
    } finally {
      c.keys();
    }
  }

  static void box(Level level, Block block, int x1, int y1, int z1, int x2, int y2, int z2) {
    for (var pos : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2))
      level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
  }

  static void platform(Course c, int halfWidth, int depth, Block floor) {
    c.server(p -> {
      var level = p.level();
      // All gun tests share this site. Remove even the far end of the firing lane.
      box(level, Blocks.AIR, X - 8, Y - 3, Z - 8, X + 8, Y + 7, Z + 30);
      box(level, floor, X - halfWidth, Y - 1, Z - halfWidth, X + halfWidth, Y - 1, Z + depth);
    });
    c.teleport(X + .5, Y, Z + .5, 0, 0);
    c.await("Open platform loaded", 160, () -> c.readClient(mc ->
        mc.level.getBlockState(new BlockPos(X, Y - 1, Z + depth)).is(floor)
            && mc.level.canSeeSky(new BlockPos(X, Y, Z)) && mc.player.onGround()));
  }

  static UUID equip(Course c, PortalGunVariant variant) {
    c.equip(variant);
    UUID gun = c.readClient(mc -> PortalGunIdentity.get(mc.player.getMainHandItem()));
    c.check(c.readServer(p -> gun.equals(PortalGunIdentity.get(p.getMainHandItem()))),
        "Server and client agree on the equipped gun identity");
    return gun;
  }

  static void mask(Course c, UUID gun, int expected) {
    c.await("Portal mask " + expected, 60, () ->
        c.readClient(mc -> PortalixClient.portals().activeMask(gun) == expected)
        && c.readServer(p -> Portals.registry().hudMask(gun) == expected));
  }
}
