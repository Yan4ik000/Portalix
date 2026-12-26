package dev.portalix.item;

import dev.portalix.PortalixMod;
import dev.portalix.compat.minecraft.StoredItems;
import dev.portalix.gun.GunMoisture;
import java.util.List;
import dev.portalix.platform.RegistryPlatform;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

public final class PortalGunIdentity {
  public static final Supplier<DataComponentType<UUID>> ID =
      RegistryPlatform.INSTANCE.register(
          Registries.DATA_COMPONENT_TYPE,
          PortalixMod.id("gun_id"),
          () -> DataComponentType.<UUID>builder()
              .persistent(UUIDUtil.CODEC)
              .networkSynchronized(UUIDUtil.STREAM_CODEC)
              .build());

  private PortalGunIdentity() {}

  public static UUID get(ItemStack stack) {
    return PortalixMod.isPortalix(stack) ? stack.get(ID.get()) : null;
  }

  public static void clearCopy(ItemStack stack) {
    clearCopy(stack, false);
  }

  public static void clearHotbarCopy(ItemStack stack) {
    clearCopy(stack, true);
  }

  private static boolean clearCopy(ItemStack stack, boolean fromHotbar) {
    if (stack.isEmpty()) return false;
    boolean changed = false;
    if (PortalixMod.isPortalix(stack)) {
      changed = stack.remove(ID.get()) != null;
      // Saved hotbars can outlive a world. Its drying tick has no meaning in another world.
      if (fromHotbar && GunMoisture.dryingSince(stack) != GunMoisture.DRY) {
        GunMoisture.clear(stack);
        changed = true;
      }
    }

    var container = stack.get(DataComponents.CONTAINER);
    if (container != null) {
      var items = StoredItems.copies(container);
      if (clearCopies(items, fromHotbar)) {
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        changed = true;
      }
    }
    var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
    if (bundle != null) {
      var items = StoredItems.copies(bundle);
      if (clearCopies(items, fromHotbar)) {
        stack.set(DataComponents.BUNDLE_CONTENTS, StoredItems.bundle(items));
        changed = true;
      }
    }
    return changed;
  }

  private static boolean clearCopies(List<ItemStack> items, boolean fromHotbar) {
    boolean changed = false;
    for (var item : items) changed |= clearCopy(item, fromHotbar);
    return changed;
  }

  public static UUID ensure(ItemStack stack) {
    if (!PortalixMod.isPortalix(stack)) throw new IllegalArgumentException("Not a portalix");
    UUID id = stack.get(ID.get());
    if (id == null) {
      id = UUID.randomUUID();
      stack.set(ID.get(), id);
    }
    return id;
  }

  public static void initialize() {}
}
