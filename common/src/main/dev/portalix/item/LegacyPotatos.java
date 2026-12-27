package dev.portalix.item;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.world.item.ItemStack;

// Both old item IDs resolve to the standard gun. Only the serialized ID still identifies the attachment.
public final class LegacyPotatos implements Codec.ResultFunction<ItemStack>, MapCodec.ResultFunction<ItemStack> {
  public static final LegacyPotatos INSTANCE = new LegacyPotatos();

  private LegacyPotatos() {}

  private static void restore(ItemStack stack, String id) {
    if ("portalix:potato_portal_gun".equals(id) || "portalix:potato_portalix".equals(id)) {
      PotatOS.attach(stack);
    }
  }

  @Override
  public <T> DataResult<ItemStack> apply(DynamicOps<T> ops, MapLike<T> input, DataResult<ItemStack> result) {
    var stack = result.result().orElse(ItemStack.EMPTY);
    if (stack.getItem() instanceof PortalGunItem) {
      restore(stack, ops.getStringValue(input.get("id")).result().orElse(""));
    }
    return result;
  }

  @Override
  public <T> DataResult<Pair<ItemStack, T>> apply(
      DynamicOps<T> ops, T input, DataResult<Pair<ItemStack, T>> result) {
    var decoded = result.result().orElse(null);
    if (decoded != null && decoded.getFirst().getItem() instanceof PortalGunItem) {
      restore(decoded.getFirst(), ops.get(input, "id").flatMap(ops::getStringValue).result().orElse(""));
    }
    return result;
  }

  @Override
  public <T> RecordBuilder<T> coApply(DynamicOps<T> ops, ItemStack stack, RecordBuilder<T> result) {
    return result;
  }

  @Override
  public <T> DataResult<T> coApply(DynamicOps<T> ops, ItemStack stack, DataResult<T> result) {
    return result;
  }
}
