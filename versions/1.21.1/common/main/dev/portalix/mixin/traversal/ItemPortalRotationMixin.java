package dev.portalix.mixin.traversal;

import dev.portalix.portal.traversal.PortalItemRotation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemPortalRotationMixin {
  @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
  private void portalix$saveRotation(CompoundTag output, CallbackInfo ci) {
    output.put("PortalRotation", ExtraCodecs.QUATERNIONF
          .encodeStart(NbtOps.INSTANCE, new Quaternionf(((PortalItemRotation.Access) this).portalix$rotation())).getOrThrow());
  }

  @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
  private void portalix$loadRotation(CompoundTag input, CallbackInfo ci) {
    ((PortalItemRotation.Access) this).portalix$rotation(
        ExtraCodecs.QUATERNIONF.parse(NbtOps.INSTANCE, input.getList("PortalRotation", Tag.TAG_FLOAT)).result().orElseGet(Quaternionf::new));
  }
}
