package dev.portalix.paper.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.paper.PaperPlayerTeleport;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.PluginManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(ServerPlayer.class)
abstract class PlayerTeleportMixin {
  @WrapOperation(
      method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;",
      slice = @Slice(to = @At(value = "INVOKE", target =
          "Lorg/bukkit/event/player/PlayerTeleportEvent;getTo()Lorg/bukkit/Location;")),
      at = @At(value = "INVOKE", target = "Lorg/bukkit/plugin/PluginManager;callEvent(Lorg/bukkit/event/Event;)V"),
      require = 1, allow = 1)
  private void portalix$teleportEvent(PluginManager manager, Event event, Operation<Void> original) {
    if (event instanceof PlayerTeleportEvent teleport && PaperPlayerTeleport.alreadyDispatched(teleport)) return;
    original.call(manager, event);
  }
}
