package dev.portalix.client.gun.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** The visible part of a player's arm, from the shoulder to the inside of the gun shell. */
public enum GunArm {
  RIGHT(true, 4), LEFT(false, 4), SLIM_RIGHT(true, 3), SLIM_LEFT(false, 3);

  public interface Pose {
    GunArm portalix$gunArm();
  }

  private final boolean right;
  private final Quad[] skin;
  private final Quad[] sleeve;

  GunArm(boolean right, int width) {
    this.right = right;
    float center = (width / 2F - 1) * (right ? -1 : 1);
    skin = mesh(center, width, 0, right ? 40 : 32, right ? 16 : 48);
    sleeve = mesh(center, width, .25F, right ? 40 : 48, right ? 32 : 48);
  }

  public static GunArm of(boolean right, boolean slim) {
    if (slim) return right ? SLIM_RIGHT : SLIM_LEFT;
    return right ? RIGHT : LEFT;
  }

  public boolean right() {
    return right;
  }

  public void render(ModelPart root, ModelPart arm, ModelPart outer, PoseStack stack,
      VertexConsumer out, int light, int overlay, int color, Runnable drawModel) {
    if (!arm.visible || arm.skipDraw || outer.isEmpty() || (root != null && !root.visible)) {
      drawModel.run();
      return;
    }
    // 3D Skin Layers draws its mesh before vanilla checks skipDraw. Hide just the
    // sleeve so other children of the arm keep their normal transforms.
    boolean sleeveVisible = outer.visible;
    arm.skipDraw = true;
    outer.visible = false;
    try {
      drawModel.run();
    } finally {
      arm.skipDraw = false;
      outer.visible = sleeveVisible;
    }

    stack.pushPose();
    try {
      if (root != null) root.translateAndRotate(stack);
      arm.translateAndRotate(stack);
      draw(skin, stack.last(), out, light, overlay, color);
      if (sleeveVisible && !outer.skipDraw) draw(sleeve, stack.last(), out, light, overlay, color);
    } finally {
      stack.popPose();
    }
  }

  private record Vertex(Vector3f position, float u, float v) {}
  private record Quad(Vertex[] corners, Vector3f normal) {}

  private static void draw(Quad[] mesh, PoseStack.Pose pose, VertexConsumer out,
      int light, int overlay, int color) {
    for (var face : mesh) {
      var n = face.normal;
      for (var vertex : face.corners) {
        out.addVertex(pose, vertex.position).setColor(color);
        out.setUv(vertex.u, vertex.v).setOverlay(overlay).setLight(light).setNormal(pose, n.x, n.y, n.z);
      }
    }
  }

  private static Quad[] mesh(float center, int width, float padding, int u, int v) {
    var faces = new ArrayList<Quad>();
    float x = width / 2F + padding;
    float z = 2 + padding;
    float top = -2 - padding;
    // Vanilla unfolds the four sides west, north, east, south on a 64 by 64 skin.
    faces.add(quad(
        vertex(center + x, top, z, u + 4 + width, v),
        vertex(center - x, top, z, u + 4, v),
        vertex(center - x, top, -z, u + 4, v + 4),
        vertex(center + x, top, -z, u + 4 + width, v + 4)));
    // Keep the exposed arm straight. The shell starts one skin pixel past the shoulder pivot.
    float[] heights = {top, 1, 2, 3, 4};
    for (int side = 0; side < 4; side++) {
      int span = side % 2 == 0 ? 4 : width;
      Vertex[] previous = null;
      for (float y : heights) {
        var row = new Vertex[span + 1];
        float textureY = v + 4 + (y - top) * 12 / (12 + 2 * padding);
        float depth = Math.max(0, y - 1) / 3;
        float blend = depth * depth * (3 - 2 * depth);
        for (int i = 0; i <= span; i++) {
          float t = 2F * i / span - 1;
          float dx = switch (side) {
            case 0 -> -1;
            case 1 -> -t;
            case 2 -> 1;
            default -> t;
          };
          float dz = switch (side) {
            case 0 -> t;
            case 1 -> -1;
            case 2 -> -t;
            default -> 1;
          };
          float radius = 1 + blend * (.8F / (float) Math.sqrt(1 + t * t) - 1);
          row[i] = vertex(center + dx * x * radius, y, dz * z * radius, u + span - i, textureY);
          if (previous != null && i > 0) faces.add(quad(previous[i - 1], previous[i], row[i], row[i - 1]));
        }
        previous = row;
      }
      u += span;
    }
    return faces.toArray(Quad[]::new);
  }

  private static Vertex vertex(float x, float y, float z, float u, float v) {
    return new Vertex(new Vector3f(x, y, z).div(16), u / 64, v / 64);
  }

  private static Quad quad(Vertex a, Vertex b, Vertex c, Vertex d) {
    var normal = new Vector3f(c.position).sub(a.position)
        .cross(new Vector3f(d.position).sub(b.position)).normalize();
    return new Quad(new Vertex[]{a, b, c, d}, normal);
  }
}
