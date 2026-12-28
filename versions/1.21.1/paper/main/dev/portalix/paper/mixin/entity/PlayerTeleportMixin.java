package dev.portalix.paper.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.portalix.paper.PaperPlayerTeleport;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.PluginManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CraftPlayer.class)
abstract class PlayerTeleportMixin {
  @WrapOperation(
      method = "teleport(Lorg/bukkit/Location;Lorg/bukkit/event/player/PlayerTeleportEvent$TeleportCause;[Lio/papermc/paper/entity/TeleportFlag;)Z",
      at = @At(value = "INVOKE", target = "Lorg/bukkit/plugin/PluginManager;callEvent(Lorg/bukkit/event/Event;)V"),
      require = 1, allow = 1)
  private void portalix$teleportEvent(PluginManager manager, Event event, Operation<Void> original) {
    if (event instanceof PlayerTeleportEvent teleport && PaperPlayerTeleport.alreadyDispatched(teleport)) return;
    original.call(manager, event);
  }
}
