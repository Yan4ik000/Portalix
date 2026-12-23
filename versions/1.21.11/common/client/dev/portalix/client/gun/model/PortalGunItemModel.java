package dev.portalix.client.gun.model;

import dev.portalix.PortalixMod;
import dev.portalix.client.gun.render.PortalGunItemRenderer;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalGunVariant;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class PortalGunItemModel implements ItemModel {
  private static final Set<Identifier> MODELS = Arrays.stream(PortalGunVariant.values())
      .map(PortalGunVariant::itemId)
      .collect(Collectors.toUnmodifiableSet());

  private final ItemModel original;

  private PortalGunItemModel(ItemModel original) {
    this.original = original;
  }

  public static ItemModel wrap(Identifier id, ItemModel model) {
    return MODELS.contains(id) ? new PortalGunItemModel(model) : model;
  }

  @Override
  public void update(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
      ItemDisplayContext context, ClientLevel level, ItemOwner owner, int seed) {
    if (!PortalixMod.isPortalix(stack)) {
      original.update(state, stack, resolver, context, level, owner, seed);
      return;
    }
    var model = GunModels.world();
    PortalGunVariant variant = PortalGunVariant.of(stack);
    state.appendModelIdentityElement(model);
    state.appendModelIdentityElement(variant);
    var layer = state.newLayer();
    layer.setupSpecialModel(
        PortalGunItemRenderer.INSTANCE,
        new PortalGunItemRenderer.Argument(
            context, owner instanceof Entity entity ? entity.getId() : -1, variant, stack.getItem(), GunMoisture.dryingSince(stack)));
    layer.setUsesBlockLight(context != ItemDisplayContext.GUI);
    layer.setExtents(model::extents);
    if (context != ItemDisplayContext.GUI) state.setAnimated();
  }
}
