package dev.portalix.network;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.TestLevel;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.carry.CarryBlockPayload;
import dev.portalix.network.carry.CarryGrabPayload;
import dev.portalix.network.carry.CarrySongPayload;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.gun.GunStatePayload;
import dev.portalix.network.gun.PortalImpactPayload;
import dev.portalix.network.portal.EntityPortalDataPayload;
import dev.portalix.network.portal.EntityPortalInitPayload;
import dev.portalix.network.portal.PlayerPortalMoveAckPayload;
import dev.portalix.network.portal.PlayerPortalMovePayload;
import dev.portalix.network.portal.PortalCameraViewDemandPayload;
import dev.portalix.network.portal.PortalRecursiveViewDemandPayload;
import dev.portalix.network.portal.PortalViewBatchPayload;
import dev.portalix.network.portal.PortalViewDemandPayload;
import dev.portalix.network.portal.PortalViewLimitsPayload;
import dev.portalix.network.portal.ProjectileStatePayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import dev.portalix.portal.PortalViewLimits;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

final class PortalWireTest {
  private static final UUID GUN = UUID.fromString("78ac9043-2448-4fce-92e6-e79a67a2f024");
  private static final UUID PLAYER = UUID.fromString("4600f1d2-e484-4d30-9ddb-17311b217252");
  private static final Vec3 ORIGIN = new Vec3(-29_998_000.125, -32.25, 59.75);
  private static final Vec3 SPEED = new Vec3(.0000003, -.9375, 7);
  private static final long EVENT = 1L << 39;

  @Test void commandNumbersStayStableAcrossVersions() {
    var buffer = Unpooled.buffer();
    try {
      var wire = List.of(GunCommand.FIRE_BLUE, GunCommand.FIRE_ORANGE, GunCommand.TOGGLE_GRAB,
          GunCommand.RELEASE, GunCommand.RESET, GunCommand.SYNC_STATE,
          GunCommand.RESET_BLUE, GunCommand.RESET_ORANGE);
      assertEquals(GunCommand.values().length, wire.size());
      for (int i = 0; i < wire.size(); i++) {
        PayloadCodecs.COMMAND.encode(buffer, wire.get(i));
        assertEquals(i, buffer.readUnsignedByte());
        assertFalse(buffer.isReadable());
        buffer.writeByte(i);
        assertEquals(wire.get(i), PayloadCodecs.COMMAND.decode(buffer));
      }
    } finally {
      buffer.release();
    }
  }

  @Test void potatosUsesTheBaseColorWithoutRenumberingTheOtherGuns() {
    var buffer = Unpooled.buffer();
    try {
      buffer.writeByte(1);
      assertEquals(PortalGunVariant.STANDARD, PayloadCodecs.VARIANT.decode(buffer));
      PayloadCodecs.VARIANT.encode(buffer, PortalGunVariant.STANDARD);
      assertEquals(0, buffer.readUnsignedByte());
      PayloadCodecs.VARIANT.encode(buffer, PortalGunVariant.ORANGE);
      assertEquals(2, buffer.readUnsignedByte());
    } finally {
      buffer.release();
    }
  }

  @Test void bothShotColorsKeepTheirVariantSequenceAndImpactTiming() {
    for (var variant : PortalGunVariant.values()) {
      for (boolean orange : new boolean[] {false, true}) {
        for (var end : GunShotPayload.End.values()) {
          var shot = new GunShotPayload(42, ORIGIN, ORIGIN.add(SPEED), end, orange, SPEED.normalize(),
              EVENT, 7, EVENT + 14, variant);
          roundTrip(GunShotPayload.CODEC, shot);
          roundTrip(PortalImpactPayload.CODEC, new PortalImpactPayload(shot.sequence(), ORIGIN,
              shot.end(), new Vec3(0, 0, -1), orange, end == GunShotPayload.End.BLOCK,
              EVENT + shot.impactAfterTicks(), variant));
        }
      }
    }
  }

  @Test void releaseClearsTargetIdentityAndHoldTimeWithoutLosingThePortalMask() {
    for (int mask = 0; mask < 4; mask++) {
      var held = new GunStatePayload(42, PLAYER, 153, GUN, 300, mask, true);
      var released = new GunStatePayload(42, PLAYER, -1, GUN, 300, mask, false);
      assertEquals(GunStatePayload.EMPTY_TARGET, released.target());
      assertEquals(0, released.holdTicks());
      assertTrue(roundTrip(GunStatePayload.CODEC, held) > roundTrip(GunStatePayload.CODEC, released));
    }
    assertThrows(IllegalArgumentException.class, () -> new GunStatePayload(1, PLAYER, -1, null, 0, 4, false));
  }

  @Test void repeatedPacketsPreserveLargeCoordinatesAndTickNumbers() {
    roundTrip(ProjectileStatePayload.CODEC,
        new ProjectileStatePayload(295, GUN, EVENT, EVENT + 1, ORIGIN, SPEED, -179.95f, 34.25f));
    for (var pose : List.of(Pose.STANDING, Pose.CROUCHING, Pose.FALL_FLYING)) {
      roundTrip(PlayerPortalMovePayload.CODEC, new PlayerPortalMovePayload(
          EVENT, 510, PLAYER, MoverType.PLAYER, ORIGIN, new Vec3(1, 2, 3), SPEED, pose == Pose.CROUCHING,
          new Vec3(.25, 81, 5), .75f, -179, -20, 88, 30, true, pose, .95f));
    }
  }

  @Test void entitySpawnPosePreservesTheWireLayoutBeforeTheTether() {
    var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    try {
      buffer.writeVarInt(295);
      buffer.writeUUID(PLAYER);
      buffer.writeVarLong(EVENT);
      PayloadCodecs.VEC3.encode(buffer, ORIGIN);
      PayloadCodecs.VEC3.encode(buffer, SPEED);
      buffer.writeFloat(-179.95f);
      buffer.writeFloat(34.25f);
      buffer.writeBoolean(true);
      buffer.writeByte(1);
      buffer.writeVarInt(0);
      buffer.writeVarLong(EVENT + 1);
      buffer.writeVarInt(0);

      var pose = new EntityPortalInitPayload.Pose(ORIGIN, SPEED, -179.95f, 34.25f);
      var tether = new EntityPortalInitPayload.FishingTether(List.of(), EVENT + 1, List.of());
      var packet = new EntityPortalInitPayload(295, PLAYER, EVENT, pose, true, tether);
      assertEquals(packet, EntityPortalInitPayload.CODEC.decode(buffer));
      assertFalse(buffer.isReadable());
      roundTrip(EntityPortalInitPayload.CODEC, packet);
    } finally {
      buffer.release();
    }
  }

  @Test void entityDataCarriesPoseAndItemHeadingIndependentlyOfLoaderMetadata() {
    roundTrip(EntityPortalDataPayload.CODEC,
        new EntityPortalDataPayload(295, PLAYER, new EntityPortalDataPayload.PlayerPose(.5f)));
    roundTrip(EntityPortalDataPayload.CODEC, new EntityPortalDataPayload(296, GUN,
        new EntityPortalDataPayload.ItemRotation(new Quaternionf().rotateY(1.2f))));
    assertThrows(IllegalArgumentException.class, () -> new EntityPortalDataPayload.PlayerPose(Float.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> new EntityPortalDataPayload.ItemRotation(new Quaternionf(0, 0, 0, 0)));
  }

  @Test void portalCoordinatesFollowTheDimensionNameAsFullPrecisionDoubles() {
    var endpoint = new PortalEndpoint(TestLevel.DIMENSION, ORIGIN, new Vec3(1, 0, 0), new Vec3(0, 1, 0), 1, 2);
    var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    try {
      PayloadCodecs.writePortal(buffer, new PortalInstance(endpoint, 0, EVENT, PortalGunVariant.STANDARD));
      assertEquals("portalix:scenario", buffer.readUtf());
      assertEquals(ORIGIN.x, buffer.readDouble());
      assertEquals(ORIGIN.y, buffer.readDouble());
      assertEquals(ORIGIN.z, buffer.readDouble());
    } finally {
      buffer.release();
    }
  }

  @Test void acknowledgmentRetainsTheOrderedRouteAcrossTwoPortalSpaces() {
    var a = new PortalEndpoint(TestLevel.DIMENSION, ORIGIN, new Vec3(1, 0, 0), new Vec3(0, 1, 0), 1, 2);
    var b = new PortalEndpoint(TestLevel.DIMENSION, Vec3.ZERO, new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1, 2);
    for (var skin : PortalGunVariant.values()) {
      var link = new PortalLink(GUN, EVENT + 2,
          new PortalInstance(a, 0, EVENT + 1, skin), new PortalInstance(b, 1, EVENT + 2, skin));
      roundTrip(PlayerPortalMoveAckPayload.CODEC,
          new PlayerPortalMoveAckPayload(EVENT, true, .5f, EVENT + 30, List.of(link, link.inverse())));
    }
    roundTrip(PlayerPortalMoveAckPayload.CODEC,
        new PlayerPortalMoveAckPayload(EVENT, false, 1, 0, List.of()));
  }

  @Test void grabSnapshotsDefensivelyCopyRoutesAndEnforceTheWireLimit() {
    var link = new PortalLinkId(GUN, EVENT, EVENT - 2, EVENT - 1);
    var links = new ArrayList<>(Collections.nCopies(64, link));
    var grab = grab(links);
    links.add(link);
    assertEquals(64, grab.route().size());
    assertThrows(IllegalArgumentException.class, () -> grab(links));
    roundTrip(CarryGrabPayload.CODEC, grab);
    var base = BlockPos.containing(ORIGIN);
    roundTrip(CarryBlockPayload.CODEC, new CarryBlockPayload(1, GUN, base, -1, -1));
    roundTrip(CarryBlockPayload.CODEC, new CarryBlockPayload(1, GUN, base, 280, -1));
    roundTrip(CarryBlockPayload.CODEC, new CarryBlockPayload(1, GUN, base, 280, 281));
    roundTrip(CarrySongPayload.CODEC, new CarrySongPayload(base, 12, 2400));
    var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    try {
      CarryGrabPayload.CODEC.encode(buffer, grab(List.of()));
      // Replace the terminal empty list with a count that exceeds the protocol limit.
      // Failure must happen before the decoder attempts to consume even one route entry.
      buffer.setByte(buffer.writerIndex() - 1, 65);
      assertThrows(DecoderException.class, () -> CarryGrabPayload.CODEC.decode(buffer));
    } finally {
      buffer.release();
    }
  }

  @Test void serverViewLimitsPreserveFixedSlidersAndDisabledRecursion() {
    for (var limits : List.of(PortalViewLimits.UNRESTRICTED, new PortalViewLimits(12, 6, 1),
        new PortalViewLimits(PortalViewLimits.MIN_OWN_RADIUS, PortalViewLimits.MIN_OTHER_RADIUS, 0))) {
      roundTrip(PortalViewLimitsPayload.CODEC, new PortalViewLimitsPayload(limits));
    }
  }

  @Test void cameraAndRecursiveRoutesUseTheirRespectiveDepthLimits() {
    var camera = path(0, PortalViewLimits.CAMERA_DEPTH);
    var waiting = path(1, PortalViewLimits.CAMERA_DEPTH + 1);
    var simple = new PortalViewDemandPayload(camera, List.of(path(2, 1), path(3, 2)));
    roundTrip(PortalViewDemandPayload.CODEC, simple);
    roundTrip(PortalCameraViewDemandPayload.CODEC, new PortalCameraViewDemandPayload(simple, 8, waiting));

    var deep = new PortalViewDemandPayload(camera, List.of(path(4, PortalViewLimits.MAX_VIEW_PATH)));
    roundTrip(PortalRecursiveViewDemandPayload.CODEC, new PortalRecursiveViewDemandPayload(
        new PortalCameraViewDemandPayload(deep, 32, waiting)));
    assertThrows(IllegalArgumentException.class, () -> new PortalViewDemandPayload(waiting, List.of()));
    assertThrows(IllegalArgumentException.class, () -> new PortalViewDemandPayload(camera,
        List.of(path(5, PortalViewLimits.MAX_VIEW_PATH + 1))));
    assertThrows(IllegalArgumentException.class, () -> new PortalViewDemandPayload(camera, List.of(List.of())));
  }

  @Test void viewBatchesPreserveOrderAndFitTheServerboundPacketLimit() {
    int capacity = PortalViewBatchPayload.ROUTES_PER_PACKET;
    for (int count : new int[] {0, 1, capacity, capacity + 1, 2 * capacity, 2 * capacity + 1}) {
      var routes = IntStream.range(0, count).mapToObj(i -> path(i, PortalViewLimits.MAX_VIEW_PATH)).toList();
      var views = new PortalViewDemandPayload(path(0, PortalViewLimits.CAMERA_DEPTH), routes);
      var demand = new PortalCameraViewDemandPayload(views, 24, path(1, PortalViewLimits.CAMERA_DEPTH + 1));
      var pages = new ArrayList<PortalViewBatchPayload>();
      PortalViewBatchPayload.send(demand, pages::add);

      assertEquals(Math.max(1, Math.ceilDiv(count, capacity)), pages.size());
      for (int i = 0; i < pages.size(); i++) {
        var page = pages.get(i);
        assertEquals(i == 0, page.first());
        assertEquals(i == pages.size() - 1, page.last());
        assertEquals(views.cameraFrame(), page.demand().views().cameraFrame());
        assertEquals(demand.waitingPath(), page.demand().waitingPath());
        assertEquals(demand.detachedDistance(), page.demand().detachedDistance());
        assertTrue(roundTrip(PortalViewBatchPayload.CODEC, page) <= 32 * 1024);
      }
      assertEquals(routes, pages.stream().flatMap(page -> page.demand().views().routes().stream()).toList());
    }
  }

  // Use full-width VarLong fields and distinct paths so missing, repeated or transposed pages are visible.
  private static List<PortalLinkId> path(int route, int length) {
    return IntStream.range(0, length).mapToObj(i ->
        new PortalLinkId(new UUID(12, route), Long.MIN_VALUE + route, -2L * i - 1, -2L * i - 2)).toList();
  }

  private static CarryGrabPayload grab(List<PortalLinkId> route) {
    return new CarryGrabPayload(1, GUN, EVENT + 1, 2, PLAYER, EVENT + 3, ORIGIN, SPEED, route);
  }

  private static <T> int roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
    var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    try {
      codec.encode(buffer, value);
      int boundary = buffer.writerIndex();
      codec.encode(buffer, value);
      assertEquals(value, codec.decode(buffer));
      assertEquals(boundary, buffer.readerIndex());
      assertEquals(value, codec.decode(buffer));
      assertEquals(0, buffer.readableBytes());
      return boundary;
    } finally {
      buffer.release();
    }
  }
}
