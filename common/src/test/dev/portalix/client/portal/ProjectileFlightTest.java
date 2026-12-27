package dev.portalix.client.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class ProjectileFlightTest {
  private static final Vec3 EXIT = new Vec3(30.5, 81, -3.92);
  private static final Vec3 VELOCITY = new Vec3(0, -.2, .52);
  private final ProjectileFlight flight = new ProjectileFlight();

  @Test void delayedBundleConsumesOnlyStepsAlreadyFlown() {
    flight.record(8, EXIT, VELOCITY);
    flight.record(9, EXIT.add(VELOCITY), VELOCITY.add(0, -.05, -.005));
    assertTrue(flight.confirmed(EXIT.add(0, .0003, 0), VELOCITY));
    assertTrue(flight.matchesMotion(VELOCITY.add(0, -.0001, 0)));
    assertTrue(flight.consume(EXIT.add(0, 0, -.0001)));
    assertFalse(flight.matchesMotion(VELOCITY));
    assertTrue(flight.consume(EXIT.add(VELOCITY)));
    assertFalse(flight.consume(EXIT));
  }

  @Test void bundledUpdatesTakeOneNativeTickEach() {
    var first = EXIT.add(VELOCITY);
    var slower = new Vec3(0, -.248, .515);
    var second = first.add(slower);
    var last = new Vec3(0, -.296, .51);
    flight.record(8, EXIT, VELOCITY);
    assertTrue(flight.confirmed(EXIT, VELOCITY));
    assertTrue(flight.consume(EXIT));
    assertEquals(VELOCITY, flight.advance(EXIT, slower, first));
    assertEquals(VELOCITY, flight.advance(EXIT, last, second));
    assertEquals(slower, flight.record(9, first, slower).motion());
    assertEquals(last, flight.record(10, second, last).motion());
    assertNull(flight.record(11, second.add(last), last));
  }

  @Test void impactCanShortenTheLastStep() {
    var hit = EXIT.add(VELOCITY.scale(.87)).add(0, .0001, 0);
    flight.record(8, EXIT, VELOCITY);
    assertEquals(VELOCITY, flight.advance(EXIT, Vec3.ZERO, hit));
    var impact = flight.record(9, EXIT.add(VELOCITY), VELOCITY);
    assertEquals(hit, impact.position());
    assertEquals(Vec3.ZERO, impact.motion());
  }

  @Test void onlyAnEmbeddedProjectileCanStopOffTheFlightLine() {
    var embedded = EXIT.add(VELOCITY.scale(.85)).add(0, .015, 0);
    flight.record(8, EXIT, VELOCITY);
    assertNull(flight.advance(EXIT, VELOCITY.scale(.99), embedded));
    assertEquals(VELOCITY, flight.advance(EXIT, Vec3.ZERO, embedded));
    assertEquals(Vec3.ZERO, flight.record(9, embedded, Vec3.ZERO).motion());
  }

  @Test void correctionsOutsideTheNextSegmentPassThrough() {
    flight.record(8, EXIT, VELOCITY);
    assertNull(flight.advance(EXIT, Vec3.ZERO, EXIT.add(VELOCITY.scale(.7)).add(.1, 0, 0)));
    assertNull(flight.advance(EXIT, Vec3.ZERO, EXIT.subtract(VELOCITY)));
    assertNull(flight.advance(EXIT, Vec3.ZERO, EXIT.add(VELOCITY.scale(1.1))));
    assertNull(flight.advance(EXIT, Vec3.ZERO, EXIT));
    assertNull(flight.record(9, EXIT, Vec3.ZERO));
  }

  @Test void positionWithoutNewVelocityKeepsNativeDrag() {
    flight.record(8, EXIT, VELOCITY);
    var target = EXIT.add(VELOCITY);
    assertEquals(VELOCITY, flight.advance(EXIT, VELOCITY, target));
    assertNull(flight.record(9, target, VELOCITY.scale(.99)));
  }

  @Test void changedVelocityAtTheSamePointIsACorrection() {
    flight.record(8, EXIT, VELOCITY);
    assertFalse(flight.confirmed(EXIT, Vec3.ZERO));
    assertFalse(flight.consume(EXIT));
  }

  @Test void correctionInvalidatesLaterPredictedSteps() {
    flight.record(8, EXIT, VELOCITY);
    flight.record(9, EXIT.add(VELOCITY), VELOCITY);
    assertFalse(flight.consume(EXIT.add(.1, 0, 0)));
    assertFalse(flight.consume(EXIT.add(VELOCITY)));
  }

  @Test void stationaryProjectileDoesNotRetainOldFlight() {
    flight.record(8, EXIT, VELOCITY);
    flight.record(9, EXIT.add(VELOCITY), Vec3.ZERO);
    flight.record(100, EXIT.add(VELOCITY), Vec3.ZERO);
    assertFalse(flight.matchesMotion(VELOCITY));
    assertFalse(flight.consume(EXIT));
  }
}
