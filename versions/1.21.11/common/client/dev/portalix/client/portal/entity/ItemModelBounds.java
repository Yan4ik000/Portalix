package dev.portalix.client.portal.entity;

import com.google.common.base.Suppliers;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3fc;

public final class ItemModelBounds extends ItemStackRenderState {
  private final List<Object> identity = new ArrayList<>();
  private final Map<ItemDisplayContext, Map<List<Object>, AABB>> bounds =
      new EnumMap<>(ItemDisplayContext.class);

  // Repeated corners have no effect on the transformed min/max. Keep the original
  // positions so a layer can be rotated before its bounds are taken.
  public static <Q> Supplier<Vector3fc[]> extents(
      List<Q> quads, BiFunction<Q, Integer, Vector3fc> position) {
    return Suppliers.memoize(() -> {
      var vertices = new Vector3fc[4 * quads.size()];
      for (int i = 0; i < quads.size(); i++) {
        var quad = quads.get(i);
        for (int v = 0; v < 4; v++) vertices[i * 4 + v] = position.apply(quad, v);
      }
      return vertices;
    });
  }

  @Override
  public void clear() {
    super.clear();
    identity.clear();
  }

  @Override
  public void appendModelIdentityElement(Object element) {
    identity.add(element);
  }

  AABB bounds(ItemDisplayContext context) {
    if (isAnimated() || identity.isEmpty()) return getModelBoundingBox();
    var models = bounds.get(context);
    if (models == null) {
      models = new HashMap<>();
      bounds.put(context, models);
    }
    var cached = models.get(identity);
    if (cached != null) return cached;
    var result = getModelBoundingBox();
    models.put(new ArrayList<>(identity), result);
    return result;
  }

  void reload() {
    clear();
    bounds.clear();
  }
}
