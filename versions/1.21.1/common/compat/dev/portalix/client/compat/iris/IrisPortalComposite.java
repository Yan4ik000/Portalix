package dev.portalix.client.compat.iris;

import dev.portalix.client.compat.ShaderBackend.PortalDepthTextures;
import dev.portalix.client.mixin.compat.iris.IrisRenderingPipelineAccessor;
import dev.portalix.compat.java.ScopedValue;
import java.util.ArrayList;
import java.util.List;
import net.irisshaders.iris.Iris;

public final class IrisPortalComposite {
  private static final ScopedValue<Frame> renderFrame = ScopedValue.newInstance();

  private IrisPortalComposite() {}

  private static final class Frame {
    final List<Runnable> surfaces = new ArrayList<>();
    boolean composited;
  }

  public static void renderLevel(Runnable render) {
    ScopedValue.where(renderFrame, new Frame()).run(render);
  }

  public static PortalDepthTextures portalDepthTextures() {
    var pipeline = (IrisRenderingPipelineAccessor) Iris.getPipelineManager().getPipelineNullable();
    var targets = pipeline.portalix$targets();
    return new PortalDepthTextures(
        targets.getDepthTextureNoHand().getTextureId(),
        targets.getDepthTextureNoTranslucents().getTextureId());
  }

  public static void submit(Runnable draw) {
    var frame = renderFrame.orElse(null);
    if (frame != null && !frame.composited && IrisShaders.active()) frame.surfaces.add(draw);
    else draw.run();
  }

  public static void finish() {
    var frame = renderFrame.orElse(null);
    if (frame == null) return;
    frame.composited = true;
    frame.surfaces.forEach(Runnable::run);
  }
}
