package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.mixin.scene.GameRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public final class CameraBobbing {
  private static final CameraRenderState STATE = new CameraRenderState();

  private CameraBobbing() {}

  public static void apply(Minecraft client, PoseStack poses, float partialTick) {
    var avatar = client.player.avatarState();
    STATE.entityRenderState.isPlayer = true;
    STATE.entityRenderState.backwardsInterpolatedWalkDistance =
        avatar.getBackwardsInterpolatedWalkDistance(partialTick);
    STATE.entityRenderState.bob = avatar.getInterpolatedBob(partialTick);
    ((GameRendererAccessor) client.gameRenderer).portalix$bobView(STATE, poses);
  }
}
