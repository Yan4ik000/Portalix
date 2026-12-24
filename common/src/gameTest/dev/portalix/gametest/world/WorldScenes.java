package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;

public final class WorldScenes {
  private WorldScenes() {}

  public static void run(String name, Course c) {
    try (var arena = new Arena(c, name.equals("carry") || name.equals("bump"))) {
      switch (name) {
        case "carry" -> new CarryScene(arena).run();
        case "projectiles" -> new ProjectileScene(arena).run();
        case "interaction" -> new InteractionScene(arena).run();
        case "bump" -> new PlacementScene(arena).bump();
        case "support" -> new PlacementScene(arena).support();
        default -> throw new IllegalArgumentException("Unknown world test " + name);
      }
    }
  }
}
