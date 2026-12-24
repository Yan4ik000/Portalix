package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.MovementScenes;
import dev.portalix.gametest.world.mixin.ActionAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SyncScene {
  private SyncScene() {}

  public static void run(Course c, String name, int latency) {
    c.label("Synchronization / " + name + " / " + latency + " ms");
    try (var lag = new InboundLag(c, latency); var ack = new CrossingAck(c)) {
      switch (name) {
        case "traversal" -> MovementScenes.run(name, c);
        case "carry" -> WorldScenes.run(name, c);
        default -> throw new IllegalArgumentException(name);
      }
      ack.verify(latency);
      c.await("Server and client positions converge", 60, () -> {
        var server = c.readServer(p -> p.position());
        return c.readClient(mc -> server.distanceTo(mc.player.position()) < .08);
      });
      c.check(lag.delivered() > 0, "Delivered inbound packets at " + latency + " ms");
      c.metric("packets", lag.delivered());
      if (latency == 500 && name.equals("carry")) {
        c.server(p -> {
          p.getInventory().clearContent();
          p.inventoryMenu.broadcastChanges();
        });
        try (var arena = new Arena(c, false)) {
          arena.pillars();
          arena.pair();
          c.startTiming("rollback");
          try {
            rollback(c, lag);
          } finally {
            c.stopTiming();
          }
        }
      }
    }
  }

  private static void rollback(Course c, InboundLag lag) {
    c.label("Rejected action / authoritative rollback");
    c.teleport(Arena.IN, 80, 3.65, 0, 0);
    var target = new BlockPos(30, 80, -3);
    c.server(p -> p.level().setBlockAndUpdate(target, Blocks.GOLD_BLOCK.defaultBlockState()));
    c.aim(new Vec3(Arena.IN, 80.5, 6.5), 7);
    c.await("Remote gold block selected", 60, () -> c.readClient(mc ->
        mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(target)
            && mc.level.getBlockState(target).is(Blocks.GOLD_BLOCK)));
    // Hold the game-mode change until a creative local player has predicted the break.
    // The server must reject that same request in adventure mode, then repair the image.
    try {
      lag.pause(true);
      try {
        c.server(p -> p.setGameMode(GameType.ADVENTURE));
        boolean predicted = c.readClient(mc -> {
          ((ActionAccess) (Object) mc).portalix$attack();
          return mc.level.getBlockState(target).isAir();
        });
        c.check(predicted, "Client predicted block destruction through the portal");
      } finally {
        lag.pause(false);
      }
      c.await("Server denial restores the remote block", 60, () ->
          c.readClient(mc -> mc.gameMode.getPlayerMode() == GameType.ADVENTURE
              && mc.level.getBlockState(target).is(Blocks.GOLD_BLOCK)));
      c.check(c.readServer(p -> p.level().getBlockState(target).is(Blocks.GOLD_BLOCK)),
          "Server retained authoritative block state");
      c.ticks(8);
    } finally {
      c.server(p -> p.setGameMode(GameType.CREATIVE));
      c.await("Back in creative mode", 60,
          () -> c.readClient(mc -> mc.gameMode.getPlayerMode() == GameType.CREATIVE));
    }
  }
}
