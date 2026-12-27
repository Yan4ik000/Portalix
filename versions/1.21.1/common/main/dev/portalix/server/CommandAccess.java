package dev.portalix.server;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.portalix.compat.minecraft.ServerPermissions;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;

final class CommandAccess {
  private CommandAccess() {}

  static LiteralArgumentBuilder<CommandSourceStack> root() {
    return literal("portalix").requires(PortalServerEvents::canManage);
  }

  static boolean admin(CommandSourceStack source) {
    return ServerPermissions.hasPermission(source, Commands.LEVEL_ADMINS);
  }

  static RequiredArgumentBuilder<CommandSourceStack, Boolean> enabled() {
    return argument("enabled", BoolArgumentType.bool());
  }

  static RequiredArgumentBuilder<CommandSourceStack, Integer> value(int min, int max) {
    return argument("value", IntegerArgumentType.integer(min, max));
  }

  static RequiredArgumentBuilder<CommandSourceStack, String> player(
      Function<PortalServerSession, Collection<String>> names) {
    return argument("player", StringArgumentType.word()).suggests((context, builder) -> {
      var session = PortalServerEvents.session(context.getSource().getServer());
      return SharedSuggestionProvider.suggest(session == null ? List.of() : names.apply(session), builder);
    });
  }
}
