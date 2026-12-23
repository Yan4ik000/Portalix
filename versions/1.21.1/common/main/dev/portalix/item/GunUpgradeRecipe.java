package dev.portalix.item;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.portalix.PortalixMod;
import dev.portalix.platform.RegistryPlatform;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

public final class GunUpgradeRecipe implements CraftingRecipe {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final MapCodec<GunUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
      instance.group(
          Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(GunUpgradeRecipe::showNotification),
          Codec.STRING.optionalFieldOf("group", "").forGetter(GunUpgradeRecipe::getGroup),
          CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC)
              .forGetter(GunUpgradeRecipe::category),
          ItemStack.CODEC.validate(result ->
              result.getItem() instanceof PortalGunItem && result.getCount() == 1
                  ? DataResult.success(result)
                  : DataResult.error(() -> "A Portalix upgrade must produce one Portalix"))
              .fieldOf("result").forGetter(recipe -> recipe.output),
          Ingredient.CODEC_NONEMPTY.listOf(2, 9).fieldOf("ingredients").forGetter(recipe -> recipe.ingredients))
          .apply(instance, GunUpgradeRecipe::new));
  private static final StreamCodec<RegistryFriendlyByteBuf, GunUpgradeRecipe> STREAM_CODEC =
      StreamCodec.composite(
          ByteBufCodecs.BOOL, GunUpgradeRecipe::showNotification,
          ByteBufCodecs.STRING_UTF8, GunUpgradeRecipe::getGroup,
          CraftingBookCategory.STREAM_CODEC, GunUpgradeRecipe::category,
          ItemStack.STREAM_CODEC, recipe -> recipe.output,
          Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), recipe -> recipe.ingredients,
          GunUpgradeRecipe::new);
  private static final Supplier<RecipeSerializer<GunUpgradeRecipe>> SERIALIZER =
      RegistryPlatform.INSTANCE.register(
          Registries.RECIPE_SERIALIZER, PortalixMod.id("gun_upgrade"),
          () -> new RecipeSerializer<>() {
            @Override
            public MapCodec<GunUpgradeRecipe> codec() {
              return CODEC;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, GunUpgradeRecipe> streamCodec() {
              return STREAM_CODEC;
            }
          });

  private final boolean showNotification;
  private final ItemStack output;
  private final List<Ingredient> ingredients;
  private final ShapelessRecipe shapeless;

  private GunUpgradeRecipe(boolean showNotification, String group, CraftingBookCategory category,
      ItemStack output, List<Ingredient> ingredients) {
    this.showNotification = showNotification;
    this.output = output;
    this.ingredients = ingredients;
    this.shapeless = new ShapelessRecipe(group, category,
        output, NonNullList.of(Ingredient.EMPTY, ingredients.toArray(Ingredient[]::new)));
  }

  public static void initialize() {}

  @Override
  public RecipeSerializer<GunUpgradeRecipe> getSerializer() {
    return SERIALIZER.get();
  }

  @Override
  public boolean showNotification() {
    return showNotification;
  }

  @Override
  public String getGroup() {
    return shapeless.getGroup();
  }

  @Override
  public CraftingBookCategory category() {
    return shapeless.category();
  }

  @Override
  public boolean matches(CraftingInput input, Level level) {
    return shapeless.matches(input, level) && !GunUpgrade.baseGun(input).isEmpty();
  }

  @Override
  public NonNullList<Ingredient> getIngredients() {
    return shapeless.getIngredients();
  }

  @Override
  public boolean canCraftInDimensions(int width, int height) {
    return shapeless.canCraftInDimensions(width, height);
  }

  @Override
  public ItemStack getResultItem(HolderLookup.Provider registries) {
    return output;
  }

  @Override
  public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
    return GunUpgrade.assemble(input, base -> {
      var upgraded = base.transmuteCopy(output.getItem(), output.getCount());
      upgraded.applyComponents(output.getComponentsPatch());
      return ItemStack.validateComponents(upgraded.getComponents()).map(ignored -> upgraded)
          .ifError(error -> LOGGER.warn("Invalid Portalix upgrade result {}: {}", output.getItem(), error.message()))
          .result().orElse(ItemStack.EMPTY);
    });
  }
}
