package dev.portalix.paper.mixin.bootstrap;

import com.mojang.brigadier.CommandDispatcher;
import dev.portalix.server.PortalServerEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Commands.class)
abstract class CommandsMixin {
  // Use the dispatcher that receives the built-ins, before Paper copies the command tree.
  @ModifyArg(method = {"<init>*", "registerVanillaCommands*"}, at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/commands/AdvancementCommands;register(Lcom/mojang/brigadier/CommandDispatcher;)V"),
      require = 1, allow = 1)
  private static CommandDispatcher<CommandSourceStack> portalix$register(CommandDispatcher<CommandSourceStack> dispatcher) {
    PortalServerEvents.registerCommands(dispatcher, true);
    return dispatcher;
  }
}
