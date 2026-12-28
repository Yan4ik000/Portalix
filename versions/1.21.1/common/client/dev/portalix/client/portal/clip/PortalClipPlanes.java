package dev.portalix.client.portal.clip;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import java.nio.ByteBuffer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

record PortalClipPlanes(
    Vector4f scene, Vector4f entity, Vector4f[] edges, float mode, boolean oval, Vec3 camera) {
  private static final Vector4f DISABLED = new Vector4f(0, 0, 0, 1);

  static PortalClipPlanes disabled(Vec3 camera) {
    return new PortalClipPlanes(DISABLED, DISABLED, disabledEdges(), 0, false, camera);
  }

  static PortalClipPlanes scene(Matrix4fc projection, Matrix4fc rotation, Vec3 camera, PortalEndpoint exit) {
    return new PortalClipPlanes(plane(projection, rotation, camera, exit), DISABLED,
        disabledEdges(), 0, false, camera);
  }

  static PortalClipPlanes entity(
      Matrix4f projection, Matrix4f rotation, Vec3 camera, PortalEndpoint scenePortal, PortalEntityClipMask mask) {
    boolean shadowPass = IrisShaders.shadowPass();
    if (shadowPass) {
      IrisShaders.applyShadowMatrices(projection, rotation);
    } else if (mask.shadow()) {
      // Match the model-view scale applied by RenderStateShard.VIEW_OFFSET_Z_LAYERING.
      rotation.scale(0.99975586F);
    }
    var portal = mask.portal();
    var transform = planeTransform(projection, rotation, shadowPass);
    var local = mask.aperture();
    var edges = new Vector4f[local.length];
    for (int i = 0; i < edges.length; i++)
      edges[i] = aperturePlane(transform, camera, portal, local[i]);
    return new PortalClipPlanes(
        scenePortal == null || shadowPass ? DISABLED
            : plane(transform, camera, scenePortal, portal.equals(scenePortal) ? mask.bias() : 0),
        plane(transform, camera, portal, mask.bias()),
        edges, mask.replica() ? 1 : -1, mask.oval(), camera);
  }

  static Vector4f plane(
      Matrix4fc projection, Matrix4fc rotation, Vec3 camera, PortalEndpoint exit) {
    return plane(projection, rotation, camera, exit, 0);
  }

  static Vector4f plane(
      Matrix4fc projection, Matrix4fc rotation, Vec3 camera, PortalEndpoint exit, float bias) {
    return plane(
        planeTransform(projection, rotation, IrisShaders.shadowPass()), camera, exit, bias);
  }

  private static Vector4f plane(Matrix4fc transform, Vec3 camera, PortalEndpoint exit, float bias) {
    return transform.transform(
        new Vector4f(
            exit.normal().toVector3f(),
            (float) (camera.subtract(exit.center()).dot(exit.normal()) - bias)),
        new Vector4f());
  }

  static Vector4f aperturePlane(
      Matrix4fc transform, Vec3 camera, PortalEndpoint portal, Vector4f local) {
    var normal =
        portal
            .right()
            .scale(local.x)
            .add(portal.up().scale(local.y))
            .add(portal.normal().scale(local.z));
    return transform.transform(
        new Vector4f(
            normal.toVector3f(), (float) (camera.subtract(portal.center()).dot(normal) + local.w)),
        new Vector4f());
  }

  static Matrix4f planeTransform(Matrix4fc projection, Matrix4fc modelView, boolean homogeneous) {
    var transform = new Matrix4f(projection);
    if (!homogeneous) {
      // Perspective clipping uses (clip.x, clip.y, clip.w, 1) to avoid depth precision loss.
      transform.setRow(2, projection.getRow(3, new Vector4f()));
      transform.setRow(3, new Vector4f(0, 0, 0, 1));
    }
    return transform.invert().transpose().mul(new Matrix4f(modelView).invert().transpose());
  }

  private static Vector4f[] disabledEdges() {
    return new Vector4f[] {DISABLED, DISABLED, DISABLED, DISABLED};
  }

  void write(ByteBuffer buffer) {
    var values = buffer.asFloatBuffer();
    put(values, scene);
    put(values, entity);
    for (var edge : edges) put(values, edge);
    values.put(mode).put(oval ? 1 : 0).put(0).put(0);
    values.put((float) (Math.floor(camera.x) - camera.x))
        .put((float) (Math.floor(camera.y) - camera.y))
        .put((float) (Math.floor(camera.z) - camera.z)).put(0);
  }

  private static void put(java.nio.FloatBuffer buffer, Vector4f vector) {
    buffer.put(vector.x).put(vector.y).put(vector.z).put(vector.w);
  }
}
