package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.client.portal.camera.CameraOrientationAccess;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;

public final class CameraRollProbe {
  private static final float ROLL = 3.5f;
  private static ToDoubleFunction<Camera> readRoll;
  private static boolean enabled;
  private static boolean eventSeen;

  private CameraRollProbe() {}

  public static void register(ToDoubleFunction<Camera> reader) {
    readRoll = reader;
  }

  public static float eventRoll(float original) {
    if (!enabled) return original;
    eventSeen = true;
    return ROLL;
  }

  static void enable(boolean value) {
    if (value) check(readRoll != null, "NeoForge camera-roll probe was not registered");
    enabled = value;
    eventSeen = false;
  }

  static void verify(Camera camera, boolean beforeCrossing, boolean lookingDown) {
    if (!enabled) return;
    check(eventSeen, "NeoForge did not fire ComputeCameraAngles for the active camera");
    float roll = (float) readRoll.applyAsDouble(camera);
    if (beforeCrossing) {
      check(Math.abs(roll - ROLL) < .001f, "Portalix changed NeoForge's camera roll before traversal: " + roll);
      var cameraAccess = (CameraOrientationAccess) camera;
      var eye = camera.position();
      var shifted = eye.add(0, .25, 0);
      try {
        cameraAccess.portalix$setPosition(shifted);
        check(camera.position().equals(shifted) && readRoll.applyAsDouble(camera) == roll,
            "Moving the camera changed the NeoForge roll or lost the requested position");
      } finally {
        cameraAccess.portalix$setPosition(eye);
      }
      if (lookingDown) check(camera.xRot() > 89, "Camera roll was not exercised at the vertical pole");
    }
    var fromAngles = new Quaternionf().rotationYXZ(
        (float) Math.toRadians(180 - camera.yRot()), (float) Math.toRadians(-camera.xRot()),
        (float) Math.toRadians(-roll));
    check(Math.abs(fromAngles.dot(camera.rotation())) > .99999f,
        "NeoForge's signed camera angles disagree with the rendered view: "
            + camera.yRot() + ", " + camera.xRot() + ", " + roll);
  }
}
