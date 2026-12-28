package dev.portalix.paper.mixin.entity;

import dev.portalix.network.portal.EntityPortalDataPayload;
import dev.portalix.paper.PaperPortalData;
import dev.portalix.portal.traversal.PortalItemRotation;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntity.class)
abstract class ItemPortalDataMixin implements PortalItemRotation.Access, PaperPortalData {
  @Unique private static final Quaternionfc PORTALIX_IDENTITY = new Quaternionf();
  @Unique private Quaternionfc portalix$heading = PORTALIX_IDENTITY;
  @Unique private boolean portalix$headingChanged;

  @Override
  public Quaternionfc portalix$rotation() {
    return portalix$heading;
  }

  @Override
  public void portalix$rotation(Quaternionfc rotation) {
    if (portalix$heading.equals(rotation)) return;
    portalix$heading = new Quaternionf(rotation);
    portalix$headingChanged = true;
  }

  @Override
  public EntityPortalDataPayload.@Nullable State portalix$portalData(boolean initial) {
    if (initial ? portalix$heading.equals(PORTALIX_IDENTITY) : !portalix$headingChanged) return null;
    if (!initial) portalix$headingChanged = false;
    return new EntityPortalDataPayload.ItemRotation(portalix$heading);
  }
}
