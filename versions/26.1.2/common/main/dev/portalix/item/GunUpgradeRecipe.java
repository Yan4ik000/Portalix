package dev.portalix.item;

import com.google.common.base.Suppliers;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.portalix.PortalixMod;
import dev.portalix.platform.RegistryPlatform;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;

public final class GunUpgradeRecipe extends CustomRecipe {
  private static final MapCodec<GunUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
      instance.group(
          CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
          CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
          ItemStackTemplate.CODEC.validate(result ->
              result.item().value() instanceof PortalGunItem && result.count() == 1
                  ? DataResult.success(result)
                  : DataResult.error(() -> "A Portalix upgrade must produce one Portalix"))
              .fieldOf("result").forGetter(recipe -> recipe.output),
          Ingredient.CODEC.listOf(2, 9).fieldOf("ingredients").forGetter(recipe -> recipe.ingredients))
          .apply(instance, GunUpgradeRecipe::new));
  private static final StreamCodec<RegistryFriendlyByteBuf, GunUpgradeRecipe> STREAM_CODEC =
      StreamCodec.composite(
          CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
          CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
          ItemStackTemplate.STREAM_CODEC, recipe -> recipe.output,
          Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), recipe -> recipe.ingredients,
          GunUpgradeRecipe::new);
  private static final Supplier<RecipeSerializer<GunUpgradeRecipe>> SERIALIZER =
      RegistryPlatform.INSTANCE.register(
          Registries.RECIPE_SERIALIZER, PortalixMod.id("gun_upgrade"),
          () -> new RecipeSerializer<>(CODEC, STREAM_CODEC));

  private final CommonInfo commonInfo;
  private final CraftingBookInfo bookInfo;
  private final ItemStackTemplate output;
  private final List<Ingredient> ingredients;
  private final Supplier<ShapelessRecipe> shapeless;
  private final GunUpgrade upgrade;

  private GunUpgradeRecipe(CommonInfo common, CraftingBookInfo book, ItemStackTemplate output,
      List<Ingredient> ingredients) {
    this.commonInfo = common;
    this.bookInfo = book;
    this.output = output;
    this.ingredients = ingredients;
    this.upgrade = new GunUpgrade(output.item().value(), output.components());
    this.shapeless = Suppliers.memoize(() -> new ShapelessRecipe(
        common, book, output, upgrade.ingredients(ingredients)));
  }

  public static void initialize() {}

  public ItemStack resultStack() {
    return output.create();
  }

  public boolean installsPotatos() {
    return upgrade.installsPotatos();
  }

  public static boolean installsPotatos(SlotDisplay.ItemStackSlotDisplay result) {
    return result.stack().item().value() instanceof PortalGunItem && PotatOS.addedBy(result.stack().components());
  }

  @Override
  public RecipeSerializer<GunUpgradeRecipe> getSerializer() {
    return SERIALIZER.get();
  }

  @Override
  public boolean isSpecial() {
    return false;
  }

  @Override
  public boolean showNotification() {
    return commonInfo.showNotification();
  }

  @Override
  public String group() {
    return bookInfo.group();
  }

  @Override
  public CraftingBookCategory category() {
    return bookInfo.category();
  }

  @Override
  public boolean matches(CraftingInput input, Level level) {
    return shapeless.get().matches(input, level) && upgrade.matches(input);
  }

  @Override
  public PlacementInfo placementInfo() {
    return shapeless.get().placementInfo();
  }

  @Override
  public List<RecipeDisplay> display() {
    return shapeless.get().display();
  }

  @Override
  public ItemStack assemble(CraftingInput input) {
    return upgrade.assemble(input, base -> TransmuteRecipe.createWithOriginalComponents(output, base));
  }
}
