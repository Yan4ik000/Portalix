package dev.portalix.client.mixin.gun;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.gun.render.GunRenderEvents;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class GunLevelRenderMixin {
  @Inject(method = "submitBlockEntities", at = @At("RETURN"))
  private void portalix$submitGunEffects(PoseStack poses, LevelRenderState state, SubmitNodeStorage submits,
      CallbackInfo callback) {
    GunRenderEvents.collect(submits, state);
  }
}
