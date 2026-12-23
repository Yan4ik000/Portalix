package dev.portalix.network.portal;

import dev.portalix.PortalixMod;
import dev.portalix.compat.minecraft.ServerPlayerMotion;
import dev.portalix.portal.traversal.PortalPassagePose;
import dev.portalix.server.PortalServerEvents;
import dev.portalix.server.portal.PlayerPortalMoveState;
import net.minecraft.Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

// 1.21.1 has no vanilla client tick boundary packet. Preserve packet order during catch-up ticks.
public record PortalClientTickEndPayload() implements CustomPacketPayload {
  public static final PortalClientTickEndPayload INSTANCE = new PortalClientTickEndPayload();
  public static final Type<PortalClientTickEndPayload> TYPE = new Type<>(PortalixMod.id("client_tick_end"));
  public static final StreamCodec<RegistryFriendlyByteBuf, PortalClientTickEndPayload> CODEC =
      StreamCodec.unit(INSTANCE);

  public static void receive(ServerPlayer player, PortalClientTickEndPayload packet) {
    var replay = PlayerPortalMoveState.of(player);
    if (replay.hasReplayedMovement(player) || PortalPassagePose.compact(player)) {
      ServerPlayerMotion.afterNativeMovement(player);
      ServerPlayerMotion.advanceFluidState(player);
    }
    replay.endClientTick(Util.getMillis());
    PortalServerEvents.clientTickEnded(player);
  }

  @Override
  public Type<PortalClientTickEndPayload> type() {
    return TYPE;
  }
}
