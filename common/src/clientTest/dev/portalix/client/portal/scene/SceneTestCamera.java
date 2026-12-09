package dev.portalix.client.portal.scene;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

final class SceneTestCamera {
  Vec3 pos = Vec3.ZERO;
  final Quaternionf orientation = new Quaternionf();
  final Matrix4f projectionMatrix = new Matrix4f();
  final Matrix4f viewRotationMatrix = new Matrix4f();
}
