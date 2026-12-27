package dev.portalix.compat.minecraft;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;

public final class ServerPermissions {
  private ServerPermissions() {}

  public static boolean isOperator(MinecraftServer server, ServerPlayer player) {
    return server.getPlayerList().isOp(player.nameAndId());
  }

  public static boolean hasPermission(CommandSourceStack source, PermissionCheck level) {
    return Commands.<CommandSourceStack>hasPermission(level).test(source);
  }

  public static Map<UUID, String> profiles(CommandContext<CommandSourceStack> context, String argument)
      throws CommandSyntaxException {
    var players = new HashMap<UUID, String>();
    for (var profile : GameProfileArgument.getGameProfiles(context, argument))
      players.put(profile.id(), profile.name());
    return players;
  }
}
