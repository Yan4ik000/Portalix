package dev.portalix.mixin.world.snapshot;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.world.snapshot.PalettePacking;
import dev.portalix.world.snapshot.PaletteReadView;
import dev.portalix.world.snapshot.PaletteSnapshot;
import dev.portalix.world.snapshot.PaletteSnapshotAccess;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.IdMap;
import org.spongepowered.asm.mixin.Final;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.PalettedContainer.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PalettedContainer.class)
abstract class PortalPaletteSnapshotMixin<T> implements PaletteSnapshotAccess<T> {
  @Shadow private volatile PalettedContainer.Data<T> data;
  @Shadow @Final private Strategy strategy;
  @Shadow @Final private IdMap<T> registry;
  @Unique private final ReentrantLock portalix$lock = new ReentrantLock();
  @Unique private volatile PalettedContainer.Data<T> portalix$shared;
  @Unique private volatile PaletteReadView<T> portalix$readOnly;

  @Shadow
  protected abstract T get(int index);

  @Shadow
  private T getAndSet(int index, T value) {
    throw new AssertionError();
  }

  @WrapOperation(
      method = "<init>*",
      at = @At(value = "NEW", target = "net/minecraft/util/ThreadingDetector"))
  private ThreadingDetector portalix$unusedDetector(
      String name, Operation<ThreadingDetector> original) {

    return null;
  }

  @WrapMethod(method = "acquire")
  private void portalix$acquire(Operation<Void> original) {
    portalix$lock.lock();
  }

  @WrapMethod(method = "release")
  private void portalix$release(Operation<Void> original) {
    portalix$lock.unlock();
  }

  @WrapMethod(method = "pack")
  private PalettedContainerRO.PackedData<T> portalix$packPalette(
      IdMap<T> ids, Strategy target, Operation<PalettedContainerRO.PackedData<T>> original) {
    portalix$lock.lock();
    try {
      return PalettePacking.pack(data, ids, target);
    } finally {
      portalix$lock.unlock();
    }
  }

  @Unique
  private PalettedContainer.Data<T> portalix$snapshot() {
    // Writers detach before changing published storage. Check identity as a packet
    // can replace data while the previous snapshot is still held by a build task.
    var published = portalix$shared;
    if (published != null && published == data) return published;
    portalix$lock.lock();
    try {
      portalix$shared = data;
      return data;
    } finally {
      portalix$lock.unlock();
    }
  }

  @Override
  public PalettedContainerRO<T> portalix$readOnly() {
    var published = portalix$readOnly;
    if (published != null && published.isViewOf(data)) return published;
    portalix$lock.lock();
    try {
      portalix$shared = data;
      if (portalix$readOnly == null || !portalix$readOnly.isViewOf(data))
        portalix$readOnly = new PaletteReadView<>(data, registry, strategy);
      return portalix$readOnly;
    } finally {
      portalix$lock.unlock();
    }
  }

  @Override
  public PaletteSnapshot<T> portalix$packetSnapshot() {
    var snapshot = portalix$snapshot();
    // A small linear palette and a replacement hash palette can use the same
    // four-bit wire format. Match the configuration selected by the receiver.
    var configuration = strategy.getConfiguration(registry, snapshot.storage().getBits());
    if (!snapshot.configuration().equals(configuration))
      snapshot = new PalettedContainer.Data<>(configuration, snapshot.storage(), snapshot.palette());
    return new PaletteSnapshot<>(snapshot, registry);
  }

  @Override
  public boolean portalix$readSnapshot(FriendlyByteBuf buffer, PaletteSnapshot<T> snapshot) {
    portalix$lock.lock();
    try {
      if (!snapshot.read(buffer, registry, strategy)) return false;
      data = snapshot.data();
      if (portalix$readOnly != null && !portalix$readOnly.isViewOf(data))
        portalix$readOnly = null;
      portalix$shared = data;
      return true;
    } finally {
      portalix$lock.unlock();
    }
  }

  @WrapMethod(method = "copy")
  private PalettedContainer<T> portalix$copy(Operation<PalettedContainer<T>> original) {
    var snapshot = portalix$snapshot();
    var copy = PalettedContainerAccessor.portalix$create(registry, strategy, snapshot);
    ((PortalPaletteSnapshotMixin<T>) (Object) copy).portalix$shared = snapshot;
    return copy;
  }

  @Shadow
  protected abstract PalettedContainer.Data<T> createOrReuseData(PalettedContainer.Data<T> previous, int bits);

  @Unique
  private void portalix$detach() {
    if (portalix$shared != null) {
      // Palettes in 1.21.1 hold a resize callback bound to their original container.
      // Rebuild it on the writer, including when a local packet shared the server's data.
      var previous = data;
      var owned = createOrReuseData(null, previous.storage().getBits());
      owned.copyFrom(previous.palette(), previous.storage());
      data = owned;
      portalix$readOnly = null;
      portalix$shared = null;
    }
  }

  // Lithium can send ordinary writes through the unchecked path. Serialize the
  // indexed mutation with snapshot publication without allocating a varargs
  // array for every block written during terrain generation.
  @Redirect(
      method = "getAndSetUnchecked",
      at = @At(value = "INVOKE", target =
          "Lnet/minecraft/world/level/chunk/PalettedContainer;getAndSet(ILjava/lang/Object;)Ljava/lang/Object;"))
  private T portalix$uncheckedWrite(PalettedContainer<T> container, int index, T value) {
    if (portalix$lock.isHeldByCurrentThread()) return getAndSet(index, value);
    portalix$lock.lock();
    try {
      return getAndSet(index, value);
    } finally {
      portalix$lock.unlock();
    }
  }

  @ModifyExpressionValue(
      method = {"getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", "set(ILjava/lang/Object;)V"},
      at = @At(value = "FIELD", target =
          "Lnet/minecraft/world/level/chunk/PalettedContainer;data:Lnet/minecraft/world/level/chunk/PalettedContainer$Data;"))
  private PalettedContainer.Data<T> portalix$writableData(
      PalettedContainer.Data<T> original,
      @Local(argsOnly = true) int index,
      @Local(argsOnly = true) T value) {
    if (portalix$shared != null && get(index) != value) {
      portalix$detach();
      return data;
    }
    return original;
  }

  @WrapMethod(method = "read")
  private void portalix$read(FriendlyByteBuf buffer, Operation<Void> original) {
    portalix$lock.lock();
    try {
      original.call(buffer);
      portalix$readOnly = null;
      portalix$shared = null;
    } finally {
      portalix$lock.unlock();
    }
  }

  @WrapOperation(
      method = "read",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/chunk/PalettedContainer;createOrReuseData(Lnet/minecraft/world/level/chunk/PalettedContainer$Data;I)Lnet/minecraft/world/level/chunk/PalettedContainer$Data;"))
  private PalettedContainer.Data<T> portalix$packetData(
      PalettedContainer<T> container,
      PalettedContainer.Data<T> previous,
      int bits,
      Operation<PalettedContainer.Data<T>> original) {

    return original.call(container, portalix$shared != null ? null : previous, bits);
  }

  @WrapMethod(method = "onResize")
  private int portalix$resize(int bits, T value, Operation<Integer> original) {
    portalix$lock.lock();
    try {
      portalix$detach();
      return original.call(bits, value);
    } finally {
      portalix$lock.unlock();
    }
  }
}
