package dev.portalix.client.carry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class DoubleChestMesh {
  private record Vertex(Vector3f position, Vector3f normal, float u, float v) {}
  private record Half(Vertex[] bottom, Vertex[] lid) {}

  private final Half left;
  private final Half right;

  DoubleChestMesh(EntityRendererProvider.Context context) {
    left = bake(context.bakeLayer(ModelLayers.DOUBLE_CHEST_LEFT), 0);
    right = bake(context.bakeLayer(ModelLayers.DOUBLE_CHEST_RIGHT), -1);
  }

  private static Half bake(ModelPart half, int offset) {
    // The closed halves meet at local x=0 and x=1. Use one pivot before projecting
    // either half so both edges have identical coordinates even during a turn.
    var stack = new PoseStack();
    stack.translate(offset, 0, -.5);
    var bottom = new Builder();
    half.getChild("bottom").render(stack, bottom, 0, OverlayTexture.NO_OVERLAY);
    var lid = new Builder();
    half.getChild("lid").render(stack, lid, 0, OverlayTexture.NO_OVERLAY);
    half.getChild("lock").render(stack, lid, 0, OverlayTexture.NO_OVERLAY);
    return new Half(bottom.vertices.toArray(Vertex[]::new), lid.vertices.toArray(Vertex[]::new));
  }

  void draw(int part, PoseStack.Pose pose, VertexConsumer out, int light, float openness) {
    var half = part == 0 ? left : right;
    draw(half.bottom, pose, out, light);
    if (openness > 0) {
      // Both vanilla lid and lock pivot at (0, 9, 1) before centering the chest.
      float closed = 1 - openness;
      var rotation = new Quaternionf().rotationX((1 - closed * closed * closed) * -(float) (Math.PI / 2));
      pose = pose.copy();
      pose.pose().rotateAround(rotation, 0, 9 / 16F, -7 / 16F);
      pose.normal().rotate(rotation);
    }
    draw(half.lid, pose, out, light);
  }

  private static void draw(Vertex[] vertices, PoseStack.Pose pose, VertexConsumer out, int light) {
    for (var v : vertices) {
      // On 1.21.11 through 26.2 setColor(int) returns the unwrapped atlas buffer.
      out.addVertex(pose, v.position).setColor(-1);
      out.setUv(v.u, v.v).setOverlay(OverlayTexture.NO_OVERLAY)
          .setLight(light).setNormal(pose, v.normal.x, v.normal.y, v.normal.z);
    }
  }

  // ModelPart can emit the vanilla quads even on versions with private cube data.
  private static final class Builder implements VertexConsumer {
    private final ArrayList<Vertex> vertices = new ArrayList<>();
    private Vector3f position;
    private float u, v;

    @Override public VertexConsumer addVertex(float x, float y, float z) {
      position = new Vector3f(x, y, z);
      return this;
    }

    @Override public VertexConsumer setUv(float u, float v) {
      this.u = u;
      this.v = v;
      return this;
    }

    @Override public VertexConsumer setNormal(float x, float y, float z) {
      vertices.add(new Vertex(position, new Vector3f(x, y, z), u, v));
      int size = vertices.size();
      if (size % 4 == 0) {
        // Keep samples on the join inside each face's opaque texels.
        for (int i = size - 4; i < size - 2; i++) {
          var a = vertices.get(i);
          var b = vertices.get(i + 2);
          float du = (b.u - a.u) / 1024;
          float dv = (b.v - a.v) / 1024;
          vertices.set(i, new Vertex(a.position, a.normal, a.u + du, a.v + dv));
          vertices.set(i + 2, new Vertex(b.position, b.normal, b.u - du, b.v - dv));
        }
      }
      return this;
    }

    @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer setColor(int color) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
    public VertexConsumer setUv3(float u, float v) { return this; }
    public VertexConsumer setLineWidth(float width) { return this; }
  }
}
