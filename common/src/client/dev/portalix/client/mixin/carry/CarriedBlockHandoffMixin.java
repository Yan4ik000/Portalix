package dev.portalix.client.mixin.carry;

import dev.portalix.carry.CarriedBlock;
import dev.portalix.client.carry.CarriedBlockHandoff;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class CarriedBlockHandoffMixin implements CarriedBlockHandoff.Access {
  @Unique private final CarriedBlockHandoff portalix$blocks = new CarriedBlockHandoff();

  @Override
  public CarriedBlockHandoff portalix$blockHandoff() {
    return portalix$blocks;
  }

  @Inject(method = "addEntity", at = @At("TAIL"))
  private void portalix$added(Entity entity, CallbackInfo ci) {
    if (entity instanceof CarriedBlock block) portalix$blocks.added(block);
  }

  @Inject(method = "setServerVerifiedBlockState", at = @At("TAIL"))
  private void portalix$changed(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
    if (state.is(Blocks.ENCHANTING_TABLE) || state.is(Blocks.BELL) || state.getBlock() instanceof ChestBlock)
      portalix$blocks.changed((ClientLevel) (Object) this, pos);
  }

  @Inject(method = "removeEntity", at = @At("HEAD"), cancellable = true)
  private void portalix$remove(int id, Entity.RemovalReason reason, CallbackInfo ci) {
    if (((ClientLevel) (Object) this).getEntity(id) instanceof CarriedBlock block
        && portalix$blocks.removing(block, reason)) ci.cancel();
  }
}
