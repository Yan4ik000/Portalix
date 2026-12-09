package dev.portalix.gun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.portalix.PortalixMod;
import dev.portalix.platform.RegistryPlatform;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

public final class GunMoisture {
  public static final long SUBMERGED = -1;
  public static final long DRY = -2;
  private static final int WARNING_START = 40;
  private static final int BLINK_PERIOD = 20;
  private static final int DRYING_TICKS = 200;
  private static final int READY_END = DRYING_TICKS + 60;
  private static final Supplier<DataComponentType<Long>> DRYING_SINCE =
      RegistryPlatform.INSTANCE.register(
          Registries.DATA_COMPONENT_TYPE, PortalixMod.id("drying_since"),
          () -> DataComponentType.<Long>builder()
              .persistent(Codec.LONG.validate(tick -> tick >= SUBMERGED ? DataResult.success(tick)
                  : DataResult.error(() -> "Invalid gun drying time: " + tick)))
              .networkSynchronized(ByteBufCodecs.VAR_LONG).build());

  private GunMoisture() {}

  public static void initialize() {}

  public static long dryingSince(ItemStack stack) {
    return stack.getOrDefault(DRYING_SINCE.get(), DRY);
  }

  public static void clear(ItemStack stack) {
    stack.remove(DRYING_SINCE.get());
  }

  /** Returns true only on entry into water. */
  public static boolean update(ItemStack stack, boolean submerged, long now) {
    long since = dryingSince(stack);
    if (submerged && since != SUBMERGED) {
      stack.set(DRYING_SINCE.get(), SUBMERGED);
      return true;
    }
    if (!submerged && since == SUBMERGED) stack.set(DRYING_SINCE.get(), now);
    else if (since >= 0 && now - since >= READY_END) clear(stack);
    return false;
  }

  public static boolean blocked(long since, long now) {
    return since == SUBMERGED || since >= 0 && now - since < DRYING_TICKS;
  }

  public static boolean warningPulse(long since, long previousTick, long now) {
    if (indicator(since, now) != Indicator.RED) return false;
    long pulseTick = now - (now - since - WARNING_START) % BLINK_PERIOD;
    return previousTick < pulseTick && pulseTick <= now;
  }

  public enum Indicator { NORMAL, OFF, RED, GREEN }

  public static Indicator indicator(long since, long now) {
    if (since == DRY) return Indicator.NORMAL;
    long elapsed = now - since;
    if (since == SUBMERGED || elapsed < WARNING_START) return Indicator.OFF;
    if (elapsed < DRYING_TICKS) return elapsed % BLINK_PERIOD < BLINK_PERIOD / 2 ? Indicator.RED : Indicator.OFF;
    return elapsed < READY_END ? Indicator.GREEN : Indicator.NORMAL;
  }
}
