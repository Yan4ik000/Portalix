package dev.portalix.client.portal.clip;

import dev.portalix.api.PortalEndpoint;
import dev.portalix.client.portal.entity.PortalEntityClipMask;
import dev.portalix.client.portal.scene.PortalSceneFrame;
import dev.portalix.client.portal.scene.PortalSceneManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryStack;

public final class PortalClipping {
  public static final String UNIFORM_NAME = "PortalClip";
  private static final PortalClipPlanes DISABLED = PortalClipPlanes.disabled(Vec3.ZERO);
  private static PortalClipPlanes disabled = DISABLED;
  private static PortalClipPlanes current;
  private static PortalClipPlanes uploaded;
  private static int buffer;
  private static int binding = -1;
  private static PortalEndpoint scenePortal;

  private PortalClipping() {}

  public static void begin(
      Matrix4fc projection, Matrix4fc rotation, Vec3 camera, PortalEndpoint exit) {
    scenePortal = exit;
    disabled = PortalClipPlanes.disabled(camera);
    current = PortalClipPlanes.scene(projection, rotation, camera, exit);
  }

  public static void end() {
    scenePortal = null;
    // The portal's SceneScope is still active here. Terrain vertices in the next pass
    // must use the primary eye's fractional position, including on the last frame of a portal.
    var primary = PortalSceneFrame.primaryState();
    disabled = primary == null ? DISABLED : PortalClipPlanes.disabled(primary.pos);
    current = null;
  }

  public static void prepareFrame(Vec3 camera) {
    disabled = PortalClipPlanes.disabled(camera);
  }

  public static void withEntity(PortalEntityClipMask mask, Runnable render) {
    if (mask == null) {
      render.run();
      return;
    }
    var camera = PortalSceneFrame.currentCameraState();
    var previous = current;
    var projection = PortalSceneManager.surfaceProjection();
    var rotation = new Matrix4f(camera.viewRotationMatrix);
    current = PortalClipPlanes.entity(projection, rotation, camera.pos, scenePortal, mask);
    try {
      render.run();
    } finally {
      current = previous;
    }
  }

  public static boolean active() {
    return current != null;
  }

  public static void without(Runnable render) {
    var previous = current;
    current = null;
    try {
      render.run();
    } finally {
      current = previous;
    }
  }

  // Cache on the linked program object, never on a GL name that can be reused after reload.
  public static boolean configure(int program) {
    int index = GL31.glGetUniformBlockIndex(program, UNIFORM_NAME);
    if (index == GL31.GL_INVALID_INDEX)
      index = GL31.glGetUniformBlockIndex(program, "iris_" + UNIFORM_NAME);
    if (index == GL31.GL_INVALID_INDEX) return false;
    if (binding < 0) binding = GL11.glGetInteger(GL31.GL_MAX_UNIFORM_BUFFER_BINDINGS) - 1;
    // The block-to-slot association belongs to the linked program, unlike the
    // buffer bound at that slot which can change between draws by different mods.
    GL31.glUniformBlockBinding(program, index, binding);
    return true;
  }

  public static void bind() {
    var planes = current == null ? disabled : current;
    if (uploaded == planes && GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, binding) == buffer) return;
    int previous = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
    if (buffer == 0) buffer = GL15.glGenBuffers();
    GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, binding, buffer);
    if (uploaded != planes) {
      try (var stack = MemoryStack.stackPush()) {
        var data = stack.malloc(128);
        planes.write(data);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, data, GL15.GL_STREAM_DRAW);
      }
      uploaded = planes;
    }
    GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previous);
  }

  public static void endFrame() {
    disabled = DISABLED;
  }

  public static void close() {
    end();
    if (buffer != 0) GL15.glDeleteBuffers(buffer);
    buffer = 0;
    binding = -1;
    uploaded = null;
  }
}
