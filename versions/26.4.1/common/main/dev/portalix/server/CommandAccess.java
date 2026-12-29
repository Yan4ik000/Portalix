package dev.portalix.server;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.portalix.compat.minecraft.ServerPermissions;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;

final class CommandAccess {
  private CommandAccess() {}

  static LiteralArgumentBuilder<CommandSourceStack> root() {
    // The serialized tree only represents levels. Recheck the operator list on execution.
    return literal("portalix").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS));
  }

  static boolean admin(CommandSourceStack source) {
    return ServerPermissions.hasPermission(source, CommandPermissionLevels.LEVEL_ADMINS);
  }

  static RequiredArgumentBuilder<CommandSourceStack, Boolean> enabled() {
    return argument("enabled", BooleanArgument.bool());
  }

  static RequiredArgumentBuilder<CommandSourceStack, Integer> value(int min, int max) {
    return argument("value", IntegerArgument.integer(min, max));
  }

  static RequiredArgumentBuilder<CommandSourceStack, String> player(
      Function<PortalServerSession, Collection<String>> names) {
    return argument("player", StringArgument.word()).suggests(
        SuggestionProviders.serverOnly((server, context, builder) -> {
          var session = PortalServerEvents.session(server);
          return SuggestionContext.suggest(session == null ? List.of() : names.apply(session), builder);
        }));
  }
}
