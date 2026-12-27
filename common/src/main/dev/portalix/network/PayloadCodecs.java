package dev.portalix.network;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.api.PortalInstance;
import dev.portalix.compat.minecraft.Vectors;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunEventKind;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.portal.PortalStatePayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.IdMapper;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

public final class PayloadCodecs {
  public static final StreamCodec<FriendlyByteBuf, Vec3> VEC3 = Vectors.STREAM_CODEC;
  public static final StreamCodec<ByteBuf, PortalGunVariant> VARIANT = variantCodec();
  public static final StreamCodec<ByteBuf, GunShotPayload.End> SHOT_END = wireIds(List.of(
      GunShotPayload.End.BLOCK, GunShotPayload.End.MISS, GunShotPayload.End.WATER));
  public static final StreamCodec<ByteBuf, GunCommand> COMMAND = wireIds(List.of(
      GunCommand.FIRE_BLUE, GunCommand.FIRE_ORANGE, GunCommand.TOGGLE_GRAB, GunCommand.RELEASE,
      GunCommand.RESET, GunCommand.SYNC_STATE, GunCommand.RESET_BLUE, GunCommand.RESET_ORANGE));
  public static final StreamCodec<ByteBuf, GunEventKind> EVENT = wireIds(List.of(
      GunEventKind.FIRE_BLUE, GunEventKind.FIRE_ORANGE, GunEventKind.GRABBED, GunEventKind.RELEASED,
      GunEventKind.RESET, GunEventKind.GRAB_FAILED, GunEventKind.THROWN,
      GunEventKind.WATER_RESET, GunEventKind.WATER_RESET_WITH_RELEASE, GunEventKind.PORTAL_CLOSED));
  public static final StreamCodec<ByteBuf, PortalStatePayload.Effects> PORTAL_EFFECTS = wireIds(List.of(
      PortalStatePayload.Effects.NONE, PortalStatePayload.Effects.NORMAL));
  public static final StreamCodec<ByteBuf, MoverType> MOVER = wireIds(List.of(
      MoverType.SELF, MoverType.PLAYER, MoverType.PISTON, MoverType.SHULKER_BOX, MoverType.SHULKER));
  public static final StreamCodec<ByteBuf, Pose> POSE = poseCodec();
  public static final StreamCodec<ByteBuf, PortalLinkId> LINK_ID = StreamCodec.composite(
      UUIDUtil.STREAM_CODEC, PortalLinkId::gun,
      ByteBufCodecs.VAR_LONG, PortalLinkId::generation,
      ByteBufCodecs.VAR_LONG, PortalLinkId::entrance,
      ByteBufCodecs.VAR_LONG, PortalLinkId::exit,
      PortalLinkId::new);
  public static final StreamCodec<FriendlyByteBuf, List<PortalLink>> PORTAL_LINKS =
      StreamCodec.of(PayloadCodecs::writePortalLink, PayloadCodecs::readPortalLink)
          .apply(ByteBufCodecs.list());

  private PayloadCodecs() {}

  private static StreamCodec<ByteBuf, PortalGunVariant> variantCodec() {
    var ids = new IdMapper<PortalGunVariant>();
    // Old packets used 1 for the white gun with PotatOS. Encode white as 0 and keep the color IDs.
    ids.addMapping(PortalGunVariant.STANDARD, 1);
    ids.addMapping(PortalGunVariant.STANDARD, 0);
    ids.addMapping(PortalGunVariant.ORANGE, 2);
    ids.addMapping(PortalGunVariant.BLUE, 3);
    ids.addMapping(PortalGunVariant.GREEN, 4);
    ids.addMapping(PortalGunVariant.AMETHYST, 5);
    ids.addMapping(PortalGunVariant.NEON, 6);
    ids.addMapping(PortalGunVariant.MONOCHROME, 7);
    ids.addMapping(PortalGunVariant.COPPER, 8);
    ids.addMapping(PortalGunVariant.ICE, 9);
    ids.addMapping(PortalGunVariant.MAGMA, 10);
    return ByteBufCodecs.idMapper(ids::byIdOrThrow, ids::getIdOrThrow);
  }

  private static <E extends Enum<E>> StreamCodec<ByteBuf, E> wireIds(List<E> protocolOrder) {
    var ids = new IdMapper<E>(protocolOrder.size());
    protocolOrder.forEach(ids::add);
    return ByteBufCodecs.idMapper(ids::byIdOrThrow, ids::getIdOrThrow);
  }

  private static StreamCodec<ByteBuf, Pose> poseCodec() {
    var ids = new IdMapper<Pose>();
    for (var pose : Pose.values()) ids.addMapping(pose, pose.id());
    return ByteBufCodecs.idMapper(ids::byIdOrThrow, ids::getIdOrThrow);
  }

  public static void writePortal(FriendlyByteBuf buffer, PortalInstance member) {
    var endpoint = member.endpoint();
    buffer.writeResourceKey(endpoint.dimension());
    VEC3.encode(buffer, endpoint.center());
    VEC3.encode(buffer, endpoint.normal());
    VEC3.encode(buffer, endpoint.up());
    buffer.writeDouble(endpoint.width());
    buffer.writeDouble(endpoint.height());
    buffer.writeLong(member.bornTick());
    buffer.writeLong(member.identity());
    VARIANT.encode(buffer, member.variant());
  }

  public static PortalInstance readPortal(FriendlyByteBuf buffer) {
    return new PortalInstance(
        new PortalEndpoint(
            buffer.readResourceKey(Registries.DIMENSION),
            VEC3.decode(buffer),
            VEC3.decode(buffer),
            VEC3.decode(buffer),
            buffer.readDouble(),
            buffer.readDouble()),
        buffer.readLong(),
        buffer.readLong(),
        VARIANT.decode(buffer));
  }

  public static void writePortalLink(FriendlyByteBuf buffer, PortalLink link) {
    buffer.writeUUID(link.gun());
    buffer.writeVarLong(link.generation());
    writePortal(buffer, link.entrance());
    writePortal(buffer, link.exit());
  }

  public static PortalLink readPortalLink(FriendlyByteBuf buffer) {
    return new PortalLink(buffer.readUUID(), buffer.readVarLong(), readPortal(buffer), readPortal(buffer));
  }
}
