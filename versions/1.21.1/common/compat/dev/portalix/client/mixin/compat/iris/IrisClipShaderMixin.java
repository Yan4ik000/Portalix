package dev.portalix.client.mixin.compat.iris;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portalix.client.compat.iris.IrisPortalShaders;
import java.util.Locale;
import net.irisshaders.iris.pipeline.programs.ShaderCreator;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = ShaderCreator.class, remap = false)
abstract class IrisClipShaderMixin {
  private static final String FACTORY = "Lnet/irisshaders/iris/pipeline/programs/ShaderCreator$IrisProgramResourceFactory;"
      + "<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V";

  @ModifyArgs(method = "create", at = @At(value = "INVOKE", target = FACTORY))
  private static void portalix$clip(Args args, @Local(argsOnly = true) String name) {
    portalix$program(args, name, false);
  }

  @ModifyArgs(method = "createFallback", at = @At(value = "INVOKE", target = FACTORY))
  private static void portalix$clipFallback(Args args, @Local(argsOnly = true) String name) {
    portalix$program(args, name, true);
  }

  private static void portalix$program(Args args, String name, boolean fallback) {
    var key = ShaderKey.valueOf(name.toUpperCase(Locale.ROOT));
    var program = IrisPortalShaders.program(
        args.get(1), args.get(2), args.get(3), args.get(4), args.get(5), key, fallback);
    args.set(1, program.vertex());
    args.set(2, program.geometry());
    args.set(4, program.evaluation());
    args.set(5, program.fragment());
  }
}
