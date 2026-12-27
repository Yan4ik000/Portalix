package dev.portalix.item;

import dev.portalix.PortalixMod;
import dev.portalix.platform.RegistryPlatform;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

public final class ModItems {
  private static final Map<PortalGunVariant, Supplier<Item>> GUNS = registerGuns();
  public static final Supplier<Item> CONTROL_BOARD = register("control_board");
  public static final Supplier<Item> PORTAL_CORE = register("portal_core");
  public static final Supplier<Item> PORTAL_GUN_SHELL = register("portal_gun_shell");
  public static final Supplier<Item> MINIATURE_BLACK_HOLE = register("miniature_black_hole");
  public static final Supplier<Item> COOLING_UNIT = register("cooling_unit");
  public static final Supplier<Item> AI_MODULE = register("ai_module");
  public static final Supplier<Item> POTATOS = register("potatos");

  private ModItems() {}

  interface GunVariant {
    ResourceKey<Item> itemKey();

    default Identifier itemId() {
      return itemKey().identifier();
    }
  }

  public static Item gun(PortalGunVariant variant) {
    return GUNS.get(variant).get();
  }

  private static Map<PortalGunVariant, Supplier<Item>> registerGuns() {
    var guns = new EnumMap<PortalGunVariant, Supplier<Item>>(PortalGunVariant.class);
    for (PortalGunVariant variant : PortalGunVariant.values()) {
      var id = variant.itemId();
      guns.put(variant, RegistryPlatform.INSTANCE.register(Registries.ITEM, id,
          () -> new PortalGunItem(new Item.Properties().setId(variant.itemKey()).stacksTo(1), variant)));
    }
    return guns;
  }

  private static Supplier<Item> register(String name) {
    var id = PortalixMod.id(name);
    return RegistryPlatform.INSTANCE.register(Registries.ITEM, id, () -> new Item(
        new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))));
  }

  public static void initialize() {
    // Old stacks resolve to the current items and serialize with their new IDs on the next save.
    var platform = RegistryPlatform.INSTANCE;
    platform.addItemAlias(PortalixMod.id("portalix"), PortalGunVariant.STANDARD.itemId());
    platform.addItemAlias(PortalixMod.id("potato_portalix"), PortalGunVariant.STANDARD.itemId());
    platform.addItemAlias(PortalixMod.id("potato_portal_gun"), PortalGunVariant.STANDARD.itemId());
    platform.addItemAlias(PortalixMod.id("orange_portalix"), PortalGunVariant.ORANGE.itemId());
    platform.addItemAlias(PortalixMod.id("blue_portalix"), PortalGunVariant.BLUE.itemId());
    platform.addItemAlias(PortalixMod.id("green_portalix"), PortalGunVariant.GREEN.itemId());
    platform.addItemAlias(PortalixMod.id("amethyst_portalix"), PortalGunVariant.AMETHYST.itemId());
    platform.addItemAlias(PortalixMod.id("neon_portalix"), PortalGunVariant.NEON.itemId());
    platform.addItemAlias(PortalixMod.id("monochrome_portalix"), PortalGunVariant.MONOCHROME.itemId());
    platform.addItemAlias(PortalixMod.id("portalix_shell"), PortalixMod.id("portal_gun_shell"));

    platform.appendItems(
        ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("tools_and_utilities")),
        List.copyOf(GUNS.values()));
    platform.appendItems(
        ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients")),
        List.of(CONTROL_BOARD, PORTAL_GUN_SHELL, PORTAL_CORE, MINIATURE_BLACK_HOLE,
            COOLING_UNIT, AI_MODULE, POTATOS));
  }
}
