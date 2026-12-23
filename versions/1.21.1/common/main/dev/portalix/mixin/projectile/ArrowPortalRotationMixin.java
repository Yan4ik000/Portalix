package dev.portalix.mixin.projectile;

import dev.portalix.portal.traversal.PortalProjectileRotation;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.joml.Quaternionfc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
abstract class ArrowPortalRotationMixin implements PortalProjectileRotation.Access {
  @Unique private @Nullable Quaternionfc portalix$modelRotation;

  @Override
  public @Nullable Quaternionfc portalix$projectileModelRotation() {
    return portalix$modelRotation;
  }

  @Override
  public void portalix$projectileModelRotation(@Nullable Quaternionfc rotation) {
    portalix$modelRotation = rotation;
  }

  @Inject(method = "addAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V",
      at = @At("TAIL"), require = 1, allow = 1)
  private void portalix$saveModelRotation(CompoundTag output, CallbackInfo callback) {
    if (portalix$modelRotation != null)
      output.put("PortalProjectileModelRotation", PortalProjectileRotation.CODEC
          .encodeStart(NbtOps.INSTANCE, portalix$modelRotation).getOrThrow());
  }

  @Inject(method = "readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V",
      at = @At("TAIL"), require = 1, allow = 1)
  private void portalix$loadModelRotation(CompoundTag input, CallbackInfo callback) {
    portalix$modelRotation = PortalProjectileRotation.CODEC.parse(NbtOps.INSTANCE, input.getList("PortalProjectileModelRotation", Tag.TAG_FLOAT)).result().orElse(null);
  }
}
