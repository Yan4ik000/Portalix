[Русский](../ru/testing.md) | **English**

# Testing

Portalix has two types of tests: fast JUnit unit tests and GameTest scenes that launch a Minecraft client, record screenshots and video with audio, and verify behavior in game.

## 1. Unit Tests (`common/src/test`)

Logic and contract checks that run without starting Minecraft: coordinate math, momentum, portal placement, chunk and preview queues, carry prediction, gun animations, networking, sound, and archive contents.

Run on both loaders:

```sh
./gradlew test -PmcVersion=26.3
```

Run on a single loader:

```sh
./gradlew :fabric:test -PmcVersion=26.3
./gradlew :neoforge:test -PmcVersion=26.3
```

You can also pass `-Pseed=...` (default `381254`), exposed as `portalix.seed`. Tests also receive `portalix.mc`.

## 2. GameTest (`common/src/gameTest` and `run_game_tests.py`)

Unit tests alone are not enough to verify rendering, camera behavior, world physics, network latency, or Sodium/Iris/Vulkan compatibility.

Scenes under `common/src/gameTest` are grouped by area:
- `gun/` - gun model, animations, beams, effects, water, jukebox.
- `movement/` - traversal, camera, F5, momentum, view distance, benchmark.
- `world/` - carrying and throwing, projectiles, interactions, rails, delayed sync, portal support.

Regular builds **exclude game test code**. The `-PgameTestLoader` property enables it for the selected client and disables packaging that client as a JAR.

### Dedicated Paper server

Local tests require Java 25. After accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA), save `eula=true` in `paper/build/<version>/eula.txt` for each version you test.

```sh
python run_game_tests.py --server paper --version 1.21.1 --loader fabric neoforge
python run_game_tests.py --server paper --version 26.3 --loader fabric --server-distance 32 --renderer sodium --backend vulkan --oit off
```

The script builds the server JAR, starts Horizon and Paper in `paper/build/<version>/play/server`, and connects one client at a time. The server listens only on `127.0.0.1` and uses a temporary world for each run.

The test server grants the player operator permissions and changes game modes to trigger command tree updates. The `connection` scene checks gun delivery, block carrying, firing, snowball traversal, and player traversal through nearby and distant portals. Finally, the client selects the PotatOS upgrade in the recipe book. The server must fill the crafting grid and show the upgraded gun with its original ID in the result slot.

The client requests 32 chunks. With `--server-distance 12` (the default), the exit lies outside the primary view. With `--server-distance 32`, the views overlap. The client closes both portals as soon as the reset cooldown expires. Check the columns dropped near the exit (`exitColumnsDropped`), the minimum and maximum server view distances, and the time to load new terrain (`exitLoadedAfterResetMs`). The latter depends on the Paper rate limits in `config/paper-global.yml`.

Logs, screenshots, recordings and results are in `build/<version>/reports/paper/<loader>/<profile>`. Runs with a radius of 32 use `reports/paper-32` instead.

### Running Scenes

Game tests are launched via the Python script in the repository root rather than directly through Gradle:

```sh
python run_game_tests.py --help
```

If no scene names are provided, all standard scenes run except `benchmark`.

Examples:

```sh
# Single scene on the default profile (26.3, fabric, vanilla, opengl)
python run_game_tests.py projectiles

# Model, beam, and shader checks on two gun variants
python run_game_tests.py model beam shader --guns standard neon

# Crossing visibility, shadows, and rain on all Fabric 26.4.1 graphics profiles
python run_game_tests.py traversal shader water --version 26.4.1 --renderer vanilla sodium iris --backend opengl vulkan --oit on off

# Traversal on both loaders with Iris and Vulkan
python run_game_tests.py traversal --version 26.3 --loader fabric neoforge --renderer iris --backend vulkan

# Benchmark (must be run alone)
python run_game_tests.py benchmark --portal-distance 256 --distance 16
```

### Main `run_game_tests.py` Options

| Option | Description |
| --- | --- |
| `TEST...` | Scene names (placed **before** options). If omitted, all scenes except `benchmark` run |
| `--guns` | Gun variants for `model`, `beam`, `shader` (`standard`, `potato`, `orange`, `blue`, `green`, `amethyst`, `neon`, `monochrome`, `copper`, `ice`, `magma`, or `all`). The `potato` option attaches PotatOS to the standard gun. |
| `--version` | One or more Minecraft versions (default `26.3`) |
| `--loader` | `fabric`, `neoforge` (default `fabric`). Only `fabric` is available on `26.4.1` |
| `--renderer` | `vanilla`, `sodium`, `iris` (default `vanilla`). For `iris`, the script downloads Complementary Unbound MEDIUM from Modrinth and verifies its SHA-512 |
| `--backend` | `opengl`, `vulkan` (default `opengl`). Vulkan is available on `26.3` and `26.4.1` with any renderer and on `26.2` without Iris |
| `--oit` | `on` / `off` for Improved Transparency on `26.3` and `26.4.1`. Iris only supports `off` |
| `--distance` | Render distance in chunks (`4..32`, default `12`). Also used for portal views in the benchmark |
| `--portal-distance` | Step along X in chunks for the second half of the benchmark (`64`, `128`, `256`, default `128`) |
| `--mods` | Directory of additional mod JARs for the profile (must be outside the game and report directories) |

Incompatible profile combinations (such as Vulkan on older versions or OIT on with Iris) are skipped automatically.

### Available Scenes

`model`, `animation`, `beam`, `shader`, `traversal`, `body`, `f5`, `carry`, `projectiles`, `camera`, `physics`, `interaction`, `rails`, `audio`, `bump`, `sync`, `support`, `distance`, `water`, and the standalone `benchmark`.

In `traversal`, `crossingTarget.missing` counts frames near the portal plane where either of two areas of the emerald wall disappears. Compare `shadow-lit.png` and `shadow-cast.png` in `shader`. Both floor patches, beside the entrance and beyond the exit, should darken. In `water/rain.mp4`, rain should be visible beyond the exit while the sheltered entrance stays dry.

`benchmark` cannot be combined with other scenes - it runs in its own normal terrain world: five crossings in already-loaded chunks (`loaded.frames.json`), then five in new regions (`performance.frames.json`), without video recording.

### Isolation and Reports

- GameTest uses a separate Gradle cache at `.gradle/game-tests/<version>` so regular builds do not delete classes used by a running client.
- The client working directory is `<loader>/build/<version>/play/game`, locked with `client.lock` to prevent two clients from sharing the same directory.
- A `.portalix-run` marker file is created inside `game/` to guard against accidental cleanup of unrelated directories.
- Outputs are written to:
  ```text
  build/<version>/reports/<game-tests|benchmark>/<loader>/<renderer>-<backend>[-oit-<on|off>]/
  ```
- Each profile directory contains `launch.log`, `results.json`, and per-scene folders with screenshots (`.png`), frame timings (`.frames.json`), and video with game audio (`.mp4`, when recorded).

Video recording limitation: capturing the game process with audio via Media Foundation requires **Windows build 20348 or newer**.

Launcher logic itself is tested in `gradle/test_run_game_tests.py`.

## Adding New Checks

Avoid creating a new scene for every fix. Check whether an existing scene already covers the mechanic first: for example, another projectile with the same crossing rules belongs in `ProjectileScene`. Add a new scene only for an independent area of behavior not covered by existing scenes.

When adding or extending a scene:
- Have the scene set up and clean up its own environment.
- Define the failure criteria in advance and avoid depending on arbitrary frame numbers or internal call order.
- Wait for a concrete ready condition with a timeout instead of a fixed delay.
- Stage the scene so the recording clearly shows the initial state, action, and outcome.
