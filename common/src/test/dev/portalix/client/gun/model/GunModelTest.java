package dev.portalix.client.gun.model;

import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.client.gun.animation.GunAnimationClip;
import dev.portalix.client.gun.animation.GunAnimationSet;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.resource.ModAssetLoader;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class GunModelTest {
  private static final GunModelAsset VIEW = GunModelLoader.load("view");
  private static final GunModelAsset WORLD = GunModelLoader.load("world");

  @Test void eachActionAnimatesTheViewRigWithNormalizedRotations() {
    var clips = new GunAnimationSet(VIEW.clips(), VIEW.animationFps());
    for (var clip : GunAnimationClip.values()) {
      String name = clip.asset();
      var frames = VIEW.clips().get(name);
      assertNotNull(frames, name);
      if (!clip.looping()) {
        assertTrue(clips.duration(name) > 0, name);
        assertTrue(Arrays.stream(frames).anyMatch(f -> !Arrays.equals(f, frames[0])), name);
      }
      for (int i = 0; i < frames.length; i++) {
        var pose = clips.pose(name, (i + .5f) / VIEW.animationFps(), clip.looping());
        assertEquals(VIEW.parents().length * 7, pose.length, name);
        for (int k = 3; k < pose.length; k += 7) {
          float norm = 0;
          for (int j = 0; j < 4; j++) norm += pose[k + j] * pose[k + j];
          assertEquals(1, norm, 1e-5, name);
        }
      }
    }
  }

  @Test void bothRigsHaveUsableMaterialsAndNonSingularTransforms() throws IOException {
    assertTrue(WORLD.world());
    assertFalse(VIEW.world());
    for (var model : List.of(VIEW, WORLD)) {
      for (var pose : GunPose.values()) {
        var transforms = model.presentation().get(pose);
        assertEquals(2, transforms.length);
        for (var transform : transforms) {
          assertTrue(transform.isFinite(), pose.name());
          assertTrue(Math.abs(transform.determinant()) > 0, pose.name());
        }
      }
      String body = model.world() ? "w_portal_gun" : "v_portal_gun";
      assertTrue(model.groups().stream().anyMatch(group -> group.material().equals(body)));
      for (var group : model.groups()) {
        assertTrue(group.vertices().length > 0, group.material());
        var base = textureSize(group.texture());
        if (!body.equals(group.material())) continue;
        for (var variant : PortalGunVariant.values()) {
          if (!variant.skin().isEmpty())
            assertEquals(base, textureSize(group.texture() + variant.skin()), variant.name());
        }
      }
    }
  }

  private static Size textureSize(String texture) throws IOException {
    try (var stream = ModAssetLoader.open("/assets/portalix/textures/model/" + texture + ".png")) {
      var image = ImageIO.read(stream);
      assertNotNull(image, texture);
      return new Size(image.getWidth(), image.getHeight());
    }
  }

  private record Size(int width, int height) {}

  @Test void rigidDrawsTransformAllFourCornersWithTheSameBone() {
    for (var model : List.of(VIEW, WORLD)) {
      for (var group : model.groups()) {
        float[] vertices = group.vertices();
        assertEquals(0, vertices.length % (4 * 14), group.material());
        if (group.bone() < 0) continue;

        for (int i = 0; i < vertices.length; i += 14) {
          for (int j = 8; j < 14; j += 2) {
            if (vertices[i + j + 1] == 0) continue;
            assertEquals(1, vertices[i + j + 1], group.material());
            assertEquals(group.bone(), vertices[i + j], group.material());
          }
        }
      }
    }
  }

  @Test void sharedCornersFollowTheCurrentPoseWithoutMergingSeams() {
    float[] source = {
        1, 2, 3, 1, 0, 0, .1f, .7f, 0, .5f, 1, .5f, 0, 0,
        1, 2, 3, 1, 0, 0, .2f, .4f, 0, .5f, 1, .5f, 0, 0,
        1, 2, 3, 0, 1, 0, .1f, .7f, 0, .5f, 1, .5f, 0, 0,
        1, 2, 3, 1, 0, 0, .1f, .7f, 0, .5f, 1, .5f, 0, 0,
        1, 2, 3, 1, 0, 0, .1f, .7f, 0, .3f, 1, .7f, 0, 0,
        1, 2, 3, 0, 1, 0, .1f, .7f, 0, .5f, 1, .5f, 0, 0
    };
    var mesh = new GunVertexSkinning(source);
    var transforms = new Matrix4f[]{new Matrix4f(), new Matrix4f()};
    float[] expected = new float[6 * 8];
    float[] actual = new float[expected.length];
    for (int pose = 0; pose < 2; pose++) {
      GunVertexSkinning.skin(source, transforms, expected);
      mesh.skin(transforms, actual);
      assertArrayEquals(expected, actual);
      transforms[1].translation(3, -1, 2).rotateZ(1);
    }
  }

  @Test void rigidAndWeightedVerticesPreserveUvAndRotateNormalsWithoutTranslation() {
    float[] vertices = {
        1, 2, 3, 1, 0, 0, .1f, .7f, 0, 0, 1, 1, 0, 0,
        1, 2, 3, 1, 0, 0, .2f, .4f, 0, .5f, 1, .5f, 0, 0
    };
    var transforms = new Matrix4f[]{
        new Matrix4f(), new Matrix4f().translation(3, -1, 2).rotateZ((float) Math.PI / 2)
    };
    var out = new float[16];
    GunVertexSkinning.skin(vertices, transforms, out);
    float half = (float) Math.sqrt(.5);
    // The model basis maps mesh (x, y, z) to (-x, z, y).
    assertArrayEquals(new float[]{
        -1, 5, 0, 0, 0, 1, .1f, .7f,
        -1, 4, 1, -half, 0, half, .2f, .4f
    }, out, 1e-5f);
  }
}
