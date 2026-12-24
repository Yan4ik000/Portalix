package dev.portalix.portal;

import static dev.portalix.portal.PortalViewTransition.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PortalViewTransitionTest {
  @Test void retainsTheDepartureForThirtyTicksIncludingAnEarlyReturn() {
    assertEquals(30, LOAD_DELAY_TICKS);
    for (int main = 4; main <= 32; main++) {
      for (int preview = 4; preview <= main; preview++) {
        double previous = main;
        for (int t = 0; t <= 420; t++) {
          double radius = retainedRadius(main, t, preview, main);
          assertTrue(radius >= preview && radius <= previous);
          if (t <= 30 || preview == main) assertEquals(main, radius);
          if (t == 31 && main > preview) assertTrue(radius < main);
          if (t == 42) {
            for (int back = 0; back <= 30; back++)
              assertEquals(radius, retainedRadius(radius, back, preview, main), 1e-10);
          }
          previous = radius;
        }
        assertEquals(preview, previous);
      }
    }
  }

  @Test void loadRampStartsAtThePreviewAndDoesNotOvershoot() {
    for (int main = 4; main <= 32; main++) {
      for (int preview = 4; preview <= main; preview++) {
        int previous = preview;
        for (int tick = -5; tick < 50; tick++) {
          int next = loadingRadius(tick, preview, main);
          if (tick <= 0) assertEquals(preview, next);
          if (tick >= 23) assertEquals(main, next);
          assertTrue(next >= previous && next - previous <= 2);
          previous = next;
        }
      }
    }
  }
}
