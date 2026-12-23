package dev.portalix.client.compat.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.client.mixin.scene.GameRendererAccessor;
import net.minecraft.client.Minecraft;

public final class CameraBobbing {
  private CameraBobbing() {}

  public static void apply(Minecraft client, PoseStack poses, float partialTick) {
    ((GameRendererAccessor) client.gameRenderer).portalix$bobView(poses, partialTick);
  }
}
