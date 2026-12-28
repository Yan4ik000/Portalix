"""Run Portalix game tests in an isolated Minecraft client."""

import argparse
from contextlib import contextmanager
import hashlib
from itertools import product
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
TOOLS = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle")) / "portalix-tools"
VERSIONS = sorted(p.name for p in (ROOT / "versions").glob("*") if (p / "gradle.properties").is_file())
PORTAL_VIEWS = ("primary", "secondary", "linked")
TIMINGS = {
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
GAME_TESTS = tuple(name for name in TIMINGS if name != "benchmark")
VARIANTS = ("model", "beam", "shader")
GUNS = ("standard", "potato", "orange", "blue", "green", "amethyst", "neon", "monochrome", "copper", "ice", "magma")
SHADERS = {
    "5.3": ("CVu3AGAd", "77171616e35fe456898a6d140f858de6c2011e7001d3263404e6cd45a356ffeccfacef9182478d6315a1e321642d14bdd5eca3865ecad85b750f5d4f404df055"),
    "5.8.1": ("VMHXIk50", "9098dd9e0c18b80f7aba2839cea33ce9a614d97665bbfcac87ccce6e4771667c41602d99088852cb1642ccab20b2ceff9b98af8f2e795bd0d3b90b7c9cbab914"),
    "5.9.3": ("B1kyfoUZ", "a085d1d8cda67cd17a2b414eeba48bbd809da069f269bab46246235ec8fe714a275013c70d0504527b0987d810deddddba4564332414ab3b3bd7435932ff808c"),
}


def shaders(game, version):
    release = "5.3" if version == "1.21.1" else "5.8.1" if version in ("1.21.11", "26.1.2") else "5.9.3"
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


def run(args, version, loader, renderer, backend, oit):
    play = ROOT / loader / "build" / version / "play"
    with exclusive_client(play):
        return launch(args, version, loader, renderer, backend, oit, play / "game")


def launch(args, version, loader, renderer, backend, oit, game):
    profile = f"{renderer}-{backend}"
    if oit is not None:
        profile += f"-oit-{oit}"
    report = "benchmark" if "benchmark" in args.tests else "game-tests"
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
               f"-PbenchmarkRadius={args.distance}", f"-PportalDistance={args.portal_distance}",
               f":{loader}:runClient"]
    if oit is not None:
        command.append(f"-Poit={oit}")
    if args.mods:
        command.append("-PgameTestMods=" + str(args.mods.resolve()))
    env = dict(os.environ)
    if "JAVA_25_HOME" in env:
        env["JAVA_HOME"] = env["JAVA_25_HOME"]
    print(version, loader, profile, output, flush=True)
    with (output / "launch.log").open("w", encoding="utf8") as log:
        process = subprocess.run(command, cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT)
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
  python run_game_tests.py benchmark --portal-distance 256 --distance 16""")
    parser.add_argument("tests", nargs="*", metavar="TEST", help=", ".join((*GAME_TESTS, "benchmark")))
    parser.add_argument("--guns", nargs="+", choices=(*GUNS, "all"), default=["standard"],
                        help="Variants for model, beam and shader (default standard)")
    parser.add_argument("--version", nargs="+", choices=VERSIONS, default=["26.3"], help="Default 26.3")
    parser.add_argument("--loader", nargs="+", choices=("fabric", "neoforge"), default=["fabric"], help="Default Fabric")
    parser.add_argument("--renderer", nargs="+", choices=("vanilla", "sodium", "iris"), default=["vanilla"],
                        help="Iris includes Sodium and Complementary Unbound MEDIUM")
    parser.add_argument("--backend", nargs="+", choices=("opengl", "vulkan"), default=["opengl"],
                        help="Vulkan is available on 26.2 without Iris and 26.3 with any renderer")
    parser.add_argument("--oit", nargs="+", choices=("on", "off"),
                        help="Improved Transparency on 26.3. Iris shaders only support off. "
                             "Omit to keep the game's default")
    parser.add_argument("--distance", type=int, choices=range(4, 33), metavar="4..32", default=12,
                        help="View distance in chunks, also used for portal views in the benchmark (default 12)")
    parser.add_argument("--portal-distance", type=int, choices=(64, 128, 256), default=128,
                        help="Step along X in chunks for the second half of the benchmark (default 128)")
    parser.add_argument("--mods", type=Path, help="Directory of additional mod JARs for this profile")
    args = parser.parse_args(argv)
    args.tests = args.tests or list(GAME_TESTS)
    if set(args.tests) - {*GAME_TESTS, "benchmark"} or len(args.tests) != len(set(args.tests)):
        parser.error("Choose unique test names shown in --help")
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
        if backend == "vulkan" and not (version == "26.3" or version == "26.2" and renderer != "iris"):
            continue
        if oit is not None and (version != "26.3" or renderer == "iris" and oit == "on"):
            continue
        profiles.append((version, loader, renderer, backend, oit))
    if not profiles:
        if args.oit:
            parser.error("--oit requires 26.3 and --oit on requires vanilla or sodium")
        parser.error("No compatible graphics profile")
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
