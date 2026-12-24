package dev.portalix.gametest.movement.mixin;

import dev.portalix.client.portal.scene.PortalViewHorizon;
import dev.portalix.portal.PortalLink;
import dev.portalix.gametest.movement.HorizonTrace;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PortalViewHorizon.class, remap = false)
abstract class HorizonSamples {
  @Shadow private static double frameTick;
  @Shadow static double fogRadius(PortalLink view, int limit) { throw new AssertionError(); }

  @Inject(method = "bodyCrossed", at = @At("RETURN"))
  private static void crossing(PortalLink link, long tick, CallbackInfo ci) {
    HorizonTrace.crossing(link, tick);
  }

  @Inject(method = "beginFrame", at = @At("RETURN"))
  private static void horizon(DeltaTracker delta, CallbackInfo ci) {
    PortalLink view = HorizonTrace.view();
    if (view == null) return;
    int radius = net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance();
    HorizonTrace.frame(frameTick, fogRadius(null, radius), fogRadius(view, radius));
  }
}
