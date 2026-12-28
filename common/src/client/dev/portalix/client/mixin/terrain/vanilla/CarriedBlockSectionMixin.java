package dev.portalix.client.mixin.terrain.vanilla;

import dev.portalix.client.carry.CarriedBlockSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSection.class)
abstract class CarriedBlockSectionMixin implements CarriedBlockSection.Access {
  @Unique private CarriedBlockSection portalix$pending;

  @Override
  public CarriedBlockSection portalix$nextBuild() {
    if (portalix$pending == null) portalix$pending = new CarriedBlockSection();
    return portalix$pending;
  }

  // NeoForge calls the overload with additional section renderers directly.
  @Inject(method = "createCompileTask*", at = @At("RETURN"))
  private void portalix$captured(CallbackInfoReturnable<?> result) {
    if (portalix$pending == null) return;
    portalix$pending.captured((RenderSection) (Object) this);
    portalix$pending = null;
  }
}
