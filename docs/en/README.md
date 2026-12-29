[Русский](../ru/README.md) | **English**

# Developer Documentation

I try to keep the code readable through clear names and comments on the non-obvious parts, and this documentation is meant to make navigating the source code easier.

- [Architecture](architecture.md) - modules, packages, per-version layers, and where to start reading.
- [Build and Gradle](build-and-gradle.md) - the custom wrapper, `versions/` and cross-version links, `sourceOrigins`, Sodium/Iris adapters, and JAR signing.
- [Testing](testing.md) - unit tests, GameTest scenes, running `run_game_tests.py`, options, and reports.

For players, see [installation](../../README.md#installation), [Portalix features](features.md), and [mod compatibility](compatibility.md). See [Paper server setup](paper.md) for the Paper version.

## Quick Start

1. Install **JDK 25**. For building or testing older versions (`1.21.1`, `1.21.11`), **JDK 21** is also required.
2. Build a single Minecraft version:
   ```sh
   ./gradlew build -PmcVersion=26.3
   ```
3. Run the unit tests:
   ```sh
   ./gradlew test -PmcVersion=26.3
   ```
4. If you changed rendering, physics, or synchronization, run the matching GameTest scene:
   ```sh
   python run_game_tests.py traversal
   ```

## Keeping Documentation Updated

The documentation lives in the repository alongside the code so that each branch stays aligned with its actual behavior. If you change flags in `run_game_tests.py`, Gradle tasks, or the package layout, update the corresponding files in both `docs/ru/` and `docs/en/`.
