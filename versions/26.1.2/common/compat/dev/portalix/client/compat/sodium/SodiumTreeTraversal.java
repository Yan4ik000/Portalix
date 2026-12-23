package dev.portalix.client.compat.sodium;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.CoordinateSectionVisitor;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.SectionTree;
import net.caffeinemc.mods.sodium.client.render.chunk.tree.TraversableForest;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;

public final class SodiumTreeTraversal {
  private static final MethodHandle TRAVERSE = traversal();

  private SodiumTreeTraversal() {}

  private static MethodHandle traversal() {
    var lookup = MethodHandles.publicLookup();
    var signature = MethodType.methodType(void.class, CoordinateSectionVisitor.class, Viewport.class, float.class);
    try {
      try {
        return lookup.findVirtual(TraversableForest.class, "traverse", signature);
      } catch (NoSuchMethodException newerSodium) {
        var traverse = lookup.findVirtual(TraversableForest.class, "traverse", signature.appendParameterTypes(boolean.class));
        var options = lookup.findStatic(SodiumClientMod.class, "options", MethodType.methodType(SodiumOptions.class));
        var performance = lookup.findGetter(SodiumOptions.class, "performance", SodiumOptions.PerformanceSettings.class);
        var spherical = lookup.findGetter(SodiumOptions.PerformanceSettings.class, "useSphericalRenderFog", boolean.class);
        return MethodHandles.collectArguments(traverse, 4,
            MethodHandles.filterReturnValue(MethodHandles.filterReturnValue(options, performance), spherical));
      }
    } catch (ReflectiveOperationException e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  public static void visit(SectionTree tree, CoordinateSectionVisitor visitor, Viewport viewport, float distance) {
    try {
      TRAVERSE.invokeExact(tree.tree, visitor, viewport, distance);
    } catch (RuntimeException | Error e) {
      throw e;
    } catch (Throwable e) {
      throw new AssertionError(e);
    }
  }
}
