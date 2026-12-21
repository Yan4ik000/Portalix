package dev.portalix.server;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import dev.portalix.portal.PortalViewLimits;
import java.io.IOException;
import java.util.function.BiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

final class PortalLimitCommands {
  private static final SimpleCommandExceptionType UNAVAILABLE = new SimpleCommandExceptionType(
      Component.translatableWithFallback("commands.portalix.limits.unavailable", "Portal limits require a dedicated server."));
  private static final SimpleCommandExceptionType SAVE_FAILED = new SimpleCommandExceptionType(
      Component.translatableWithFallback("commands.portalix.limits.save_failed", "Could not save portal limits. See the server log."));

  private PortalLimitCommands() {}

  static LiteralArgumentBuilder<CommandSourceStack> limits() {
    return literal("limits")
        .requires(source -> source.getServer().isDedicatedServer())
        .executes(context -> show(context.getSource(), session(context.getSource()).limits()))
        .then(limit("own", PortalViewLimits.MIN_OWN_RADIUS, PortalViewLimits.MAX_OWN_RADIUS,
            (current, value) -> new PortalViewLimits(value, current.maxOtherRadius(), current.maxRecursionDepth())))
        .then(limit("other", PortalViewLimits.MIN_OTHER_RADIUS, PortalViewLimits.MAX_OTHER_RADIUS,
            (current, value) -> new PortalViewLimits(current.maxOwnRadius(), value, current.maxRecursionDepth())))
        .then(limit("recursion", 0, PortalViewLimits.MAX_RECURSION_DEPTH,
            (current, value) -> new PortalViewLimits(current.maxOwnRadius(), current.maxOtherRadius(), value)));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> limit(String name, int min, int max,
      BiFunction<PortalViewLimits, Integer, PortalViewLimits> change) {
    return literal(name).then(argument("value", IntegerArgumentType.integer(min, max)).executes(context -> {
      var source = context.getSource();
      var session = session(source);
      var next = change.apply(session.limits(), IntegerArgumentType.getInteger(context, "value"));
      try {
        session.setLimits(next);
      } catch (IOException failure) {
        LogUtils.getLogger().error("Failed to save Portalix portal limits", failure);
        throw SAVE_FAILED.create();
      }
      return show(source, next);
    }));
  }

  private static PortalServerSession session(CommandSourceStack source) throws CommandSyntaxException {
    var session = PortalServerEvents.session(source.getServer());
    if (session == null) throw UNAVAILABLE.create();
    return session;
  }

  private static int show(CommandSourceStack source, PortalViewLimits limits) {
    source.sendSuccess(() -> Component.translatableWithFallback("commands.portalix.limits",
        "Portal limits: yours %s chunks, others %s chunks, nested layers %s.",
        limits.maxOwnRadius(), limits.maxOtherRadius(), limits.maxRecursionDepth()), false);
    return 1;
  }
}
