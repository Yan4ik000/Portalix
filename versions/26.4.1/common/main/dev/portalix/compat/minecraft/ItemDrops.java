package dev.portalix.compat.minecraft;

import dev.portalix.network.portal.PortalPickupPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ItemDrops {
  private ItemDrops() {}

  public static void afterBreak(
      ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player, boolean dropExperience) {
    state.spawnAfterBreak(level, pos, ItemStack.EMPTY, dropExperience, player);
  }

  public static @Nullable PortalPickupPayload pickup(
      ClientboundTakeItemEntityPacket packet, Player player, Vec3 entry, Vec3 exit) {
    return packet.playerId() == player.getId()
        ? new PortalPickupPayload(packet.itemId(), packet.playerId(), packet.amount(), entry, exit) : null;
  }
}
