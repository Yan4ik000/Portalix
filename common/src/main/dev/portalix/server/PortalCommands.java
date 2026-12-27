package dev.portalix.server;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import dev.portalix.api.PortalColor;
import dev.portalix.api.PortalEndpoint;
import dev.portalix.compat.minecraft.ServerLevels;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.placement.BlockPortalPlacement;
import dev.portalix.server.portal.GunPortalRegistry.Placement;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

final class PortalCommands {
  private static final SimpleCommandExceptionType UNAVAILABLE =
      new SimpleCommandExceptionType(Component.literal("Portal data is unavailable."));
  private static final SimpleCommandExceptionType SAVE_FAILED =
      new SimpleCommandExceptionType(Component.literal("Could not save closeOnLogout. See the server log."));
  private static final SimpleCommandExceptionType NO_PORTAL =
      new SimpleCommandExceptionType(Component.literal("Look at a portal to inspect it."));
  private static final SimpleCommandExceptionType NO_MATCH =
      new SimpleCommandExceptionType(Component.literal("No active portals found for that player."));
  private static final SimpleCommandExceptionType AMBIGUOUS =
      new SimpleCommandExceptionType(Component.literal("Multiple players have that name. Use the player's UUID."));

  private PortalCommands() {}

  static LiteralArgumentBuilder<CommandSourceStack> portals(boolean dedicated) {
    var portals = literal("portals");
    // Permission probes during command tree serialization have no server.
    if (dedicated) portals.then(PortalLimitCommands.limits());
    return portals
        .then(literal("closeOnLogout")
            .then(CommandAccess.enabled().executes(context ->
                setCloseOnLogout(context.getSource(), context.getArgument("enabled", Boolean.class)))))
        .then(literal("inspect").executes(context -> inspect(context.getSource())))
        .then(literal("list")
            .executes(context -> list(context.getSource(), null))
            .then(player().executes(context -> list(context.getSource(), context.getArgument("player", String.class)))))
        .then(literal("clear")
            .then(literal("*").executes(context -> clear(context.getSource(), "*")))
            .then(player().executes(context -> clear(context.getSource(), context.getArgument("player", String.class)))));
  }

  private static RequiredArgumentBuilder<CommandSourceStack, String> player() {
    return CommandAccess.player(session -> session.portals().placements().stream()
        .map(Placement::ownerName).distinct().toList());
  }

  private static PortalServerSession session(CommandSourceStack source) throws CommandSyntaxException {
    var session = PortalServerEvents.commandSession(source);
    if (session == null) throw UNAVAILABLE.create();
    return session;
  }

  private static int setCloseOnLogout(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
    try {
      session(source).setCloseOnLogout(enabled);
    } catch (IOException failure) {
      LogUtils.getLogger().error("Failed to save Portalix closeOnLogout setting", failure);
      throw SAVE_FAILED.create();
    }
    source.sendSuccess(() -> Component.literal("Close portals on logout: " + enabled), true);
    return 1;
  }

  private static int inspect(CommandSourceStack source) throws CommandSyntaxException {
    var player = source.getPlayer();
    if (player == null) throw NO_PORTAL.create();
    var pose = PortalEyePose.sample(player);
    var start = pose.position();
    var end = start.add(pose.forward().scale(source.getServer().getPlayerList().getViewDistance() * 16.0));
    var hit = BlockPortalPlacement.aimedBlock(player, start, end);
    var portal = session(source).portals().portalAt(ServerLevels.of(player), hit);
    if (portal == null) throw NO_PORTAL.create();
    boolean online = source.getServer().getPlayerList().getPlayer(portal.owner()) != null;
    source.sendSuccess(() -> Component.literal("Color: " + color(portal)
        + "\nPlaced by: " + portal.ownerName() + (online ? " (online)" : " (offline)")
        + "\nUUID: " + portal.owner()
        + "\nCoordinates: " + location(portal.endpoint())
        + "\nPaired portal: " + (portal.paired() == null ? "None" : location(portal.paired()))), false);
    return 1;
  }

  private static UUID owner(List<Placement> portals, String player) throws CommandSyntaxException {
    var matches = portals.stream()
        .filter(p -> p.owner().toString().equalsIgnoreCase(player) || p.ownerName().equalsIgnoreCase(player))
        .map(Placement::owner).distinct().toList();
    if (matches.isEmpty()) throw NO_MATCH.create();
    if (matches.size() != 1) throw AMBIGUOUS.create();
    return matches.getFirst();
  }

  private static int list(CommandSourceStack source, String player) throws CommandSyntaxException {
    var portals = session(source).portals().placements();
    if (player != null) {
      UUID id = owner(portals, player);
      portals.removeIf(portal -> !portal.owner().equals(id));
    }
    portals.sort(Comparator.comparing(Placement::ownerName, String.CASE_INSENSITIVE_ORDER)
        .thenComparing(Placement::owner).thenComparing(Placement::color)
        .thenComparing(p -> ServerLevels.id(p.endpoint().dimension()))
        .thenComparingDouble(p -> p.endpoint().center().x)
        .thenComparingDouble(p -> p.endpoint().center().y)
        .thenComparingDouble(p -> p.endpoint().center().z));
    source.sendSuccess(() -> Component.literal("Active portals: " + portals.size()), false);
    UUID previous = null;
    for (var portal : portals) {
      if (!portal.owner().equals(previous)) {
        source.sendSuccess(() -> Component.literal(portal.ownerName() + " (" + portal.owner() + ")"), false);
        previous = portal.owner();
      }
      source.sendSuccess(() -> Component.literal("  " + color(portal) + " " + location(portal.endpoint())), false);
    }
    return portals.size();
  }

  private static int clear(CommandSourceStack source, String player) throws CommandSyntaxException {
    var registry = session(source).portals();
    int closed = player.equals("*")
        ? registry.clearOwnedBy(id -> true)
        : registry.clearOwnedBy(owner(registry.placements(), player)::equals);
    source.sendSuccess(() -> Component.literal("Portals closed: " + closed), true);
    return closed;
  }

  private static String color(Placement portal) {
    var variant = portal.variant();
    boolean secondary = portal.color() == PortalColor.ORANGE;
    if (!variant.usesTintedRim()) return secondary ? "Orange" : "Blue";
    return String.format(Locale.ROOT, "%s %s (#%06X)", variant.palette(),
        secondary ? "secondary" : "primary", variant.rimColor(secondary));
  }

  private static String location(PortalEndpoint endpoint) {
    var center = endpoint.center();
    return String.format(Locale.ROOT, "%.2f %.2f %.2f (%s)", center.x, center.y, center.z,
        ServerLevels.id(endpoint.dimension()));
  }
}
