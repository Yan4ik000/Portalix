"""Run Portalix game tests in an isolated Minecraft client."""

import argparse
from concurrent.futures import Future, ThreadPoolExecutor
from contextlib import contextmanager, nullcontext
import hashlib
from itertools import product
import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
TOOLS = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle")) / "portalix-tools"
VERSIONS = {
    path.parent.name: dict(line.split("=", 1) for line in path.read_text(encoding="utf8").splitlines()
                           if "=" in line and not line.startswith("#"))
    for path in sorted((ROOT / "versions").glob("*/gradle.properties"))
}
PORTAL_VIEWS = ("primary", "secondary", "linked")
TIMINGS = {
    "connection": (),
    "model": (),
    "animation": ("walk", "actions"),
    "beam": ("beam", "day-beam"),
    "shader": (*PORTAL_VIEWS, "refraction"),
    "traversal": ("diagonal", "glass", "entities", "nested", "occluded"),
    "body": ("body",),
    "f5": ("front-orbit",),
    "carry": ("block-opening", "inside-corner", "outside-corner", "block-carry", "block-portal", "block-passages",
              "grab-drop-throw", "carry-offset", "carry-straight"),
    "projectiles": ("snowball", "arrow", "experience_bottle", "egg", "ender_pearl", "splash_potion", "trident", "wind_charge"),
    "camera": (*(f"{face}-{turn}" for turn in range(4) for face in ("floor", "ceiling")), "floor-roll"),
    "physics": ("minimum-impulse", "fall-damage", "free-fall-6", "free-fall-3", "elytra", "ceiling-impact"),
    "interaction": ("chest", "blocks", "melee", "pickup"),
    "rails": ("powered-rails",),
    "audio": ("visible", "off-axis", "nearby"),
    "bump": (),
    "sync": ("delay-500/carry/rollback",),
    "support": ("support",),
    "distance": (*(f"distance-{pair}-{phase}" for pair in ("8-4", "10-6") for phase in ("early", "during", "complete")),
                 "distance-6-6-complete"),
    "water": ("immersion", "rain"),
    "benchmark": ("loaded", "performance"),
}
BEAM_SHOTS = ("primary", "secondary", "day-primary", "day-secondary")
PHOTOS = {
    "connection": ("first-person", "held", "restored", "linked", "exit", "remote", "remote-exit"),
    "audio": ("direction",),
    "model": ("hotbar", "first-person", *(f"dropped-{i}" for i in range(1, 6))),
    "beam": tuple(f"{shot}-{part}" for shot in BEAM_SHOTS for part in ("beam", "impact", "indicator")),
    "shader": ("refraction-background", "shadow-lit", "shadow-cast",
               *(f"{view}-{part}" for view in PORTAL_VIEWS for part in ("combined", "surface", "particles"))),
    "traversal": ("glass-before", "glass-after", "entities-before", "entities-after",
                  "nested-open", "nested-wall", "nested-revealed", "nested-updated",
                  "occluded-before", "occluded-lowest-visibility"),
    "f5": ("orbit-remote", "orbit-landing"),
    "bump": tuple(f"{test}-{step}" for test in ("center", "upper-right", "lower-left", "obstacle", "edge")
                  for step in ("before", "after")),
    "support": ("support-background", "support-open", "after-closure"),
    "water": ("warning", "ready", "rain-clear", "rain-shower"),
    "benchmark": (*(f"loaded-{i}" for i in range(5)), *(f"station-{i}" for i in range(6))),
}
PAPER_TESTS = ("connection",)
GAME_TESTS = tuple(name for name in TIMINGS if name != "benchmark" and name not in PAPER_TESTS)
VARIANTS = ("model", "beam", "shader")
GUNS = ("standard", "potato", "orange", "blue", "green", "amethyst", "neon", "monochrome", "copper", "ice", "magma")
SHADERS = {
    "5.3": ("CVu3AGAd", "77171616e35fe456898a6d140f858de6c2011e7001d3263404e6cd45a356ffeccfacef9182478d6315a1e321642d14bdd5eca3865ecad85b750f5d4f404df055"),
    "5.8.1": ("VMHXIk50", "9098dd9e0c18b80f7aba2839cea33ce9a614d97665bbfcac87ccce6e4771667c41602d99088852cb1642ccab20b2ceff9b98af8f2e795bd0d3b90b7c9cbab914"),
    "5.9.3": ("B1kyfoUZ", "a085d1d8cda67cd17a2b414eeba48bbd809da069f269bab46246235ec8fe714a275013c70d0504527b0987d810deddddba4564332414ab3b3bd7435932ff808c"),
    "5.10.1": ("6R8q1g3h", "a4dd92aad49c96db70c12e5958febb45aea39db9d05705b9e7cab564c3e24c7b41ed39ce900a955747f2505728198b996320117429a26854781ec47264dbad02"),
}


def shaders(game, version):
    release = {"1.21.1": "5.3", "1.21.11": "5.8.1", "26.1.2": "5.8.1",
               "26.2": "5.9.3", "26.3": "5.9.3"}.get(version, "5.10.1")
    TOOLS.mkdir(parents=True, exist_ok=True)
    version_id, digest = SHADERS[release]
    artifact = TOOLS / f"ComplementaryUnbound_r{release}.zip"
    if not artifact.exists():
        url = f"https://cdn.modrinth.com/data/R6NEzAwj/versions/{version_id}/{artifact.name}"
        with urllib.request.urlopen(url, timeout=80) as response:
            artifact.write_bytes(response.read())
    if hashlib.sha512(artifact.read_bytes()).hexdigest() != digest:
        artifact.unlink()
        raise ValueError("Unexpected Complementary Unbound checksum")
    packs = game / "shaderpacks"
    packs.mkdir()
    shutil.copyfile(artifact, packs / artifact.name)
    with zipfile.ZipFile(artifact) as archive:
        lines = archive.read("shaders/shaders.properties").decode("utf8").splitlines()
    profile, = (line.split("=", 1)[1].split() for line in lines if line.strip().startswith("profile.MEDIUM "))
    (packs / (artifact.name + ".txt")).write_text("\n".join(profile) + "\n", encoding="utf8")
    (game / "config" / "iris.properties").write_text(
        f"enableShaders=true\nshaderPack={artifact.name}\nenableUpdateMessage=false\n", encoding="utf8")


@contextmanager
def exclusive_client(folder):
    # Render profiles of the same loader and version share the same game directory.
    folder.mkdir(parents=True, exist_ok=True)
    with (folder / "client.lock").open("a+b") as lock:
        try:
            if os.name == "nt":
                import msvcrt
                msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
            else:
                import fcntl
                fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError as error:
            raise RuntimeError(f"Client already running in {folder}") from error
        yield


def ensure_output_dir(directory):
    # Only touch dedicated, generated directories below the current project's build roots.
    path = directory.resolve()
    if path != directory or not path.is_relative_to(ROOT) or path.name in ("build", "play"):
        raise ValueError(f"Unexpected output directory {directory}")
    if path.exists():
        if any(path.iterdir()) and not (path / ".portalix-run").is_file():
            raise ValueError(f"Not a Portalix output directory: {directory}")
    else:
        path.mkdir(parents=True)
    (path / ".portalix-run").touch()


def reset_output_dir(directory):
    ensure_output_dir(directory)
    shutil.rmtree(directory)
    directory.mkdir(parents=True)
    (directory / ".portalix-run").touch()


def scene_output_dir(output, scene, gun):
    return output / scene / gun if scene in VARIANTS else output / scene


def reset_scene_outputs(output, expected):
    ensure_output_dir(output)
    for scene, gun in expected:
        target = scene_output_dir(output, scene, gun)
        if target.exists():
            shutil.rmtree(target)
    path = output / "results.json"
    if path.exists():
        expected_set = set(expected)
        existing = json.loads(path.read_text(encoding="utf8"))
        kept = [entry for entry in existing if (entry["scene"], entry["gun"]) not in expected_set]
        path.write_text(json.dumps(kept, indent=2), encoding="utf8")


def prepare(game, version, loader, renderer, backend, oit, distance, benchmark):
    reset_output_dir(game)
    (game / "config").mkdir()
    if loader == "neoforge" and version == "26.2" and backend == "vulkan":
        # FML creates an OpenGL loading window before Minecraft can request GLFW_NO_API.
        (game / "config" / "fml.toml").write_text("earlyWindowControl = false\n", encoding="utf8")
    if loader == "neoforge" and renderer in ("sodium", "iris"):
        config = game / "config" / "neoforge-client.toml"
        if version == "1.21.11":
            # Match production. Sodium and Iris cast the device and textures to OpenGL types,
            # which NeoForge's development validation layer wraps on this version.
            config.write_text("enableB3DValidationLayer = false\n", encoding="utf8")
        elif version == "26.2":
            # Sodium's deprecated logoFile opens a modal before the title screen.
            # Keep warnings in the launch log without blocking the unattended client.
            config.write_text("showLoadWarnings = false\n", encoding="utf8")
    if renderer == "iris":
        shaders(game, version)
    settings = {
        "lang": "en_us", "onboardAccessibility": "false", "fullscreen": "false",
        "overrideWidth": 1824, "overrideHeight": 1026, "guiScale": 3,
        "pauseOnLostFocus": "false", "tutorialStep": "none", "joinedFirstServer": "true",
        "showAutosaveIndicator": "false", "soundCategory_music": 0.0, "soundCategory_master": 0.2,
        "renderDistance": distance, "simulationDistance": 6, "enableVsync": "false",
        "maxFps": 260 if benchmark else 120, "inactivityFpsLimit": '"minimized"',
        "autoJump": "false", "skipMultiplayerWarning": "true",
    }
    if oit is not None:
        # The graphicsMode migration and the default Fancy preset both overwrite improvedTransparency.
        settings["version"] = 4651
        settings["graphicsPreset"] = '"custom"'
        settings["improvedTransparency"] = "true" if oit == "on" else "false"
    (game / "options.txt").write_text("".join(f"{k}:{v}\n" for k, v in settings.items()), encoding="utf8")


def record_video(test):
    return bool(TIMINGS[test]) and test != "benchmark"


def verify_output(directory, scene, metrics=None):
    if scene == "sync":
        for latency in (250, 500):
            for name in ("traversal", "carry"):
                verify_output(directory / f"delay-{latency}" / name, name)
    required = [name + ".png" for name in PHOTOS.get(scene, ())]
    if scene == "beam" and metrics:
        for shot in BEAM_SHOTS:
            if metrics.get(shot + "ImpactInBeam"):
                required.remove(shot + "-impact.png")
    timings = TIMINGS[scene]
    if scene == "projectiles" and metrics and "ice_ballRender" in metrics:
        timings = (*timings, "ice_ball")
    required.extend(name + ".frames.json" for name in timings)
    if record_video(scene):
        required.extend(name + ".mp4" for name in timings)
    missing = [name for name in required if not (directory / name).is_file() or not (directory / name).stat().st_size]
    if missing:
        raise ValueError("Missing game test output: " + ", ".join(missing))


def paper_console(process, log, ready):
    for line in process.stdout:
        log.write(line)
        log.flush()
        if "Done (" in line and 'For help, type "help"' in line:
            process.stdin.write("minecraft:forceload add 0 -8 440 8\n")
            process.stdin.flush()
            ready.set_result(True)
        if "logged in with entity id" in line:
            process.stdin.write(
                "minecraft:fill -5 63 -2 5 63 8 minecraft:stone\n"
                "minecraft:fill -5 63 1 -2 63 6 minecraft:target\n"
                "minecraft:fill 0 64 -2 1 64 -2 minecraft:stone\n"
                "minecraft:setblock 1 65 -2 minecraft:redstone_lamp\n"
                "minecraft:setblock 0 65 -2 minecraft:redstone_block\n"
                "minecraft:fill -5 64 8 5 68 8 minecraft:quartz_block\n"
                "minecraft:fill -5 64 0 -3 68 0 minecraft:magenta_concrete\n"
                "minecraft:fill 3 64 0 5 68 0 minecraft:lime_concrete\n"
                "minecraft:fill 2 64 3 4 64 6 minecraft:stone_pressure_plate\n"
                "minecraft:fill 432 63 -6 440 63 8 minecraft:stone\n"
                "minecraft:fill 440 64 -6 440 68 8 minecraft:quartz_block\n"
                "minecraft:fill 433 64 -4 433 68 2 minecraft:gold_block\n"
                "minecraft:fill 435 64 1 438 64 5 minecraft:stone_pressure_plate\n"
                "minecraft:teleport @a 0.5 64 0.5 0 0\n"
                "minecraft:op @a\n"
                "minecraft:gamemode survival @a\n"
                "minecraft:gamemode creative @a\n"
                "minecraft:time query gametime\n"
                "minecraft:execute as @a run portalix portals limits\n"
                "minecraft:recipe give @a portalix:potato_portal_gun\n"
                "minecraft:item replace entity @a inventory.0 with portalix:potatos\n"
                "minecraft:item replace entity @a hotbar.1 with minecraft:snowball\n"
                "minecraft:item replace entity @a weapon.mainhand with portalix:portal_gun\n")
            process.stdin.flush()
    if not ready.done():
        ready.set_exception(RuntimeError(f"Paper failed to start, see {log.name}"))


def paper_failures(path):
    # Horizon can keep the mod running even when Paper fails to load its Bukkit plugin.
    with path.open(encoding="utf8") as log:
        for line in log:
            if ("Error executing task on Server" in line or "Could not load plugin 'Portalix.jar'" in line
                    or "Error occurred while enabling Portalix " in line):
                yield line.strip()
                continue
            if not any(name in line for name in ("portalix.mixins.json", "portalix.paper.mixins.json", "mod portalix ")):
                continue
            if "failed" in line.lower() or "Error:" in line or "Exception:" in line:
                yield line.strip()


@contextmanager
def paper_server(version, gradle, env, output, radius=12):
    play = ROOT / "paper" / "build" / version / "play"
    eula = play.parent / "eula.txt"
    if not eula.is_file() or "eula=true" not in eula.read_text(encoding="utf8").splitlines():
        raise RuntimeError(f"Paper requires an accepted Minecraft EULA in {eula}")
    with exclusive_client(play), (output / "server.log").open("w", encoding="utf8") as log:
        build = subprocess.run([*gradle, ":paper:prepareServer"], cwd=ROOT, env=env,
                               stdout=log, stderr=subprocess.STDOUT)
        if build.returncode:
            raise RuntimeError(f"Could not prepare Paper, see {log.name}")
        server = play / "server"
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        # Development clients have no authenticated account. Keep this server local to this machine.
        (server / "server.properties").write_text(
            f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\n"
            "white-list=false\ngamemode=creative\ndifficulty=peaceful\nspawn-protection=0\nlevel-type=minecraft:flat\n"
            'generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:stone","height":4}]}\n'
            "level-seed=2187\ngenerate-structures=false\nmax-players=1\nsimulation-distance=4\n"
            f"view-distance={radius}\n", encoding="utf8")
        java = Path(env["JAVA_HOME"]) / "bin" / "java" if "JAVA_HOME" in env else "java"
        with tempfile.TemporaryDirectory(dir=server) as worlds, ThreadPoolExecutor(max_workers=1) as console:
            command = [java, "-Xmx2G", "-jar", "horizon.jar", "--nogui", "--universe", worlds]
            with subprocess.Popen(command, cwd=server, env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                  stderr=subprocess.STDOUT, text=True, encoding="utf8", errors="replace") as process:
                ready = Future()
                reader = console.submit(paper_console, process, log, ready)
                try:
                    try:
                        ready.result(timeout=300)
                    except TimeoutError as error:
                        raise RuntimeError(f"Paper startup timed out, see {log.name}") from error
                    yield port
                finally:
                    if process.poll() is None:
                        # On startup failure the console can reach EOF before Windows reports process exit.
                        if not ready.done() or ready.exception() is None:
                            process.stdin.write("stop\n")
                            process.stdin.flush()
                        try:
                            process.wait(60)
                        except subprocess.TimeoutExpired:
                            process.kill()
                            process.wait()
                    reader.result()
                if process.returncode:
                    raise RuntimeError(f"Paper exited with code {process.returncode}, see {log.name}")


def run(args, version, loader, renderer, backend, oit):
    play = ROOT / loader / "build" / version / "play"
    with exclusive_client(play):
        return launch(args, version, loader, renderer, backend, oit, play / "game")


def launch(args, version, loader, renderer, backend, oit, game):
    profile = f"{renderer}-{backend}"
    if oit is not None:
        profile += f"-oit-{oit}"
    report = "benchmark" if "benchmark" in args.tests else "game-tests"
    if args.server == "paper":
        report = "paper" if args.server_distance == 12 else f"paper-{args.server_distance}"
    output = ROOT / "build" / version / "reports" / report / loader / profile
    if args.mods and any(args.mods.resolve().is_relative_to(path) for path in (game, output)):
        raise ValueError("Keep --mods outside the generated game and report directories")
    if any(map(record_video, args.tests)) and (os.name != "nt" or sys.getwindowsversion().build < 20348):
        raise RuntimeError("Recording only the game process requires Windows build 20348 or newer")
    expected = [(n, g) for n in args.tests for g in (args.guns if n in VARIANTS else ["standard"])]
    expected_set = set(expected)
    reset_scene_outputs(output, expected)
    prepare(game, version, loader, renderer, backend, oit, args.distance, report == "benchmark")
    # Shared task history lets a regular build delete live client classes as stale outputs.
    cache = ROOT / ".gradle" / "game-tests" / version
    command = [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")), "--console=plain",
               f"--project-cache-dir={cache}",
               f"-PmcVersion={version}", f"-PgameTestLoader={loader}", f"-Prenderer={renderer}",
               f"-Pbackend={backend}", "-PgameTests=" + ",".join(args.tests),
               "-Pguns=" + ",".join(args.guns),
               f"-PbenchmarkRadius={args.distance}", f"-PportalDistance={args.portal_distance}"]
    if oit is not None:
        command.append(f"-Poit={oit}")
    if args.mods:
        command.append("-PgameTestMods=" + str(args.mods.resolve()))
    env = dict(os.environ)
    if "JAVA_25_HOME" in env:
        env["JAVA_HOME"] = env["JAVA_25_HOME"]
    print(version, loader, profile, output, flush=True)
    server = paper_server(version, command, env, output, args.server_distance) if args.server == "paper" else nullcontext()
    with (output / "launch.log").open("w", encoding="utf8") as log, server as port:
        if port is not None:
            command.extend([f"-PpaperPort={port}", f"-PserverRadius={args.server_distance}"])
        process = subprocess.run([*command, f":{loader}:runClient"], cwd=ROOT, env=env,
                                 stdout=log, stderr=subprocess.STDOUT)
    failures = list(paper_failures(output / "server.log")) if args.server == "paper" else []
    for failure in failures:
        print(failure, file=sys.stderr)
    path = output / "results.json"
    if not path.exists():
        print("No report, see", output / "launch.log")
        return False
    results = json.loads(path.read_text(encoding="utf8"))
    current = [r for r in results if (r["scene"], r["gun"]) in expected_set]
    actual = [(r["scene"], r["gun"]) for r in current]
    if actual != expected[:len(actual)]:
        raise ValueError(f"Unexpected test sequence in {path}")
    if not current:
        print("No report for current run, see", output / "launch.log")
        return False
    passed = process.returncode == 0 and actual == expected
    for result in current:
        directory = scene_output_dir(output, result["scene"], result["gun"])
        if result["status"] == "running":
            result["status"] = "failed"
            result["error"] = f"Client exited during the test (Gradle exit code {process.returncode}), see launch.log"
        if failures:
            result["serverErrors"] = failures
            result["status"] = "failed"
        if result["status"] == "passed":
            try:
                verify_output(directory, result["scene"], result.get("metrics"))
            except (OSError, ValueError) as error:
                result["outputError"] = str(error)
                result["status"] = "failed"
        if result["status"] != "passed":
            passed = False
        print(result["scene"], result["gun"], result["status"], flush=True)
    path.write_text(json.dumps(results, indent=2), encoding="utf8")
    return passed


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter,
                                     epilog="""Pass test names before options. With no names, runs all game tests except the benchmark.
MP4 recording with game audio requires Windows build 20348 or newer and Media Foundation.
The benchmark runs five crossings in loaded chunks (loaded.frames.json), then five
in new regions (performance.frames.json), without video. Each profile keeps the latest
report per scene (and gun variant) under build/<version>/reports. Unsupported graphics
combinations are skipped.

  python run_game_tests.py model beam shader --guns standard neon
  python run_game_tests.py shader --renderer vanilla sodium --oit on off
  python run_game_tests.py traversal --version 26.3 --loader fabric neoforge --renderer iris --backend vulkan
  python run_game_tests.py --server paper --version 1.21.1 --loader fabric neoforge
  python run_game_tests.py benchmark --portal-distance 256 --distance 16""")
    parser.add_argument("tests", nargs="*", metavar="TEST", help=", ".join((*GAME_TESTS, "benchmark", *PAPER_TESTS)))
    parser.add_argument("--server", choices=("integrated", "paper"), default="integrated",
                        help="Paper runs the connection scene on a local dedicated server with Horizon")
    parser.add_argument("--guns", nargs="+", choices=(*GUNS, "all"), default=["standard"],
                        help="Variants for model, beam and shader (default standard)")
    parser.add_argument("--version", nargs="+", choices=VERSIONS, default=["26.3"], help="Default 26.3")
    parser.add_argument("--loader", nargs="+", choices=("fabric", "neoforge"), default=["fabric"], help="Default Fabric")
    parser.add_argument("--renderer", nargs="+", choices=("vanilla", "sodium", "iris"), default=["vanilla"],
                        help="Iris includes Sodium and Complementary Unbound MEDIUM")
    parser.add_argument("--backend", nargs="+", choices=("opengl", "vulkan"), default=["opengl"],
                        help="Vulkan is available on 26.2 without Iris and 26.3+ with any renderer")
    parser.add_argument("--oit", nargs="+", choices=("on", "off"),
                        help="Improved Transparency on 26.3+. Iris shaders only support off. "
                             "Omit to keep the game's default")
    parser.add_argument("--server-distance", type=int, choices=(12, 32),
                        help="Paper view distance for a distant (12, default) or overlapping (32) portal view")
    parser.add_argument("--distance", type=int, choices=range(4, 33), metavar="4..32",
                        help="Client view distance in chunks (default 12, fixed at 32 for Paper). "
                             "The benchmark uses this distance for portal views too")
    parser.add_argument("--portal-distance", type=int, choices=(64, 128, 256), default=128,
                        help="Step along X in chunks for the second half of the benchmark (default 128)")
    parser.add_argument("--mods", type=Path, help="Directory of additional mod JARs for this profile")
    args = parser.parse_args(argv)
    if args.server == "paper":
        if args.distance not in (None, 32):
            parser.error("The dedicated firing lane requires --distance 32")
        args.distance = 32
        args.server_distance = args.server_distance or 12
        if any("paper_dev_bundle" not in VERSIONS[version] for version in args.version):
            parser.error("Choose a version with Paper support, e.g. --version 1.21.1")
        if args.guns != ["standard"]:
            parser.error("The Paper test scene requires the standard gun")
        args.tests = args.tests or list(PAPER_TESTS)
        available = PAPER_TESTS
    else:
        if args.server_distance is not None:
            parser.error("--server-distance requires --server paper")
        args.distance = args.distance or 12
        args.tests = args.tests or list(GAME_TESTS)
        available = (*GAME_TESTS, "benchmark")
    if set(args.tests) - set(available) or len(args.tests) != len(set(args.tests)):
        parser.error(f"Choose unique test names for {args.server}: {', '.join(available)}")
    if "benchmark" in args.tests and len(args.tests) != 1:
        parser.error("Run benchmark alone in its own normal terrain world")
    if args.guns == ["all"]:
        args.guns = GUNS
    if "all" in args.guns or len(set(args.guns)) != len(args.guns):
        parser.error("Use unique gun names or 'all' by itself")
    if args.mods and not args.mods.is_dir():
        parser.error("--mods must be a directory")
    profiles = []
    combinations = product(args.version, args.loader, args.renderer, args.backend, args.oit or [None])
    for version, loader, renderer, backend, oit in combinations:
        properties = VERSIONS[version]
        if loader == "neoforge" and "neoforge_version" not in properties:
            continue
        improved_transparency = properties.get("improved_transparency") == "true"
        if backend == "vulkan" and not (improved_transparency or version == "26.2" and renderer != "iris"):
            continue
        if oit is not None and (not improved_transparency or renderer == "iris" and oit == "on"):
            continue
        profiles.append((version, loader, renderer, backend, oit))
    if not profiles:
        parser.error("No compatible loader and graphics profile for the selected Minecraft versions")
    if len(set(profiles)) != len(profiles):
        parser.error("Duplicate client profile")
    success = True
    for profile in profiles:
        try:
            if not run(args, *profile):
                success = False
        except (RuntimeError, OSError, ValueError, KeyError, zipfile.BadZipFile) as error:
            print(*profile, error, file=sys.stderr)
            success = False
    return 0 if success else 1


if __name__ == "__main__":
    sys.exit(main())
