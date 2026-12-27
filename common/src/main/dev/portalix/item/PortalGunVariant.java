package dev.portalix.item;

import com.google.gson.JsonArray;
import dev.portalix.PortalixMod;
import dev.portalix.resource.ModAssetLoader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public enum PortalGunVariant implements ModItems.GunVariant {
  STANDARD("standard", "", "portal_gun"),
  ORANGE("orange"),
  BLUE("blue"),
  GREEN("green"),
  AMETHYST("amethyst"),
  NEON("neon"),
  MONOCHROME("monochrome"),
  COPPER("copper"),
  ICE("ice"),
  MAGMA("magma");

  private final String palette;
  private final String skin;
  private final ResourceKey<Item> itemKey;

  PortalGunVariant(String palette) {
    this(palette, "_" + palette, palette + "_portal_gun");
  }

  PortalGunVariant(String palette, String skin, String itemName) {
    this.palette = palette;
    this.skin = skin;
    this.itemKey = ResourceKey.create(Registries.ITEM, PortalixMod.id(itemName));
  }

  public static PortalGunVariant of(ItemStack stack) {
    if (stack.getItem() instanceof PortalGunItem gun) return gun.variant();
    throw new IllegalArgumentException("Not a portal gun");
  }

  public String palette() {
    return palette;
  }

  public String skin() {
    return skin;
  }

  @Override
  public ResourceKey<Item> itemKey() {
    return itemKey;
  }

  public int reticleColor(boolean secondary) {
    return Palettes.BY_NAME.get(palette).reticle().select(secondary);
  }

  public int particleColor(boolean secondary) {
    return Palettes.BY_NAME.get(palette).particles().select(secondary);
  }

  public int indicatorColor(boolean secondary) {
    return Palettes.BY_NAME.get(palette).indicator().select(secondary);
  }

  public int shotColor(boolean secondary) {
    var colors = Palettes.BY_NAME.get(palette);
    return (colors.shot() == null ? colors.particles() : colors.shot()).select(secondary);
  }

  public int shotGlowColor(boolean secondary) {
    var colors = Palettes.BY_NAME.get(palette);
    return (colors.shot() == null ? colors.glow() : colors.shot()).select(secondary);
  }

  public int rimColor(boolean secondary) {
    return Palettes.BY_NAME.get(palette).rim().select(secondary);
  }

  public int particleGlowColor(boolean secondary) {
    return Palettes.BY_NAME.get(palette).glow().select(secondary);
  }

  public boolean usesTintedRim() {
    return Palettes.BY_NAME.get(palette).rim() != null;
  }

  private record Colors(int primary, int secondary) {
    private static Colors read(JsonArray pair) {
      return new Colors(rgb(pair.get(0).getAsJsonArray()), rgb(pair.get(1).getAsJsonArray()));
    }

    private static int rgb(JsonArray color) {
      return color.get(0).getAsInt() << 16 | color.get(1).getAsInt() << 8 | color.get(2).getAsInt();
    }

    int select(boolean useSecondary) {
      return useSecondary ? secondary : primary;
    }
  }

  private record Palette(
      Colors particles, Colors rim, Colors glow, Colors indicator, Colors shot, Colors reticle) {}

  private static final class Palettes {
    static final Map<String, Palette> BY_NAME = load();

    private static Map<String, Palette> load() {
      var data = ModAssetLoader.json("/assets/portalix/gun_palettes.json");
      Map<String, Palette> palettes = new HashMap<>();
      for (PortalGunVariant variant : values()) {
        palettes.computeIfAbsent(
            variant.palette(),
            name -> {
              var entry = data.getAsJsonObject(name);
              var particles = Colors.read(entry.getAsJsonArray("particles"));
              var rim = entry.get("rim");
              var glow = entry.get("glow");
              return new Palette(
                  particles,
                  rim.isJsonNull() ? null : Colors.read(rim.getAsJsonArray()),
                  glow.isJsonNull() ? particles : Colors.read(glow.getAsJsonArray()),
                  entry.has("indicator") ? Colors.read(entry.getAsJsonArray("indicator")) : particles,
                  entry.has("shot") ? Colors.read(entry.getAsJsonArray("shot")) : null,
                  Colors.read(entry.getAsJsonArray("reticle")));
            });
      }
      return Map.copyOf(palettes);
    }
  }
}
