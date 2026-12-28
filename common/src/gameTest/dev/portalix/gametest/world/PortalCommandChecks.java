package dev.portalix.gametest.world;

import com.mojang.authlib.GameProfile;
import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.gametest.movement.Portals;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.server.PortalServerEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

final class PortalCommandChecks implements CommandSource {
  private final List<String> messages = new ArrayList<>();

  static void inspectPair(ServerPlayer player) {
    var output = new PortalCommandChecks();
    output.run(player, "inspect", 1);
    String expected = "Color: Blue\nPlaced by: " + player.getScoreboardName() + " (online)\nUUID: " + player.getUUID()
        + "\nCoordinates: 24.50 81.00 5.00 (minecraft:overworld)"
        + "\nPaired portal: 30.50 81.00 -4.00 (minecraft:overworld)";
    if (!expected.equals(String.join("\n", output.messages)))
      throw new AssertionError("Unexpected portal inspection: " + output.messages);
    output.run(player, "list " + player.getScoreboardName(), 2);
  }

  static void checkOwners(Arena arena, PortalLink linked, BlockPos support) {
    var c = arena.c;
    c.teleport(Arena.IN, 80, 2, 0, 10);
    var profile = new GameProfile(UUID.randomUUID(), "OtherBuilder");
    var output = new PortalCommandChecks();
    UUID owner = c.readServer(player -> {
      player.level().setBlockAndUpdate(support, Blocks.IRON_BLOCK.defaultBlockState());
      var other = builder(player, profile);
      if (!Portals.registry().apply(other, arena.gun, PortalColor.BLUE, linked.entrance().endpoint(),
          PortalGunVariant.MONOCHROME, other::isAlive)) throw new AssertionError("Could not replace the entrance");
      PortalServerEvents.disconnected(other);
      output.run(player, "list " + player.getUUID(), 1);
      output.run(player, "list OtherBuilder", 1);
      output.run(player, "clear " + player.getUUID(), 1);
      return other.getUUID();
    });
    arena.mask(1);
    c.server(player -> {
      output.run(player, "inspect", 1);
      String inspection = String.join("\n", output.messages);
      if (!inspection.startsWith("Color: monochrome primary (#E8E8E8)\n")
          || !inspection.contains("OtherBuilder (offline)") || !inspection.contains(owner.toString())
          || !inspection.contains("Paired portal: None")) throw new AssertionError(inspection);
      if (!Portals.registry().apply(player, arena.gun, PortalColor.ORANGE, linked.exit().endpoint(),
          PortalGunVariant.GREEN, player::isAlive)) throw new AssertionError("Could not restore the exit");
    });
    arena.mask(3);
    c.server(player -> output.checkLogout(player, profile, linked));
    arena.mask(2);
    c.server(player -> {
      var other = builder(player, profile);
      if (!Portals.registry().apply(other, arena.gun, PortalColor.BLUE, linked.entrance().endpoint(),
          PortalGunVariant.STANDARD, other::isAlive)) throw new AssertionError("Could not restore the entrance");
      PortalServerEvents.disconnected(other);
      output.run(player, "clear *", 2);
      output.run(player, "list", 0);
    });
    arena.mask(0);
  }

  private void checkLogout(ServerPlayer player, GameProfile profile, PortalLink linked) {
    run(player, "list", 2);
    String list = String.join("\n", messages);
    if (!list.contains("monochrome primary (#E8E8E8)") || !list.contains("green secondary (#00B92A)"))
      throw new AssertionError(list);
    var other = builder(player, profile);
    var gun = UUID.randomUUID();
    try {
      // One shared pair and one private pair lose their links in the same dimension.
      Portals.pair(other, gun, PortalGunVariant.STANDARD,
          adjacent(linked.entrance().endpoint()), adjacent(linked.exit().endpoint()));
      run(player, "closeOnLogout true", 1);
      PortalServerEvents.disconnected(other);
      run(player, "list " + player.getUUID(), 1);
      run(player, "list", 1);
      if (!PortalTopology.links(player.level()).isEmpty()) throw new AssertionError("A retired route survived logout");
    } finally {
      run(player, "closeOnLogout false", 1);
      Portals.registry().clear(gun);
    }
  }

  private static ServerPlayer builder(ServerPlayer player, GameProfile profile) {
    // Keep the second builder out of the player list so the commands see an offline owner.
    var level = ServerLevels.of(player);
    return new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
  }

  private static PortalEndpoint adjacent(PortalEndpoint portal) {
    return new PortalEndpoint(portal.dimension(), portal.center().add(1, 0, 0), portal.normal(), portal.up(), 1, 2);
  }

  private void run(ServerPlayer player, String action, int expected) {
    messages.clear();
    int[] count = {-1};
    var source = player.createCommandSourceStack().withSource(this)
        .withCallback((success, value) -> count[0] = success ? value : -1);
    player.level().getServer().getCommands().performPrefixedCommand(source, "portalix portals " + action);
    if (count[0] != expected) throw new AssertionError(action + " returned " + count[0] + " instead of " + expected);
  }

  @Override public void sendSystemMessage(Component message) { messages.add(message.getString()); }
  @Override public boolean acceptsSuccess() { return true; }
  @Override public boolean acceptsFailure() { return true; }
  @Override public boolean shouldInformAdmins() { return false; }
}
