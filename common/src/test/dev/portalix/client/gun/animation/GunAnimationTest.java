package dev.portalix.client.gun.animation;

import static dev.portalix.client.gun.animation.GunAnimationClip.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

class GunAnimationTest {
  private static final float[] REST = {0, 0, 0, 0, 0, 0, 1};
  private static final float[] RECOIL = {0, 1, 2, 0, 0, 1, 0};
  private static final float EPS = 1e-5f;
  private static final GunAnimationSet CLIPS = new GunAnimationSet(Map.of(
      FIRE.asset(), new float[][]{REST, RECOIL, REST},
      IDLE.asset(), new float[][]{REST},
      DRAW.asset(), new float[][]{RECOIL, REST}), 4);

  @Test void loopWrapsAtTheLastFrameWhileOneShotClamps() {
    assertEquals(.25f, CLIPS.duration(DRAW.asset()));
    assertArrayEquals(RECOIL, CLIPS.pose(DRAW.asset(), -.25f, false));
    assertArrayEquals(REST, CLIPS.pose(DRAW.asset(), .25f, false));
    assertArrayEquals(REST, CLIPS.pose(DRAW.asset(), 9f, false));
    assertArrayEquals(RECOIL, CLIPS.pose(DRAW.asset(), 9f, true));
    assertArrayEquals(REST, CLIPS.pose(IDLE.asset(), 9f, true));
    float half = (float) Math.sqrt(.5);
    assertArrayEquals(new float[]{0, .5f, 1, 0, 0, half, half},
        CLIPS.pose(DRAW.asset(), .125f, false), EPS);
    assertThrows(IllegalArgumentException.class, () -> CLIPS.pose("missing", 0, false));
  }

  @Test void oppositeSignsOfTheSameRotationDoNotSpinTheGun() {
    var inverted = new float[]{0, 1, 2, 0, 0, -1, 0};
    var blended = new float[7];
    GunAnimationSet.blend(RECOIL, inverted, .5f, blended, new Quaternionf(), new Quaternionf());
    assertArrayEquals(RECOIL, blended, EPS);
  }

  @Test void additiveActionIsRelativeToItsReferenceAndPreservesTheOtherBone() {
    float[] base = {1, 2, 3, 1, 0, 0, 0, 5, 6, 7, 0, 0, 0, 1};
    float[] reference = {1, 2, 1, 0, 1, 0, 0, 3, 4, 5, 0, 0, 1, 0};
    float[] action = {2, 0, 5, 0, 0, 1, 0, 3, 4, 5, 0, 0, 1, 0};
    GunAnimationSet.additive(base, reference, action, new Quaternionf(), new Quaternionf());
    assertArrayEquals(new float[]{2, 0, 7, 0, 0, 0, 1, 5, 6, 7, 0, 0, 0, 1}, base, EPS);
  }

  @Test void refiringMidBlendKeepsThePoseAndRestartsTheActionClock() {
    var channel = new GunAnimationChannel(CLIPS, REST, .125f, null);
    channel.play(FIRE, 0);
    float[] before = new float[7], after = new float[7];
    channel.sample(.0625, before);
    assertTrue(before[2] > 0 && before[2] < RECOIL[2]);
    channel.play(FIRE, .0625);
    channel.sample(.0625, after);
    assertArrayEquals(before, after, EPS);
    channel.sample(.3125, after);
    assertArrayEquals(RECOIL, after, EPS);
    channel.finish(.5, null);
    assertEquals(FIRE, channel.clip());
    channel.finish(.5625, null);
    assertNull(channel.clip());
    assertTrue(channel.active(.625));
    assertFalse(channel.active(.6875));
    channel.sample(.6875, after);
    assertArrayEquals(REST, after, EPS);
  }
}
