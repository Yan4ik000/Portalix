package dev.portalix.gametest.movement;

import dev.portalix.gametest.Course;

public final class MovementScenes {
  private MovementScenes() {}

  public static void run(String name, Course course) {
    if (!name.equals("benchmark")) {
      course.await("Empty hands for movement", 60, () -> course.readClient(mc ->
          mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty()));
    }
    switch (name) {
      case "traversal" -> Traversal.walk(course);
      case "body" -> Traversal.body(course);
      case "f5" -> CameraMotion.orbit(course);
      case "camera" -> CameraMotion.orientation(course);
      case "physics" -> Momentum.flight(course);
      case "rails" -> Momentum.rails(course);
      case "distance" -> TerrainDistance.transitions(course);
      case "benchmark" -> TerrainDistance.benchmark(course);
      default -> throw new IllegalArgumentException("Unknown movement course " + name);
    }
  }
}
