package dev.portalix.item;

import dev.portalix.PortalixMod;
import dev.portalix.platform.RegistryPlatform;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;

public final class PotatOS {
  private static final Supplier<DataComponentType<Unit>> ATTACHED =
      RegistryPlatform.INSTANCE.register(
          Registries.DATA_COMPONENT_TYPE, PortalixMod.id("potatos"),
          () -> DataComponentType.<Unit>builder()
              .persistent(Unit.CODEC)
              .networkSynchronized(StreamCodec.unit(Unit.INSTANCE))
              .build());

  private PotatOS() {}

  public static void initialize() {}

  public static boolean attached(ItemStack stack) {
    return PortalixMod.isPortalix(stack) && stack.has(ATTACHED.get());
  }

  static boolean addedBy(DataComponentPatch components) {
    return components.split().added().has(ATTACHED.get());
  }

  public static void attach(ItemStack stack) {
    stack.set(ATTACHED.get(), Unit.INSTANCE);
  }

  public static ItemStack detach(ItemStack stack) {
    var result = stack.copy();
    result.remove(ATTACHED.get());
    return result;
  }
}
