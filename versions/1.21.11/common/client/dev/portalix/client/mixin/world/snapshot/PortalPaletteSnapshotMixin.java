package dev.portalix.client.mixin.world.snapshot;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.portalix.client.world.snapshot.PalettePacking;
import dev.portalix.client.world.snapshot.PaletteReadView;
import dev.portalix.client.world.snapshot.PaletteSnapshot;
import dev.portalix.client.world.snapshot.PaletteSnapshotAccess;
import dev.portalix.client.world.snapshot.PaletteStorage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PalettedContainer.class)
abstract class PortalPaletteSnapshotMixin<T> implements PaletteSnapshotAccess<T> {
  @Shadow private volatile PalettedContainer.Data<T> data;
  @Shadow private Strategy<T> strategy;
  @Unique private volatile PalettedContainer.Data<T> portalix$shared;
  @Unique private volatile PaletteReadView<T> portalix$readOnly;

  @Shadow public abstract void acquire();

  @Shadow public abstract void release();

  @Inject(method = "pack", at = @At("HEAD"), cancellable = true)
  private void portalix$packUniformSection(Strategy<T> target,
      CallbackInfoReturnable<PalettedContainerRO.PackedData<T>> cir) {
    // Saving a departing view expands even a single block state to 4096 temporary IDs.
    // Unlike a published snapshot, a single-value palette must be read under the lock.
    var current = data;
    if (current.storage().getBits() != 0 || target != strategy || target.globalMap() != Block.BLOCK_STATE_REGISTRY)
      return;
    acquire();
    try {
      if (current == data) cir.setReturnValue(PalettePacking.pack(current, target));
    } finally {
      release();
    }
  }

  @Unique
  private PalettedContainer.@Nullable Data<T> portalix$snapshot() {
    // SingleValuePalette.copy() returns itself and read() mutates it. There are no
    // storage words to share in this case, so leave single-value sections to the caller.
    if (data.storage().getBits() == 0) return null;
    var published = portalix$shared;
    if (published != null && published == data) return published;
    acquire();
    try {
      portalix$shared = data;
      return data;
    } finally {
      release();
    }
  }

  @Override
  public @Nullable PalettedContainerRO<T> portalix$readOnly() {
    var published = portalix$readOnly;
    if (published != null && published.isViewOf(data)) return published;
    var snapshot = portalix$snapshot();
    if (snapshot == null) return null;
    var view = new PaletteReadView<>(snapshot, strategy);
    portalix$readOnly = view;
    return view;
  }

  @Override
  public @Nullable PaletteSnapshot<T> portalix$packetSnapshot() {
    var snapshot = portalix$snapshot();
    if (snapshot == null) return null;
    var configuration =
        ((StrategyAccessor) strategy).portalix$configuration(snapshot.storage().getBits());
    if (!snapshot.configuration().equals(configuration))
      snapshot = new PalettedContainer.Data<>(configuration, snapshot.storage(), snapshot.palette());
    return new PaletteSnapshot<>(snapshot, strategy.globalMap());
  }

  @Override
  public boolean portalix$readSnapshot(FriendlyByteBuf buffer, PaletteSnapshot<T> snapshot) {
    if (!snapshot.read(buffer, strategy)) return false;
    acquire();
    try {
      data = snapshot.data();
      if (portalix$readOnly != null && !portalix$readOnly.isViewOf(data))
        portalix$readOnly = null;
      portalix$shared = data;
      return true;
    } finally {
      release();
    }
  }

  // Single updates go through indexed writers. Bulk fills since 26.4 write directly to storage.
  // Detach before idFor can change a published palette, even when the storage does not resize.
  @ModifyExpressionValue(
      method = {"getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", "set(ILjava/lang/Object;)V", "onResize", "fillUnchecked"},
      at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, ordinal = 0, target =
          "Lnet/minecraft/world/level/chunk/PalettedContainer;data:Lnet/minecraft/world/level/chunk/PalettedContainer$Data;"),
      require = PaletteStorage.DIRECT_WRITERS, allow = PaletteStorage.DIRECT_WRITERS)
  private PalettedContainer.Data<T> portalix$writableData(PalettedContainer.Data<T> original) {
    if (original != portalix$shared) return original;
    data = original.copy();
    portalix$readOnly = null;
    portalix$shared = null;
    return data;
  }

  @ModifyArg(
      method = "read", index = 0,
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/level/chunk/PalettedContainer;createOrReuseData(Lnet/minecraft/world/level/chunk/PalettedContainer$Data;I)Lnet/minecraft/world/level/chunk/PalettedContainer$Data;"))
  private PalettedContainer.Data<T> portalix$reuse(PalettedContainer.Data<T> previous) {
    return previous == portalix$shared ? null : previous;
  }

  @Inject(method = "read", at = @At("RETURN"))
  private void portalix$packetReplacedData(FriendlyByteBuf buffer, CallbackInfo ci) {
    if (portalix$shared != null && portalix$shared != data) {
      portalix$readOnly = null;
      portalix$shared = null;
    }
  }
}
