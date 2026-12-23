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
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.TransmuteResult;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

public final class GunUpgradeRecipe implements CraftingRecipe {
  private static final Logger LOGGER = LogUtils.getLogger();
  private static final MapCodec<GunUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
      instance.group(
          Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(GunUpgradeRecipe::showNotification),
          Codec.STRING.optionalFieldOf("group", "").forGetter(GunUpgradeRecipe::group),
          CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC)
              .forGetter(GunUpgradeRecipe::category),
          TransmuteResult.CODEC.validate(result ->
              result.item().value() instanceof PortalGunItem && result.count() == 1
                  ? DataResult.success(result)
                  : DataResult.error(() -> "A Portalix upgrade must produce one Portalix"))
              .fieldOf("result").forGetter(recipe -> recipe.output),
          Ingredient.CODEC.listOf(2, 9).fieldOf("ingredients").forGetter(recipe -> recipe.ingredients))
          .apply(instance, GunUpgradeRecipe::new));
  private static final StreamCodec<RegistryFriendlyByteBuf, GunUpgradeRecipe> STREAM_CODEC =
      StreamCodec.composite(
          ByteBufCodecs.BOOL, GunUpgradeRecipe::showNotification,
          ByteBufCodecs.STRING_UTF8, GunUpgradeRecipe::group,
          CraftingBookCategory.STREAM_CODEC, GunUpgradeRecipe::category,
          TransmuteResult.STREAM_CODEC, recipe -> recipe.output,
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
  private final TransmuteResult output;
  private final List<Ingredient> ingredients;
  private final ShapelessRecipe shapeless;

  private GunUpgradeRecipe(boolean showNotification, String group, CraftingBookCategory category,
      TransmuteResult output, List<Ingredient> ingredients) {
    this.showNotification = showNotification;
    this.output = output;
    this.ingredients = ingredients;
    this.shapeless = new ShapelessRecipe(group, category,
        new ItemStack(output.item(), output.count(), output.components()), ingredients);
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
  public String group() {
    return shapeless.group();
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
  public PlacementInfo placementInfo() {
    return shapeless.placementInfo();
  }

  @Override
  public List<RecipeDisplay> display() {
    return shapeless.display();
  }

  @Override
  public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
    return GunUpgrade.assemble(input, base -> ItemStack.validateStrict(output.apply(base))
        .ifError(error -> LOGGER.warn("Invalid Portalix upgrade result {}: {}", output.item(), error.message()))
        .result().orElse(ItemStack.EMPTY));
  }
}
