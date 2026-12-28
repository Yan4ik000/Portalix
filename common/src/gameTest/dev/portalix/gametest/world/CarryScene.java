package dev.portalix.gametest.world;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.carry.CarriedBlock;
import dev.portalix.carry.CarryAnchor;
import dev.portalix.carry.CarryBindings;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.carry.CarriedBlockHandoff;
import dev.portalix.compat.minecraft.EntityMotion;
import dev.portalix.compat.minecraft.Vectors;
import dev.portalix.gametest.Course;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.traversal.EntityPortalState;
import dev.portalix.server.PortalServerEvents;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class CarryScene {
  private static Motion active;
  private static Centering centering;
  private final Arena arena;
  private final Course c;

  CarryScene(Arena arena) {
    this.arena = arena;
    c = arena.c;
  }

  void run() {
    floorToWall();
    new BlockPassages(arena).run();
    chestThroughWall(true, Rotation.NONE);
    chestThroughWall(true, Rotation.COUNTERCLOCKWISE_90);
    chestThroughWall(false, Rotation.COUNTERCLOCKWISE_90);
    aroundCorner(Takeover.BACK);
    aroundCorner(Takeover.SIDE);
    aroundCorner(Takeover.DOUBLE);
    aroundCorner(Takeover.STRADDLING);
    c.teleport(Arena.IN, 80, .5, 0, 0);
    CarryBlockChecks.run(arena);
    floorOpening();
    for (var wall : Wall.values()) wallOpening(wall);
    c.startTiming("block-carry");
    try {
      new PairedBlockCarry(arena).run();
      turnLog();
      grass();
      new ContainerCarry(arena).run();
    } finally {
      c.client(mc -> active = null);
      c.stopTiming();
    }
    c.teleport(Arena.IN, 80, .5, 0, 0);
    c.startTiming("grab-drop-throw");
    try {
      orbit();
      minecart();
      shortThrow(true);
      shortThrow(false);
      throwSlime();
    } finally {
      c.client(mc -> active = null);
      c.stopTiming();
    }
    c.teleport(Arena.IN, 80, .5, 0, 0);
    arena.pillars();
    var support = new BlockPos(24, 81, 5);
    c.server(p -> p.level().setBlockAndUpdate(support, Blocks.STONE.defaultBlockState()));
    var pair = arena.pair();
    rejectSupport(support, Direction.WEST);
    rejectSupport(support, Direction.SOUTH);
    pullBlock(pair);
    carryThrough(pair, false);
    carryThrough(pair, true);
  }

  private int liftBlock(BlockPos source, BlockState state) {
    c.await("Player sees the block", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(source) == state && mc.hitResult instanceof BlockHitResult hit
            && hit.getBlockPos().equals(source)));
    c.command(GunCommand.TOGGLE_GRAB);
    c.await("Block lifted from its cell", 40, () -> c.readServer(p ->
        p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock block
            && block.state() == state && p.level().getBlockState(source).isAir()));
    int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
    binding(id);
    return id;
  }

  private void returnBlock(int id, BlockPos hole, BlockState state) {
    c.command(GunCommand.FIRE_ORANGE);
    binding(-1);
    c.await("Block fills the original cell", 60, () ->
        c.readServer(p -> p.level().getBlockState(hole) == state && p.level().getEntity(id) == null)
            && c.readClient(mc -> mc.level.getBlockState(hole) == state && mc.level.getEntity(id) == null));
  }

  private void floorOpening() {
    c.label("Return a block to a dirt path");
    var hole = new BlockPos(24, 80, 2);
    var path = Blocks.DIRT_PATH.defaultBlockState();
    c.server(p -> Arena.fill(p.level(), 23, 80, 1, 25, 80, 3, Blocks.DIRT_PATH));
    c.teleport(24.65, 81, 1.65, 0, 64);
    c.startTiming("path-opening");
    try {
      int id = liftBlock(hole, path);
      c.look(0, 15, 10);
      c.await("Path clears the floor", 40, () -> c.readServer(p -> p.level().getEntity(id).getY() > 81.4));
      var insertion = watch(id, .65);
      c.look(0, 64, 10);
      c.await("Path enters the hole on server and client", 40, () ->
          c.readServer(p -> hole.equals(BlockPos.containing(p.level().getEntity(id).getBoundingBox().getCenter())))
              && c.readClient(mc -> insertion.center != null && hole.equals(BlockPos.containing(insertion.center))));
      insertion.verify(c, "pathInsertion");
      returnBlock(id, hole, path);
      c.photo("restored-path");
    } finally {
      c.client(mc -> active = null);
      c.stopTiming();
      c.server(p -> Arena.fill(p.level(), 23, 80, 1, 25, 80, 3, Blocks.AIR));
    }
  }

  private enum Wall {
    FLAT("wall"), SLABS("slab wall"), INSIDE("inside corner"), OUTSIDE("outside corner");

    final String label;

    Wall(String label) {
      this.label = label;
    }
  }

  private void wallOpening(Wall wall) {
    c.label("Return a block to the " + wall.label);
    var hole = new BlockPos(24, 81, 4);
    var state = (wall == Wall.SLABS ? Blocks.STONE_SLAB : Blocks.OAK_LOG).defaultBlockState();
    boolean diagonal = wall == Wall.OUTSIDE;
    if (diagonal) c.teleport(23.1, 80, 3.1, -45, 0);
    else c.teleport(24.65, 80, 2.4, 0, wall == Wall.SLABS ? 10 : 0);
    c.server(p -> {
      if (diagonal) {
        Arena.fill(p.level(), 24, 80, 4, 27, 82, 4, Blocks.STONE);
        Arena.fill(p.level(), 24, 80, 5, 24, 82, 7, Blocks.STONE);
      } else {
        Arena.fill(p.level(), 23, 80, 4, 25, 82, 5, Blocks.STONE);
        if (wall == Wall.SLABS) Arena.fill(p.level(), 23, 81, 4, 25, 81, 4, Blocks.STONE_SLAB);
        if (wall == Wall.INSIDE) Arena.fill(p.level(), 25, 80, 0, 25, 82, 3, Blocks.STONE);
      }
      p.level().setBlockAndUpdate(hole, state);
    });
    String name = wall.label.replace(' ', '-');
    c.startTiming(wall == Wall.FLAT ? "block-opening" : name);
    try {
      int id = liftBlock(hole, state);
      c.keys("back");
      c.await("Block clears the wall", 40, () -> c.readServer(p -> p.level().getEntity(id).getZ() < 3.2));
      c.keys();
      if (wall == Wall.SLABS) c.look(0, 0, 4);
      c.await("Block is clear of the opening and above its center", 30, () -> c.readServer(p -> {
        var center = p.level().getEntity(id).getBoundingBox().getCenter();
        return center.z < 3.2 && center.y > 81.6;
      }));
      var insertion = watch(id, .55);
      c.keys("forward");
      // At the corner the gun's hold point moves past both walls before we let go.
      c.await("Player approaches the opening", 40, () ->
          c.readClient(mc -> mc.player.getZ() >= (diagonal ? 3.55 : 2.1)));
      c.keys();
      c.await("Block fits in the opening on server and client", 40, () ->
          c.readServer(p -> insideOpening(p.level().getEntity(id).getBoundingBox().getCenter(), hole, wall))
              && c.readClient(mc -> mc.player.getDeltaMovement().horizontalDistanceSqr() < 1e-5
                  && insideOpening(insertion.center, hole, wall)));
      insertion.verify(c, wall == Wall.FLAT ? "blockInsertion" : name);
      returnBlock(id, hole, state);
      c.photo("restored-" + name);
    } finally {
      c.keys();
      c.client(mc -> active = null);
      c.stopTiming();
      c.server(p -> Arena.fill(p.level(), 23, 80, 0, 27, 82, 7, Blocks.AIR));
    }
  }

  private static boolean insideOpening(Vec3 center, BlockPos hole, Wall wall) {
    if (center == null) return false;
    var offset = center.subtract(Vec3.atCenterOf(hole));
    double clearance = wall == Wall.SLABS ? .25 : 0;
    return Math.abs(offset.x) <= .011 && Math.abs(offset.y) < clearance + 1e-5 && Math.abs(offset.z) < .35;
  }

  private void rejectSupport(BlockPos support, Direction face) {
    c.label("Try to lift the portal backing from the " + face.getName());
    var eye = Vec3.atCenterOf(support.relative(face, 2));
    c.teleport(eye.x, 80, eye.z, face.getOpposite().toYRot(), 0);
    c.aim(Vec3.atCenterOf(support), 6);
    c.await("Aiming at the exposed face of the stone", 30, () -> c.readClient(mc ->
        mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(support)
            && hit.getDirection() == face));
    c.server(p -> {
      PortalServerEvents.receiveGunCommand(p, GunCommand.TOGGLE_GRAB);
      c.check(CarryBindings.heldEntityId(p.level(), p.getId()) < 0 && p.level().getBlockState(support).is(Blocks.STONE),
          "The gun leaves the backing intact from the " + face.getName());
    });
  }

  private void pullBlock(PortalLink pair) {
    c.label("Pull a grindstone through the portal and throw it");
    c.teleport(Arena.IN, 80, 4.35, 0, 0);
    var source = new BlockPos(30, 81, -3);
    var state = Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR);
    c.server(p -> p.level().setBlockAndUpdate(source, state));
    c.await("Grindstone visible beyond the opening", 60, () ->
        c.readClient(mc -> mc.level.getBlockState(source) == state));
    c.startTiming("block-portal");
    try {
      c.aim(pair.transform().inversePoint(Vec3.atCenterOf(source)), 6);
      c.command(GunCommand.TOGGLE_GRAB);
      c.await("Block held through the portal", 60, () -> c.readServer(p ->
          p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock block
              && block.state() == state && !CarryBindings.route(block).isEmpty()));
      int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
      binding(id);
      c.look(0, 16, 5);
      c.keys("back");
      c.await("Block follows the gun out of the portal", 45, () -> crossed(id, pair.inverse())
          && c.readServer(p -> p.level().getEntity(id).getZ() < Arena.FRONT.z - .6));
      c.keys();
      c.look(90, 0, 22);
      c.await("Grindstone aligned for launch", 40, () -> c.readServer(p ->
          p.level().getEntity(id).getBoundingBox().getCenter().distanceTo(
              p.getEyePosition().add(-CarryAnchor.DISTANCE, 0, 0)) < .01));
      c.command(GunCommand.FIRE_BLUE);
      c.look(90, 10, 8);
      binding(-1);
      c.await("Thrown grindstone retains its mounting face beyond arm's reach", 60, () -> c.readServer(p -> {
        if (p.level().getEntity(id) != null || !p.level().getBlockState(source).isAir()) return false;
        for (var pos : BlockPos.betweenClosed(new BlockPos(16, 80, -6), new BlockPos(20, 80, 4)))
          if (p.level().getBlockState(pos) == state.rotate(Rotation.CLOCKWISE_90)) return true;
        return false;
      }) && c.readClient(mc -> mc.level.getEntity(id) == null));
    } finally {
      c.keys();
      c.stopTiming();
    }
  }

  private void turnLog() {
    c.label("Turn a horizontal log and release mid-turn");
    var source = new BlockPos(22, 80, -2);
    var target = source.west(2);
    var wall = target.above().south();
    var log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
    var across = log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
    c.teleport(22.5, 80, -3, 0, 0);
    try {
      c.server(p -> p.level().setBlockAndUpdate(source, log));
      c.aim(Vec3.atCenterOf(source), 7);
      c.await("Aiming at the log", 40, () -> c.readClient(mc ->
          mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(source)));
      c.command(GunCommand.TOGGLE_GRAB);
      c.await("Log leaves the grid", 40, () -> c.readServer(p -> p.level().getBlockState(source).isAir()));
      int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
      for (int yaw : new int[]{49, 50, 41, 40, 49}) {
        c.look(yaw, 0, yaw == 49 ? 10 : 4);
        var expected = yaw == 50 || yaw == 41 ? across : log;
        c.await("Log axis at " + yaw + " degrees", 30, () -> c.readServer(p ->
            p.level().getEntity(id) instanceof CarriedBlock block && block.state() == expected
                && CarryBlockChecks.steadyAt(block, CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle())))
            && c.readClient(mc -> mc.level.getEntity(id) instanceof CarriedBlock block && block.state() == expected));
      }
      // The end poses fit, but the rotating corner would sweep through this wall.
      c.server(p -> p.level().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState()));
      c.look(50, 0, 3);
      c.await("Log reaches the wall", 30, () -> c.readServer(p -> p.getYRot() == 50
          && CarryBlockChecks.steadyAt(p.level().getEntity(id), CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()))));
      c.server(p -> {
        c.check(((CarriedBlock) p.level().getEntity(id)).state() == log, "The wall blocks the turn");
        p.level().removeBlock(wall, false);
      });
      c.await("Corner clears the wall", 20, () -> c.readClient(mc ->
          mc.level.getEntity(id) instanceof CarriedBlock block && block.state() == across));
      c.command(GunCommand.FIRE_ORANGE);
      c.aim(Vec3.atCenterOf(target), 7);
      c.await("Log lands with the selected axis", 60, () -> c.readServer(p ->
          p.level().getEntity(id) == null && p.level().getBlockState(target) == across)
          && c.readClient(mc -> mc.level.getBlockState(target) == across));
    } finally {
      c.server(p -> {
        p.level().removeBlock(wall, false);
        p.level().removeBlock(source, false);
        p.level().removeBlock(target, false);
      });
    }
  }

  private void grass() {
    c.label("Lift grass and slide it onto the nearest cell");
    c.teleport(30.5, 80, 5.5, 0, 0);
    var source = new BlockPos(30, 80, 7);
    var target = new BlockPos(32, 80, 5);
    var grass = Blocks.GRASS_BLOCK.defaultBlockState();
    c.server(p -> p.level().setBlockAndUpdate(source, grass));
    c.await("Grass reached the client", 60, () ->
        c.readClient(mc -> mc.level.getBlockState(source) == grass));
    c.aim(Vec3.atCenterOf(source), 8);
    try (var pixels = new CarryBlockPixels()) {
      moveGrass(source, target);
      c.photo("placed-grass");
      pixels.verify(c, "grass");
    }
    c.server(p -> p.level().setBlockAndUpdate(target, Blocks.AIR.defaultBlockState()));
  }

  private void moveGrass(BlockPos source, BlockPos target) {
    var grass = Blocks.GRASS_BLOCK.defaultBlockState();
    c.mark("lift");
    c.command(GunCommand.TOGGLE_GRAB);
    c.await("A grass block is held", 60, () -> c.readServer(p ->
        p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock block
            && block.state() == grass && p.level().getBlockState(source).isAir()));
    int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
    binding(id);
    c.await("Grass leaves its section", 60, () -> c.readClient(mc ->
        mc.level.getBlockState(source).isAir() && mc.level.getEntity(id) instanceof CarriedBlock block
            && block.origin().equals(source) && block.state() == grass));
    var held = watch(id, .65);
    c.look(-80, -8, 24);
    c.await("Block follows the gun off the grid", 40, () -> c.readServer(p -> {
      var block = p.level().getEntity(id);
      return block instanceof CarriedBlock grassBlock && grassBlock.turns() == 0
          && block.getY() > 81.2 && block.getZ() > 5.8 && block.getZ() < 5.95
          && CarryBlockChecks.steadyAt(block, CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()));
    }));
    held.verify(c, "blockHold");
    c.mark("fall");
    var falling = watch(id, .55);
    c.command(GunCommand.FIRE_ORANGE);
    c.await("Released block falls under normal gravity", 20, () -> c.readServer(p -> {
      var block = p.level().getEntity(id);
      return block != null && block.getDeltaMovement().y < 0 && block.getGravity() == p.getGravity();
    }));
    c.aim(Vec3.atCenterOf(target), 8);
    binding(-1);
    c.await("Grass becomes terrain at the nearest supported position", 80, () ->
        c.readServer(p -> p.level().getEntity(id) == null && p.level().getBlockState(target) == grass)
            && c.readClient(mc -> mc.level.getEntity(id) == null && mc.level.getBlockState(target) == grass));
    falling.verify(c, "blockLanding");
    c.expect(falling.sliding && falling.center.distanceTo(Vec3.atCenterOf(target)) < .08,
        "The rendered block falls, then slides along the ground before placement");
    c.mark("placed");
  }

  private int target(String type) {
    boolean slime = type.equals("slime");
    var at = c.readServer(p -> p.position().add(0, 0, slime ? 1.17 : 1.5));
    int id = arena.spawn(type, at, entity -> {
      if (slime) {
        // Spawned directly, without natural spawn finalization, the slime defaults to size one.
        if (entity.getBbWidth() > .6) throw new AssertionError("Expected a size-one slime");
        ((Mob) entity).setHealth(1);
      }
    });
    c.aim(at.add(0, slime ? .28 : 1.2, 0), 7);
    c.ticks(2);
    return id;
  }

  private void grab(int id) {
    c.command(GunCommand.TOGGLE_GRAB);
    binding(id);
  }

  private void binding(int expected) {
    c.await("Carry target synchronized to " + expected, 60, () ->
        c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()) == expected)
            && c.readClient(mc -> CarryBindings.heldEntityId(mc.level, mc.player.getId()) == expected));
  }

  private void orbit() {
    c.label("Hold, circle and release");
    int id = target("armor_stand");
    var pickup = watch(id, .55);
    grab(id);
    c.look(0, 8, 6);
    c.await("Stand reaches the hold point", 20, () -> c.readClient(mc ->
        pickup.center != null && pickup.error < .2));
    pickup.verify(c, "grab");
    c.metric("grabRetreat", pickup.retreat);
    c.expect(pickup.retreat < .08, "Stand moves towards the hold point without snapping back");
    circle(id);
    var drop = watch(id, .4);
    var start = c.readServer(p -> p.level().getEntity(id).position());
    c.command(GunCommand.FIRE_ORANGE);
    c.look(18, 8, 4);
    binding(-1);
    c.await("Stand settles after right click", 30, () -> c.readServer(p -> {
      var entity = p.level().getEntity(id);
      return entity != null && entity.onGround();
    }));
    var end = c.readServer(p -> p.level().getEntity(id).position());
    c.check(Math.hypot(start.x - end.x, start.z - end.z) < .35, "Right click does not throw");
    c.await("Client sees the stand touch the floor", 20, () -> c.readClient(mc ->
        drop.center != null && Math.abs(drop.height) < .05));
    c.ticks(6);
    drop.verify(c, "drop");
    c.metric("dropRebound", drop.rebound);
    c.metric("dropDrift", drop.drift);
    c.expect(drop.drift < .15, "Turning after release does not drag the stand sideways");
    c.expect(drop.peak > .2 && Math.abs(drop.height) < .05 && drop.rebound < .08,
        "Released stand settles visibly on the floor (peak " + drop.peak + ", final " + drop.height
            + ", rebound " + drop.rebound + ")");
    arena.discard(id);
  }

  private Motion watch(int id, double speed) {
    return c.readClient(mc -> active = new Motion(id, speed));
  }

  public static void rendered(Entity entity, float partial, Vec3 point) {
    var pixels = CarryBlockPixels.current();
    if (pixels != null && point != null && entity instanceof CarriedBlock block
        && block.landing() != null && CarriedBlockHandoff.gridCenter(block) == null)
      pixels.slide(point.distanceTo(block.feet(block.landing()).add(0, block.getBbHeight() * .5, 0)));
    var approach = centering;
    if (approach != null && entity.getId() == approach.id && point != null)
      approach.sample(point, entity.tickCount + (double) partial);
    var probe = active;
    if (probe == null || entity.getId() != probe.id) return;
    // Include the handoff to vanilla interpolation after the last carry snapshot.
    if (point == null) {
      var previous = new Vec3(entity.xOld, entity.yOld, entity.zOld);
      point = previous.lerp(entity.position(), partial).add(0, entity.getBbHeight() * .5, 0);
    }
    probe.sample(entity, point, entity.tickCount + (double) partial);
  }

  public static void attitude(Entity entity, float partial, Quaternionf cart, Quaternionf correction) {
    var probe = active;
    if (probe == null || probe.id != entity.getId() || probe.passage == null || probe.center == null) return;
    var pose = new Quaternionf();
    if (cart != null) pose.set(cart);
    else if (entity instanceof CarriedBlock block)
      pose.rotationY((float) Math.toRadians(-90 * block.portalTurns()));
    if (correction != null) pose.premul(correction);
    probe.sampleAttitude(pose, entity.tickCount + (double) partial);
  }

  public static void particle(boolean poof, double x, double y, double z) {
    var probe = active;
    // Only the thrown slime can emit these particles in the isolated arena. Its AI
    // can move it laterally in flight, so the launch line cannot identify the splash.
    if (probe == null) return;
    if (poof) {
      probe.deathParticles++;
      probe.deathParticleHeight += y;
    } else probe.landingParticles.add(new Vec3(x, y, z));
  }

  private void circle(int stand) {
    // The orbit peaks at 180*pi/100 degrees per tick, about .21 blocks per tick.
    var orbit = watch(stand, .27);
    c.motion(100, t -> new Course.Pose(180 * (1 - Math.cos(Math.PI * t)), 8), () -> {
      for (int heading : new int[]{90, 180, 270, 360}) {
        c.await("Reached " + heading + " degrees", 110, () -> c.readClient(mc -> mc.player.getYRot() >= heading - .05));
        double visual = c.readClient(mc -> orbit.error);
        double server = c.readServer(p -> p.level().getEntity(stand).getBoundingBox().getCenter()
            .distanceTo(CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle())));
        c.metric("orbitVisualError" + heading, visual);
        c.metric("orbitServerError" + heading, server);
        c.expect(visual < 1 && server < 1, "Stand follows the muzzle at " + heading + " degrees"
            + " (visual error " + visual + ", server error " + server + ")");
      }
    });
    c.ticks(6);
    orbit.verify(c, "orbit");
    c.metric("orbitMaxVisualError", orbit.maxError);
    c.metric("orbitReverseDegrees", orbit.reverse);
    c.expect(orbit.maxError < .5 && orbit.reverse < 2,
        "Stand stays within one stand width of the moving hold point without reversing");
  }

  private void minecart() {
    c.label("Lift a minecart off the rails and drop it back");
    c.teleport(Arena.IN, 80, .5, 0, 0);
    var rail = new BlockPos(24, 80, 2);
    c.server(p -> p.level().setBlockAndUpdate(rail, Blocks.RAIL.defaultBlockState()));
    int id = arena.spawn("minecart", Vec3.atBottomCenterOf(rail), cart -> {});
    try {
      c.aim(Vec3.atCenterOf(rail), 8);
      grab(id);
      c.look(0, -10, 12);
      c.await("Minecart leaves the track and settles at the crosshair", 40, () -> c.readServer(p -> {
        var cart = p.level().getEntity(id);
        return cart != null && EntityMotion.minecartOnRails(cart) == null
            && CarryBlockChecks.steadyAt(cart, CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()));
      }));
      // The cart renderer can project the model onto a rail even when both sides agree on its position.
      var frame = c.frame();
      c.save("held-cart", frame);
      // Shaders tint the metal blue. Compare it to the sky on both sides at the same elevation.
      int metal = 0, total = 0;
      int offset = frame.getWidth() * 18 / 100;
      for (int y = frame.getHeight() * 43 / 100; y < frame.getHeight() / 2; y += 4) {
        for (int x = frame.getWidth() * 45 / 100; x < frame.getWidth() * 55 / 100; x += 4) {
          int sky = Math.min(frame.getRGB(x - offset, y) & 255, frame.getRGB(x + offset, y) & 255);
          if ((frame.getRGB(x, y) & 255) + 50 < sky) metal++;
          total++;
        }
      }
      c.expect(metal > total * .5, "The minecart is visible against the sky at the crosshair");
      var drop = watch(id, .45);
      c.command(GunCommand.FIRE_ORANGE);
      // Under latency the cart can reach the rails before the release reaches the client.
      c.await("Released minecart falls above the track", 20, () -> c.readServer(p -> {
        var cart = p.level().getEntity(id);
        return cart.getY() > rail.getY() + .5 && cart.getDeltaMovement().y < 0;
      }));
      binding(-1);
      c.await("Minecart returns to the track", 40, () -> c.readServer(p ->
          EntityMotion.minecartOnRails(p.level().getEntity(id)) != null));
      c.await("Client sees the minecart land", 30, () -> c.readClient(mc ->
          drop.center != null && drop.height < .1
              && !PortalixClient.carryController().predicted(mc.level.getEntity(id))));
      drop.verify(c, "cartDrop");
      c.expect(drop.peak > 1 && drop.rebound < .08, "Minecart drops without bouncing back");
    } finally {
      c.client(mc -> active = null);
      arena.discard(id);
      c.server(p -> p.level().removeBlock(rail, false));
    }
  }

  private void floorToWall() {
    c.label("Drop a minecart off-center through a floor portal");
    c.startTiming("carry-floor");
    var source = new BlockPos(23, 80, 0);
    int cart = arena.spawn("minecart", new Vec3(Arena.IN, 80, 1.75), entity -> {});
    try {
      c.aim(new Vec3(Arena.IN, 80.35, 1.75), 8);
      grab(cart);
      c.look(0, 0, 10);
      var pair = c.readServer(p -> {
        Arena.fill(p.level(), 24, 84, 8, 24, 85, 8, Blocks.IRON_BLOCK);
        var dimension = p.level().dimension();
        var up = new Vec3(0, 1, 0);
        return Portals.pair(p, arena.gun, c.variant(),
            new PortalEndpoint(dimension, new Vec3(24.35, 80, 2.5), up, new Vec3(0, 0, 1), 1, 2),
            new PortalEndpoint(dimension, new Vec3(Arena.IN, 85, 8), new Vec3(0, 0, -1), up, 1, 2));
      });
      arena.awaitPair(pair);
      var held = watch(cart, .5);
      held.passage = pair;
      c.look(0, 52, 16);
      c.await("Held minecart emerges from the wall", 40, () -> crossed(cart, pair)
          && c.readClient(mc -> held.peak > 3.8));
      c.expect(c.readServer(p -> p.level().getEntity(cart).getXRot() == 0),
          "A held minecart has no rail slope at the wall");
      c.look(0, 0, 16);
      c.await("Held minecart returns through the floor", 40, () -> crossed(cart, pair.inverse())
          && c.readClient(mc -> held.height > 1 && held.height < 2));
      c.client(mc -> active = null);
      c.expect(held.transfers == 2, "Held minecart crosses once each way");
      held.verifyAttitude(c, "heldCart");
      c.await("Minecart steady above the opening", 40, () -> c.readServer(p ->
          CarryBlockChecks.steadyAt(p.level().getEntity(cart), CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()))));
      var drop = watch(cart, .5);
      drop.passage = pair;
      c.command(GunCommand.FIRE_ORANGE);
      binding(-1);
      c.await("Minecart crosses the floor", 30, () -> crossed(cart, pair));
      c.await("Minecart lands below the wall", 60, () -> c.readServer(p -> p.level().getEntity(cart).onGround()));
      c.client(mc -> active = null);
      c.expect(drop.peak > 4, "Client sees the minecart emerge high on the wall before landing");
      drop.verifyAttitude(c, "cart");
      arena.discard(cart);

      c.label("Lower a grindstone through the floor and lift it back");
      var stone = Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR);
      c.server(p -> p.level().setBlockAndUpdate(source, stone));
      c.aim(Vec3.atCenterOf(source), 12);
      c.command(GunCommand.TOGGLE_GRAB);
      c.await("Grindstone lifted", 40, () -> c.readServer(p ->
          p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock));
      int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
      binding(id);
      c.look(0, 0, 14);
      var rim = c.readServer(p -> {
        Arena.fill(p.level(), 20, 77, -2, 28, 78, 5, Blocks.STONE);
        var floor = new PortalEndpoint(p.level().dimension(), new Vec3(24.72, 80, 1.44),
            new Vec3(0, 1, 0), new Vec3(-1, 0, -.007).normalize(), 1, 2);
        return Portals.pair(p, arena.gun, c.variant(), floor, pair.exit().endpoint());
      });
      arena.awaitPair(rim);
      var block = watch(id, .5);
      block.passage = rim;
      long sequence = c.readServer(p -> EntityPortalState.of(p.level().getEntity(id)).crossingSequence());
      c.look(-2, 55, 12);
      c.await("Grindstone emerges from wall", 40, () -> crossed(id, rim) && c.readClient(mc -> block.peak > 3.8));
      // Sweep the aim off the ellipse while the hold point is still below the floor.
      c.look(-2, 50, 12);
      c.look(8, 50, 14);
      c.look(8, 0, 12);
      c.await("Grindstone returns through floor", 40, () -> crossed(id, rim.inverse())
          && c.readClient(mc -> block.height > 1 && block.height < 2));
      c.client(mc -> active = null);
      long crossings = c.readServer(p -> EntityPortalState.of(p.level().getEntity(id)).crossingSequence()) - sequence;
      c.metric("grindstoneCrossings", crossings);
      c.metric("grindstoneVisibleCrossings", block.transfers);
      c.expect(crossings == 2 && block.transfers == 2, "Grindstone crosses once each way at the rim");
      block.verifyAttitude(c, "grindstone");
      c.look(90, 30, 12);
      c.command(GunCommand.FIRE_ORANGE);
      binding(-1);
      c.await("Grindstone lands", 60, () -> c.readServer(p -> p.level().getEntity(id) == null));
    } finally {
      c.client(mc -> active = null);
      arena.discard(cart);
      c.server(p -> {
        Portals.registry().clear(arena.gun);
        Arena.fill(p.level(), 24, 84, 8, 24, 85, 8, Blocks.AIR);
        Arena.fill(p.level(), 21, 80, 0, 23, 80, 0, Blocks.AIR);
        Arena.fill(p.level(), 20, 77, -2, 28, 78, 5, Blocks.AIR);
      });
      c.stopTiming();
    }
  }

  private enum Takeover {
    BACK("carry-around-wall"), SIDE("carry-around-corner"),
    DOUBLE("double-around-wall"), STRADDLING("double-straddling");

    final String recording;

    Takeover(String recording) {
      this.recording = recording;
    }
  }

  private void aroundCorner(Takeover mode) {
    boolean opposite = mode != Takeover.SIDE;
    boolean paired = mode == Takeover.DOUBLE || mode == Takeover.STRADDLING;
    boolean straddling = mode == Takeover.STRADDLING;
    var side = opposite ? Direction.SOUTH : Direction.EAST;
    c.label(straddling ? "Take over the exposed half after pulling the chest back across the plane"
        : "Walk around a portal support to take over a " + (paired ? "double chest" : "chest")
            + " directly from the " + (opposite ? "back" : "side"));
    c.teleport(Arena.IN, 80, paired ? 1.5 : 4.4, 0, 0);
    var support = new BlockPos(24, 80, 5);
    var source = paired ? support.north(3) : support.relative(side, 2);
    var normal = Vectors.unit(side);
    var exit = new Vec3(Arena.IN, 81, 5.5).add(normal.scale(.5));
    // Leave a full block between the portal and the corner so the ray loses
    // the opening before the holder can see the double chest directly.
    int edge = paired ? 26 : 25;
    var chest = Blocks.CHEST.defaultBlockState()
        .setValue(ChestBlock.FACING, paired ? Direction.EAST : Direction.NORTH)
        .setValue(ChestBlock.TYPE, paired ? ChestType.LEFT : ChestType.SINGLE);
    var pair = c.readServer(p -> {
      Arena.fill(p.level(), 24, 80, 5, edge - 1, 81, 5, Blocks.IRON_BLOCK);
      p.level().setBlock(source, chest, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
      if (paired) p.level().setBlock(source.south(), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT),
          Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
      var dimension = p.level().dimension();
      var up = new Vec3(0, 1, 0);
      return Portals.pair(p, arena.gun, c.variant(),
          new PortalEndpoint(dimension, Arena.FRONT, new Vec3(0, 0, -1), up, 1, 2),
          new PortalEndpoint(dimension, exit, normal, up, 1, 2));
    });
    arena.awaitPair(pair);
    c.startTiming(mode.recording);
    try {
      int id;
      if (paired) {
        c.aim(Vec3.atCenterOf(source), 6);
        id = liftBlock(source, chest);
        c.look(0, 17, 8);
        c.keys("forward");
        c.await("Chest passes the entrance", 40, () -> crossed(id, pair));
        c.keys();
        if (straddling) {
          var start = c.readClient(mc -> mc.player.position());
          double reach = CarryAnchor.DISTANCE * Math.cos(Math.toRadians(17));
          var end = new Vec3(Arena.IN, 80, Arena.FRONT.z - reach - 1.0 / 16);
          c.motion(8, t -> new Course.Pose(0, 17, start.lerp(end, t)));
          c.await("Center returns but the far half remains through the portal", 40, () ->
              crossed(id, pair.inverse()) && c.readServer(p -> {
                var block = p.level().getEntity(id);
                double depth = Arena.FRONT.z - block.getZ();
                return depth > 0 && depth < .125 && block.getBoundingBox().maxZ > Arena.FRONT.z;
              }));
          c.keys("left");
          c.await("Aim clears the entrance", 30, () -> c.readClient(mc -> mc.player.getX() > 25));
        }
      } else {
        c.aim(pair.transform().inversePoint(Vec3.atCenterOf(source)), 6);
        c.command(GunCommand.TOGGLE_GRAB);
        c.await("Chest held through the entrance", 40, () -> c.readServer(p ->
            p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock block
                && !CarryBindings.route(block).isEmpty()));
        id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
        binding(id);
      }
      long crossings = c.readServer(p -> EntityPortalState.of(p.level().getEntity(id)).crossingSequence());
      var motion = watch(id, .5);
      if (opposite) {
        c.keys("left", "forward");
        c.await("Holder clears the edge of the wall", 30, () -> c.readClient(mc -> mc.player.getX() >= edge + .6));
        c.keys("forward");
        c.await("Holder walks away from the exit", 40, () -> c.readClient(mc -> mc.player.getZ() >= 8));
      } else {
        c.keys("left");
        c.await("Holder walks beside the exit", 30, () -> c.readClient(mc -> mc.player.getX() >= 26));
      }
      c.keys();
      c.await("The same chest follows directly after the handoff", 40, () ->
          c.readServer(p -> p.level().getEntity(id) instanceof CarriedBlock block
              && CarryBindings.heldEntityId(p.level(), p.getId()) == id && CarryBindings.route(block).isEmpty()
              && EntityPortalState.of(block).crossingSequence() == crossings + (straddling ? 1 : 0)
              && block.state() == chest
              && CarryBlockChecks.steadyAt(block, CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle())))
          && c.readClient(mc -> mc.level.getEntity(id) instanceof CarriedBlock block && block.state() == chest
              && CarryBindings.heldEntityId(mc.level, mc.player.getId()) == id && CarryBindings.route(block).isEmpty()
              && motion.center != null && motion.error < .1));
      c.command(GunCommand.FIRE_ORANGE);
      binding(-1);
      c.await("Chest lands in front of the holder", 40, () -> c.readServer(p -> {
        var landing = BlockPos.containing(CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()));
        if (p.level().getEntity(id) != null) return false;
        if (!paired) return p.level().getBlockState(landing) == chest;
        if (p.level().getBlockState(landing) != chest) landing = landing.relative(side.getOpposite());
        return p.level().getBlockState(landing) == chest
            && p.level().getBlockState(landing.relative(side)) == chest.setValue(ChestBlock.TYPE, ChestType.RIGHT);
      }));
    } finally {
      c.keys();
      c.client(mc -> active = null);
      c.stopTiming();
      c.server(p -> {
        Portals.registry().clear(arena.gun);
        Arena.fill(p.level(), 24, 80, 2, 28, 81, 11, Blocks.AIR);
      });
    }
  }

  private void chestThroughWall(boolean paired, Rotation turn) {
    boolean straight = turn == Rotation.NONE;
    String name = !paired ? "chest" : straight ? "double-straight" : "double-turn";
    c.label(!paired ? "Carry a chest around a right angle through two wall portals"
        : "Carry a double chest end-on through " + (straight ? "parallel walls" : "a right angle"));
    c.teleport(Arena.IN + (paired ? .12 : 0), 80, 1.5, 0, 0);
    var source = new BlockPos(24, 80, 2);
    var chest = Blocks.CHEST.defaultBlockState()
        .setValue(ChestBlock.FACING, paired ? Direction.EAST : Direction.NORTH)
        .setValue(ChestBlock.TYPE, paired ? ChestType.LEFT : ChestType.SINGLE);
    var turned = chest.rotate(turn);
    var forward = turn.rotate(Direction.SOUTH);
    var backing = new BlockPos(29, 80, -5);
    var normal = Vectors.unit(forward);
    var exit = Vec3.atCenterOf(backing).add(0, .5, 0).add(normal.scale(.5));
    c.startTiming(name + "-portal");
    try {
      var pair = c.readServer(p -> {
        Arena.fill(p.level(), 24, 80, 5, 24, 81, 5, Blocks.IRON_BLOCK);
        Arena.fill(p.level(), 29, 80, -5, 29, 81, -5, Blocks.IRON_BLOCK);
        p.level().setBlock(source, chest, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (paired) p.level().setBlock(source.south(), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT),
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        var dimension = p.level().dimension();
        var up = new Vec3(0, 1, 0);
        return Portals.pair(p, arena.gun, c.variant(),
            new PortalEndpoint(dimension, Arena.FRONT, new Vec3(0, 0, -1), up, 1, 2),
            new PortalEndpoint(dimension, exit, normal, up, 1, 2));
      });
      arena.awaitPair(pair);
      c.aim(Vec3.atCenterOf(source), 8);
      c.command(GunCommand.TOGGLE_GRAB);
      c.await("Chest lifted", 40, () -> c.readServer(p ->
          p.level().getEntity(CarryBindings.heldEntityId(p.level(), p.getId())) instanceof CarriedBlock));
      int id = c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()));
      binding(id);
      c.look(0, 17, 10);
      var approach = watch(id, .5);
      c.keys("forward");
      c.await("Chest clears the exit before its holder", 40, () -> crossed(id, pair)
          && c.readServer(p -> p.level().getEntity(id).position().subtract(exit).dot(normal) > (paired ? 1 : .65)));
      c.keys();
      c.client(mc -> active = null);
      c.metric(name + "ApproachDistance", approach.nearest);
      c.check(approach.nearest > 1.4 && approach.transfers == 1, "Chest stays ahead of the holder through the opening");
      c.check(c.readServer(p -> p.getZ() < Arena.FRONT.z && ((CarriedBlock) p.level().getEntity(id)).state() == turned),
          "Chest rotates with the exit before its holder crosses");
      c.await("Client sees the same chest orientation through the portal", 20, () -> c.readClient(mc ->
          mc.level.getEntity(id) instanceof CarriedBlock block && block.state() == turned
              && (!paired || block.parts() == 2 && block.state(1) == turned.setValue(ChestBlock.TYPE, ChestType.RIGHT))));
      c.save(name + "-through-wall", c.frame());
      c.keys("forward");
      c.await("Holder joins the chest", 40, () -> c.readServer(p -> {
        var crossing = EntityPortalState.of(p).lastCrossing();
        return crossing != null && crossing.link().equals(pair) && p.position().subtract(exit).dot(normal) > .7;
      }));
      c.keys();
      c.await("Chest steady in front of the holder", 40, () -> c.readServer(p ->
          CarryBlockChecks.steadyAt(p.level().getEntity(id), CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()))));
      c.check(c.readServer(p -> ((CarriedBlock) p.level().getEntity(id)).state() == turned),
          "The holder crossing does not turn the chest again");
      c.command(GunCommand.FIRE_ORANGE);
      binding(-1);
      c.await("Chest lands in the exit orientation", 50, () -> c.readServer(p -> {
        for (var pos : BlockPos.betweenClosed(backing.relative(forward), backing.relative(forward, 7)))
          if (p.level().getBlockState(pos) == turned && (!paired
              || p.level().getBlockState(pos.relative(forward)) == turned.setValue(ChestBlock.TYPE, ChestType.RIGHT)))
            return true;
        return false;
      }));
    } finally {
      c.keys();
      c.client(mc -> active = null);
      c.server(p -> {
        Portals.registry().clear(arena.gun);
        Arena.fill(p.level(), 24, 80, 2, 24, 81, 5, Blocks.AIR);
        var end = backing.relative(forward, 7);
        Arena.fill(p.level(), 29, 80, -5, end.getX(), 81, end.getZ(), Blocks.AIR);
      });
      c.stopTiming();
    }
  }

  private void shortThrow(boolean noAi) {
    c.label(noAi ? "Throw a slime with AI disabled" : "Throw a slime along the floor");
    int id = target("slime");
    try {
      grab(id);
      c.look(0, 0, 12);
      c.await("Slime steady at the crosshair", 40, () -> c.readServer(p ->
          CarryBlockChecks.steadyAt(p.level().getEntity(id), CarryAnchor.holdPosition(p.getEyePosition(), p.getLookAngle()))));
      if (!noAi) c.server(p -> ((Mob) p.level().getEntity(id)).setNoAi(false));
      c.command(GunCommand.FIRE_BLUE);
      c.await(noAi ? "Stationary slime needs no flight updates" : "Flight ends on landing while still moving",
          40, () -> c.readServer(p -> {
            var slime = p.level().getEntity(id);
            if (slime == null || CarryBindings.holderId(slime) >= 0 || PortalServerEvents.inCarryFlight(slime))
              return false;
            return noAi ? !slime.onGround() : slime.onGround() && slime.getDeltaMovement().horizontalDistance() > .01;
          }));
      binding(-1);
      c.await("Client returns the slime to vanilla movement", 40, () -> c.readClient(mc -> {
        var slime = mc.level.getEntity(id);
        return slime != null && !PortalixClient.carryController().predicted(slime);
      }));
    } finally {
      arena.discard(id);
    }
  }

  private void throwSlime() {
    c.label("Throw a small slime");
    int id = target("slime");
    grab(id);
    c.look(0, 0, 7);
    c.server(p -> ((Mob) p.level().getEntity(id)).setNoAi(false));
    c.motion(15, t -> new Course.Pose(0, -89 * (.5 - .5 * Math.cos(Math.PI * t))));
    var flight = watch(id, 1.9);
    // A high throw combines the gun's impulse with the upward motion of the holder.
    double beforeJump = c.readServer(p -> p.level().getEntity(id).getY());
    c.keys("jump");
    try {
      c.await("Slime rises with the jumping player", 10, () ->
          c.readServer(p -> p.level().getEntity(id).getY() > beforeJump + .3));
      c.command(GunCommand.FIRE_BLUE);
    } finally {
      c.keys();
    }
    c.await("Slime launched by server", 20, () ->
        c.readServer(p -> CarryBindings.heldEntityId(p.level(), p.getId()) < 0));
    var velocity = c.readServer(p -> p.level().getEntity(id).getDeltaMovement());
    c.metric("throwVerticalSpeed", velocity.y);
    c.check(velocity.y > .85, "Left click launches the slime upwards");
    c.check(c.readServer(p -> PortalServerEvents.inCarryFlight(p.level().getEntity(id))),
        "The rising slime still receives flight updates");
    // Turn near the zenith, then tilt towards the landing zone on a fixed schedule.
    // The camera never consumes a slime position, even on a delayed connection.
    c.motion(34, t -> {
      double yaw = 90 * (1 - Math.cos(Math.PI * Math.min(1, t * 2.5)));
      double tilt = Math.max(0, (t - .50) / .50);
      return new Course.Pose(yaw, -89 + 96 * tilt * tilt * (3 - 2 * tilt));
    }, () -> {
      binding(-1);
      c.await("Turned away from launch direction", 20, () -> c.readClient(mc -> mc.player.getYRot() > 179));
      c.keys("back");
      try {
        observeLanding(id, flight);
      } finally {
        c.keys();
      }
    });
    c.await("Client renders the dying slime", 30, () -> c.readClient(mc -> flight.dying));
    c.await("Slime disappears in a puff of smoke", 40, () -> c.readClient(mc -> flight.deathParticles > 0));
    flight.verify(c, "throw");
    // The landing ring is emitted at the feet. Vanilla scatters the death cloud around the body.
    double cloud = flight.deathParticleHeight / flight.deathParticles - flight.impact.y;
    double height = 0, radius = 0;
    for (var particle : flight.landingParticles) {
      height = Math.max(height, Math.abs(particle.y - flight.impact.y));
      radius = Math.max(radius, particle.subtract(flight.impact).horizontalDistance());
    }
    c.metric("slimeLandingParticles", flight.landingParticles.size());
    c.metric("slimeLandingParticleHeight", height);
    c.metric("slimeLandingParticleRadius", radius);
    c.metric("slimeDeathParticles", flight.deathParticles);
    c.metric("slimeDeathParticleHeight", cloud);
    c.expect(!flight.landingParticles.isEmpty() && height < .08 && radius < .6,
        "Slime landing particles appear at the point of impact");
    c.expect(cloud > -.2 && cloud < .8, "Death particles surround the grounded slime");
    c.metric("throwVisualHeight", flight.peak);
    c.metric("throwDeathHeight", flight.deathHeight);
    c.metric("throwRebound", flight.rebound);
    c.expect(flight.peak > 6 && flight.rebound < .15, "Client sees a single arc without a second launch");
    c.expect(Math.abs(flight.deathHeight) < .25 && Math.abs(flight.height) < .05,
        "Slime dies at floor level on the client");
    arena.discard(id);
  }

  private void observeLanding(int id, Motion motion) {
    double peak = 0;
    for (int step = 0; step < 50; step++) {
      var flight = c.readServer(p -> {
        var slime = (Mob) p.level().getEntity(id);
        if (slime == null) throw new AssertionError("Slime despawned before death was observed");
        return new Flight(slime.position(), slime.isDeadOrDying());
      });
      peak = Math.max(peak, flight.position.y - 80);
      if (step == 16) c.keys();
      c.ticks(1);
      if (flight.died) {
        c.check(Math.abs(flight.position.y - 80) < .05, "Slime reached the floor before dying");
        motion.impact = flight.position;
        break;
      }
    }
    c.metric("throwHeight", peak);
    c.check(peak > 6 && motion.impact != null, "Small slime dies on landing after a high throw");
  }

  private record Flight(Vec3 position, boolean died) {}

  private static final class Motion {
    final int id;
    final double speed;
    Vec3 center;
    String jump;
    int samples, transfers;
    PortalLink passage;
    Quaternionf previousPose;
    double poseTime, excessDegrees;
    boolean intermediate;
    double previousTime, largestStep, excess;
    double nearest = Double.POSITIVE_INFINITY;
    double farthest, retreat, startX, drift;
    double error, maxError, heading, reverse;
    double height, peak, low, rebound, deathHeight;
    Vec3 impact;
    final ArrayList<Vec3> landingParticles = new ArrayList<>();
    int deathParticles;
    double deathParticleHeight;
    boolean dying;
    boolean sliding;

    Motion(int id, double speed) {
      this.id = id;
      this.speed = speed;
    }

    void sample(Entity entity, Vec3 point, double time) {
      if (center != null) {
        if (time == previousTime && point.equals(center)) return;
        double step = point.distanceTo(center);
        if (step > CarryAnchor.DISTANCE * 2) transfers++;
        largestStep = Math.max(largestStep, step);
        // A slow frame spans more of the trajectory. An instantaneous correction does not.
        double extra = step - speed * (time - previousTime);
        if (extra > excess) {
          excess = extra;
          jump = center + " -> " + point + " in " + (time - previousTime) + " ticks";
        }
      }
      center = point;
      previousTime = time;
      samples++;

      if (samples == 1) startX = point.x;
      drift = Math.max(drift, Math.abs(point.x - startX));
      farthest = Math.max(farthest, point.z);
      retreat = Math.max(retreat, farthest - point.z);

      var player = Minecraft.getInstance().player;
      var eye = player.getEyePosition();
      nearest = Math.min(nearest, point.distanceTo(eye));
      error = point.distanceTo(CarryAnchor.holdPosition(eye, player.getLookAngle()));
      maxError = Math.max(maxError, error);
      double angle = Math.toDegrees(Math.atan2(eye.x - point.x, point.z - eye.z));
      double yaw = player.getYRot();
      double unwrapped = yaw + Mth.wrapDegrees(angle - yaw);
      heading = Math.max(heading, unwrapped);
      reverse = Math.max(reverse, heading - unwrapped);

      height = point.y - entity.getBbHeight() * .5 - 80;
      if (entity instanceof CarriedBlock block && block.landing() != null && Math.abs(height) < .035) {
        double remaining = point.distanceTo(block.feet(block.landing()).add(0, block.getBbHeight() * .5, 0));
        sliding |= remaining > .06 && remaining < .30;
      }
      // A dip bounded by two higher points is a rollback even below the previous peak.
      if (samples > 1) rebound = Math.max(rebound, Math.min(peak, height) - low);
      low = samples == 1 || height > peak ? height : Math.min(low, height);
      peak = Math.max(peak, height);
      if (!dying && entity instanceof Mob mob && mob.isDeadOrDying()) {
        dying = true;
        deathHeight = height;
      }
    }

    void sampleAttitude(Quaternionf pose, double time) {
      // Compare the complete model orientation in the entrance frame, including yaw.
      if ((transfers & 1) != 0) pose.premul(passage.transform().inverse().rotation());
      pose.normalize();
      if (previousPose != null) {
        double angle = Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(previousPose.dot(pose)))));
        excessDegrees = Math.max(excessDegrees, angle - 75 * (time - poseTime));
        double vertical = Math.abs(1 - 2 * (pose.x * pose.x + pose.z * pose.z));
        intermediate |= vertical > .2 && vertical < .8;
      }
      previousPose = pose;
      poseTime = time;
    }

    void verifyAttitude(Course c, String name) {
      c.metric(name + "AngularExcess", excessDegrees);
      c.expect(intermediate && excessDegrees < 5, name + " rotates continuously through the portal");
    }

    void verify(Course c, String name) {
      c.client(mc -> active = null);
      c.metric(name + "Samples", samples);
      c.metric(name + "LargestStep", largestStep);
      c.metric(name + "ExcessStep", excess);
      if (excess >= .1) c.metric(name + "Jump", jump);
      c.expect(samples > 1 && excess < .1, "Continuous rendered motion during " + name);
    }
  }

  private static final class Centering {
    final int id;
    final double origin, destination;
    double offset, previousTime, largestStep, excess;
    boolean outside, crossed;

    Centering(int id, PortalLink link) {
      this.id = id;
      origin = link.entrance().endpoint().center().x;
      destination = link.exit().endpoint().center().x;
    }

    void sample(Vec3 point, double time) {
      if (crossed) return;
      crossed = Math.abs(point.x - destination) < Math.abs(point.x - origin);
      // Both openings face along Z. Subtract the portal translation before measuring
      // the sideways step, including the frame that first shows the stand at the exit.
      double next = point.x - (crossed ? destination : origin);
      if (outside) {
        double step = Math.abs(offset - next);
        largestStep = Math.max(largestStep, step);
        excess = Math.max(excess, step - .1 * (time - previousTime));
      }
      if (!crossed && next > .25) outside = true;
      offset = next;
      previousTime = time;
    }
  }

  private Centering approach(int id, PortalLink link) {
    var probe = c.readClient(mc -> centering = new Centering(id, link));
    c.await("Client sees the stand offset beyond the jamb", 20, () -> c.readClient(mc -> probe.outside));
    return probe;
  }

  private void verifyCentering(Centering probe, String name) {
    c.await("Client sees the stand cross the opening", 30, () -> c.readClient(mc -> probe.crossed));
    c.client(mc -> centering = null);
    c.metric(name + "CenteringStep", probe.largestStep);
    c.metric(name + "CenteringExcess", probe.excess);
    c.expect(probe.excess < .025, "Stand moves into the opening without snapping sideways");
  }

  private void carryThrough(PortalLink pair, boolean offset) {
    c.teleport(Arena.IN, 80, offset ? 2.5 : .5, 0, 0);
    c.label(offset ? "Carry / off-center approach" : "Carry / straight approach");
    c.startTiming(offset ? "carry-offset" : "carry-straight");
    try {
      int id = target("armor_stand");
      grab(id);
      c.look(0, 14, 5);
      if (offset) {
        c.look(-10, 14, 5);
        c.await("Uncorrected stand would clip the jamb", 20, () -> c.readServer(p -> {
          var stand = p.level().getEntity(id);
          return stand.getX() - Arena.IN > .25 && stand.getZ() < Arena.FRONT.z;
        }));
        var approach = approach(id, pair);
        long ownerSequence = c.readServer(p -> EntityPortalState.of(p).crossingSequence());
        c.keys("forward", "shift");
        c.await("Stand moves through before owner", 45, () -> crossed(id, pair));
        verifyCentering(approach, "forward");
        c.check(c.readServer(p -> EntityPortalState.of(p).crossingSequence() == ownerSequence
            && p.getZ() < Arena.FRONT.z), "Owner is still in front of the entrance when the stand crosses");
        // Waiting for the stand to cross leaves the walking player at a variable lateral offset.
        var toOpening = c.readClient(mc -> Arena.FRONT.subtract(mc.player.position()));
        c.look((float) Math.toDegrees(Math.atan2(-toOpening.x, toOpening.z)), 14, 3);
      }
      c.keys("forward");
      through(id, pair);
      c.await("Player clears exit", 25, () -> c.readClient(mc -> mc.player.getZ() > -2.8));
      c.keys("back");
      if (offset) offsetReturn(id, pair);
      through(id, pair.inverse());
      c.keys();
      binding(id);
      c.command(GunCommand.FIRE_ORANGE);
      binding(-1);
      c.ticks(6);
      arena.discard(id);
    } finally {
      c.client(mc -> centering = null);
      c.keys();
      c.stopTiming();
    }
  }

  private void offsetReturn(int id, PortalLink pair) {
    c.label("Carry / pull an off-center stand back through the exit");
    c.await("Owner returned first, still holding the remote stand", 40, () -> c.readServer(p -> {
      var last = EntityPortalState.of(p).lastCrossing();
      var entity = p.level().getEntity(id);
      return last != null && last.link().equals(pair.inverse()) && p.getZ() < Arena.FRONT.z
          && CarryBindings.heldEntityId(p.level(), p.getId()) == id && !CarryBindings.route(entity).isEmpty();
    }));
    c.keys();
    c.look(-10, 14, 5);
    c.await("Stand held through the exit would clip the jamb", 20, () -> c.readServer(p -> {
      var entity = p.level().getEntity(id);
      return entity.getZ() > Arena.BACK.z && entity.getX() - Arena.OUT > .25
          && !CarryBindings.route(entity).isEmpty();
    }));
    var approach = approach(id, pair.inverse());
    c.keys("back", "shift");
    c.await("Stand follows the owner back through the exit", 50, () -> crossed(id, pair.inverse()));
    verifyCentering(approach, "return");
    c.keys();
  }

  private boolean crossed(int id, PortalLink expected) {
    return c.readServer(p -> {
      var last = EntityPortalState.of(p.level().getEntity(id)).lastCrossing();
      return last != null && last.link().equals(expected);
    });
  }

  private void through(int id, PortalLink expected) {
    c.await("Owner and stand traverse the same portal", 70, () -> crossed(id, expected)
        && c.readServer(p -> {
          var last = EntityPortalState.of(p).lastCrossing();
          return last != null && last.link().equals(expected)
              && CarryBindings.heldEntityId(p.level(), p.getId()) == id
              && CarryBindings.route(p.level().getEntity(id)).isEmpty();
        }));
    var crossing = c.readServer(p -> EntityPortalState.of(p.level().getEntity(id)).lastCrossing());
    var center = expected.entrance().endpoint().center();
    c.check(Math.abs(crossing.beforeFeet().x - center.x) <= .251,
        "Armor stand fits horizontally at the portal plane");
    c.await("Client sees the carried stand emerge", 25, () -> c.readClient(mc ->
        Math.abs(mc.player.getX() - expected.exit().endpoint().center().x) < .5
            && Math.abs(mc.level.getEntity(id).getX() - mc.player.getX()) < .6));
  }
}
