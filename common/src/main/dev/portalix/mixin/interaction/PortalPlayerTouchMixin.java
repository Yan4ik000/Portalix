package dev.portalix.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.portalix.portal.query.PortalPlayerContacts;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PortalPlayerTouchMixin {
  @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"),
      require = 1, allow = 1)
  private List<Entity> portalix$pickup(Level level, Entity player, AABB area, Operation<List<Entity>> original,
      @Share("pickupRoutes") LocalRef<Map<Entity, PortalPlayerContacts.Route>> routes) {
    var local = original.call(level, player, area);
    if (level.isClientSide()) return local;
    var contacts = PortalPlayerContacts.collect((Player) player, area, local);
    routes.set(contacts.routes());
    return contacts.entities();
  }

  @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target =
      "Lnet/minecraft/world/entity/player/Player;touch(Lnet/minecraft/world/entity/Entity;)V"), require = 2, allow = 2)
  private void portalix$touch(Player player, Entity entity, Operation<Void> original,
      @Share("pickupRoutes") LocalRef<Map<Entity, PortalPlayerContacts.Route>> routes) {
    var contacts = routes.get();
    var route = contacts == null ? null : contacts.get(entity);
    if (route == null) original.call(player, entity);
    else PortalPlayerContacts.touch(player, entity, route, () -> original.call(player, entity));
  }
}
