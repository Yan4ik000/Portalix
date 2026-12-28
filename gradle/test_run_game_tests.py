"""Regression tests for run_game_tests.py. No Gradle, game or network access required."""

from contextlib import redirect_stderr, redirect_stdout
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import run_game_tests as launcher


class SelectionTest(unittest.TestCase):
    @patch.object(launcher, "run")
    def test_defaults_exclude_benchmark(self, run):
        self.assertEqual(launcher.main([]), 0)
        args, *profile = run.call_args.args
        self.assertEqual(args.tests, list(launcher.GAME_TESTS))
        self.assertEqual(len(args.tests), 19)
        self.assertNotIn("benchmark", args.tests)
        self.assertEqual(profile, ["26.3", "fabric", "vanilla", "opengl", None])

    @patch.object(launcher, "run")
    def test_benchmark_stride_is_independent_of_view_distance(self, run):
        for options, stride in (([], 128), (["--portal-distance", "64"], 64), (["--portal-distance", "256"], 256)):
            self.assertEqual(launcher.main(["benchmark", "--distance", "16", *options]), 0)
            args = run.call_args.args[0]
            self.assertEqual((args.distance, args.portal_distance), (16, stride))

    @patch.object(launcher, "run")
    def test_compatible_matrix_keeps_going_after_failure(self, run):
        run.side_effect = [False, True, True, True, True, True]
        code = launcher.main(["beam", "--guns", "all", "--version", "1.21.1", "26.2", "26.3",
                               "--loader", "fabric", "neoforge", "--renderer", "sodium", "iris",
                               "--backend", "vulkan"])
        self.assertEqual(code, 1)
        self.assertEqual(run.call_count, 6)
        for call in run.call_args_list:
            args, version, loader, renderer, backend, oit = call.args
            self.assertEqual(args.guns, launcher.GUNS)
            self.assertTrue(version == "26.3" or version == "26.2" and renderer == "sodium")
            self.assertEqual(backend, "vulkan")
            self.assertIsNone(oit)

    @patch.object(launcher, "run")
    def test_oit_modes_cross_renderers_and_backends_on_26_3(self, run):
        self.assertEqual(launcher.main(["shader", "--version", "26.2", "26.3", "--renderer", "vanilla", "sodium",
                                        "iris", "--backend", "opengl", "vulkan", "--oit", "on", "off"]), 0)
        self.assertEqual([call.args[1:] for call in run.call_args_list],
                         [("26.3", "fabric", renderer, backend, oit) for renderer in ("vanilla", "sodium")
                          for backend in ("opengl", "vulkan") for oit in ("on", "off")] + [
                             ("26.3", "fabric", "iris", "opengl", "off"),
                             ("26.3", "fabric", "iris", "vulkan", "off"),
                         ])

    @patch.object(launcher, "run")
    def test_invalid_selection_cannot_clear_reports(self, run):
        for argv in (["not-a-test"], ["physics", "physics"], ["benchmark", "model"],
                     ["benchmark", "--portal-distance", "96"],
                     ["--version", "1.21.11", "--backend", "vulkan"],
                     ["--version", "26.2", "--backend", "vulkan", "--renderer", "iris"],
                     ["--version", "26.2", "--oit", "on"], ["--oit", "off", "off"],
                     ["--renderer", "iris", "--oit", "on"],
                     ["--loader", "fabric", "fabric"], ["--guns", "all", "potato"],
                     ["--guns", "blue", "blue"], ["--distance", "33"]):
            with self.subTest(argv=argv), redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                launcher.main(argv)
        run.assert_not_called()


class OutputTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name).resolve()

    def test_lock_released_after_failure(self):
        with self.assertRaisesRegex(RuntimeError, "already running"):
            with launcher.exclusive_client(self.root), launcher.exclusive_client(self.root):
                self.fail("Entered a second time")
        with launcher.exclusive_client(self.root):
            pass

    def test_reused_profile_resets_all_background_limits(self):
        with patch.object(launcher, "ROOT", self.root):
            game = self.root / "build" / "play" / "game"
            for benchmark, limit in ((False, 120), (True, 260), (False, 120)):
                launcher.prepare(game, "26.3", "fabric", "vanilla", "opengl", None, 12, benchmark)
                options = dict(line.split(":", 1) for line in (game / "options.txt").read_text().splitlines())
                self.assertEqual(options["maxFps"], str(limit))
                self.assertEqual(options["inactivityFpsLimit"], '"minimized"')
                self.assertEqual(options["pauseOnLostFocus"], "false")
                self.assertEqual(options["enableVsync"], "false")

    def test_oit_profiles_keep_separate_reports_and_reset_options(self):
        game = self.root / "fabric/build/26.3/play/game"
        reports = self.root / "build/26.3/reports/benchmark/fabric"

        def client(command, stdout, **kwargs):
            mode = next((arg.removeprefix("-Poit=") for arg in command if arg.startswith("-Poit=")), None)
            options = dict(line.split(":", 1) for line in (game / "options.txt").read_text().splitlines())
            self.assertEqual(options.get("improvedTransparency"), {"on": "true", "off": "false", None: None}[mode])
            if mode:
                self.assertGreaterEqual(int(options["version"]), 4651)
                self.assertEqual(options["graphicsPreset"], '"custom"')
            output = Path(stdout.name).parent
            self.assertEqual(output.name, "vanilla-opengl" + (f"-oit-{mode}" if mode else ""))
            result = {"scene": "benchmark", "gun": "standard", "status": "passed"}
            (output / "results.json").write_text(json.dumps([result]))
            return launcher.subprocess.CompletedProcess(command, 0)

        with patch.object(launcher, "ROOT", self.root), patch.object(launcher.subprocess, "run", side_effect=client), \
                patch.object(launcher, "verify_output"), redirect_stdout(io.StringIO()):
            self.assertEqual(launcher.main(["benchmark", "--oit", "on", "off"]), 0)
            self.assertEqual(launcher.main(["benchmark"]), 0)
        self.assertEqual({p.parent.name for p in reports.glob("*/results.json")},
                         {"vanilla-opengl-oit-on", "vanilla-opengl-oit-off", "vanilla-opengl"})

    def test_clean_only_owned_output(self):
        with patch.object(launcher, "ROOT", self.root):
            output = self.root / "build" / "test"
            output.mkdir(parents=True)
            existing = output / "world.dat"
            existing.write_bytes(b"unrelated data")
            with self.assertRaises(ValueError):
                launcher.reset_output_dir(output)
            self.assertEqual(existing.read_bytes(), b"unrelated data")
            owned = output.parent / "generated"
            launcher.reset_output_dir(owned)
            (owned / "previous").touch()
            launcher.reset_output_dir(owned)
            self.assertFalse((owned / "previous").exists())
            self.assertTrue(existing.exists())
            with self.assertRaises(ValueError):
                launcher.reset_output_dir(self.root.parent)

    def test_rerun_replaces_only_selected_scenes_and_variants(self):
        reports = self.root / "build/26.3/reports/game-tests/fabric/vanilla-opengl"
        run_counter = 0

        def client(command, stdout, **kwargs):
            nonlocal run_counter
            run_counter += 1
            tests = next(arg.removeprefix("-PgameTests=") for arg in command if arg.startswith("-PgameTests=")).split(",")
            guns = next(arg.removeprefix("-Pguns=") for arg in command if arg.startswith("-Pguns=")).split(",")
            path = Path(stdout.name).parent / "results.json"
            existing = json.loads(path.read_text(encoding="utf8")) if path.exists() else []
            for scene in tests:
                for gun in (guns if scene in launcher.VARIANTS else ["standard"]):
                    folder = launcher.scene_output_dir(path.parent, scene, gun)
                    folder.mkdir(parents=True, exist_ok=True)
                    (folder / f"run-{run_counter}.marker").write_text(str(run_counter), encoding="utf8")
                    existing.append({"scene": scene, "gun": gun, "status": "passed", "run": run_counter})
            path.write_text(json.dumps(existing), encoding="utf8")
            return launcher.subprocess.CompletedProcess(command, 0)

        with patch.object(launcher, "ROOT", self.root), patch.object(launcher.subprocess, "run", side_effect=client), \
                patch.object(launcher, "verify_output"), redirect_stdout(io.StringIO()):
            self.assertEqual(launcher.main(["model", "beam", "--guns", "standard", "neon"]), 0)
            self.assertEqual(launcher.main(["model", "--guns", "neon"]), 0)

        self.assertTrue((reports / "model/standard/run-1.marker").is_file())
        self.assertTrue((reports / "beam/standard/run-1.marker").is_file())
        self.assertTrue((reports / "beam/neon/run-1.marker").is_file())
        self.assertFalse((reports / "model/neon/run-1.marker").exists())
        self.assertTrue((reports / "model/neon/run-2.marker").is_file())
        results = {(r["scene"], r["gun"]): r for r in json.loads((reports / "results.json").read_text(encoding="utf8"))}
        self.assertEqual({key: value["run"] for key, value in results.items()}, {
            ("model", "standard"): 1,
            ("beam", "standard"): 1,
            ("beam", "neon"): 1,
            ("model", "neon"): 2,
        })

    def test_failed_rerun_before_report_drops_stale_selected_result_only(self):
        reports = self.root / "build/26.3/reports/game-tests/fabric/vanilla-opengl"
        reports.mkdir(parents=True)
        (reports / ".portalix-run").touch()
        (reports / "beam").mkdir()
        (reports / "beam/keep.txt").write_text("keep", encoding="utf8")
        (reports / "model/standard").mkdir(parents=True)
        (reports / "model/standard/old.txt").write_text("old", encoding="utf8")
        (reports / "results.json").write_text(json.dumps([
            {"scene": "beam", "gun": "standard", "status": "passed"},
            {"scene": "model", "gun": "standard", "status": "passed"},
        ]), encoding="utf8")

        def crash_early(command, stdout, **kwargs):
            return launcher.subprocess.CompletedProcess(command, 1)

        with patch.object(launcher, "ROOT", self.root), patch.object(launcher.subprocess, "run", side_effect=crash_early), \
                redirect_stdout(io.StringIO()):
            self.assertEqual(launcher.main(["model"]), 1)

        self.assertTrue((reports / "beam/keep.txt").is_file())
        self.assertFalse((reports / "model/standard").exists())
        remaining = json.loads((reports / "results.json").read_text(encoding="utf8"))
        self.assertEqual(remaining, [{"scene": "beam", "gun": "standard", "status": "passed"}])

    def test_animation_requires_both_timings_and_playback_clips(self):
        (self.root / "walk.frames.json").write_bytes(b"{}")
        with self.assertRaisesRegex(ValueError, "actions.frames.json"):
            launcher.verify_output(self.root, "animation")
        (self.root / "actions.frames.json").write_bytes(b"{}")
        with self.assertRaisesRegex(ValueError, "walk.mp4"):
            launcher.verify_output(self.root, "animation")
        (self.root / "walk.mp4").write_bytes(b"video")
        (self.root / "actions.mp4").touch()
        with self.assertRaisesRegex(ValueError, "actions.mp4"):
            launcher.verify_output(self.root, "animation")
        (self.root / "actions.mp4").write_bytes(b"video")
        launcher.verify_output(self.root, "animation")

    def test_projectiles_require_a_recording_of_each_measured_flight(self):
        for name in launcher.TIMINGS["projectiles"]:
            (self.root / f"{name}.frames.json").write_bytes(b"{}")
            (self.root / f"{name}.mp4").write_bytes(b"video")
        launcher.verify_output(self.root, "projectiles")
        metrics = {"ice_ballRender": {}}
        with self.assertRaisesRegex(ValueError, "ice_ball.mp4"):
            launcher.verify_output(self.root, "projectiles", metrics)
        (self.root / "ice_ball.mp4").write_bytes(b"video")
        with self.assertRaisesRegex(ValueError, "ice_ball.frames.json"):
            launcher.verify_output(self.root, "projectiles", metrics)
        (self.root / "ice_ball.frames.json").write_bytes(b"{}")
        launcher.verify_output(self.root, "projectiles", metrics)

    def test_shader_requires_portal_layers_refraction_and_shadows(self):
        for view in ("primary", "secondary", "linked"):
            for layer in ("combined", "surface", "particles"):
                (self.root / f"{view}-{layer}.png").write_bytes(b"image")
        for name in ("refraction-background", "shadow-lit", "shadow-cast"):
            (self.root / f"{name}.png").write_bytes(b"image")
        for view in ("primary", "secondary", "linked", "refraction"):
            (self.root / f"{view}.frames.json").write_bytes(b"{}")
            (self.root / f"{view}.mp4").write_bytes(b"video")
        launcher.verify_output(self.root, "shader")
        for name in ("secondary.mp4", "secondary.frames.json", "secondary-particles.png",
                     "refraction.mp4", "refraction.frames.json", "refraction-background.png",
                     "shadow-lit.png", "shadow-cast.png"):
            with self.subTest(name=name):
                path = self.root / name
                path.unlink()
                with self.assertRaisesRegex(ValueError, name):
                    launcher.verify_output(self.root, "shader")
                path.write_bytes(b"restored")

    def test_sync_requires_every_delayed_clip_and_rollback(self):
        for delay in (250, 500):
            for scene in ("traversal", "carry"):
                folder = self.root / f"delay-{delay}" / scene
                folder.mkdir(parents=True)
                for name in launcher.PHOTOS.get(scene, ()):
                    (folder / (name + ".png")).write_bytes(b"image")
                for name in launcher.TIMINGS[scene]:
                    (folder / (name + ".frames.json")).write_bytes(b"{}")
                    (folder / (name + ".mp4")).write_bytes(b"video")
        with self.assertRaisesRegex(ValueError, "rollback"):
            launcher.verify_output(self.root, "sync")
        (folder / "rollback.frames.json").write_bytes(b"{}")
        (folder / "rollback.mp4").write_bytes(b"video")
        launcher.verify_output(self.root, "sync")
        (self.root / "delay-250/carry/carry-offset.mp4").unlink()
        with self.assertRaisesRegex(ValueError, "carry-offset.mp4"):
            launcher.verify_output(self.root, "sync")

    def test_audio_requires_a_clip_for_each_listening_position(self):
        (self.root / "direction.png").write_bytes(b"image")
        for name in ("visible", "off-axis", "nearby"):
            (self.root / (name + ".frames.json")).write_bytes(b"{}")
            (self.root / (name + ".mp4")).write_bytes(b"video")
        launcher.verify_output(self.root, "audio")
        (self.root / "off-axis.mp4").unlink()
        with self.assertRaisesRegex(ValueError, "off-axis.mp4"):
            launcher.verify_output(self.root, "audio")

    def test_custom_mods_survive_invalid_location(self):
        with patch.object(launcher, "ROOT", self.root), patch.object(launcher.subprocess, "run") as run:
            game = self.root / "fabric/build/26.3/play/game"
            launcher.reset_output_dir(game)
            mods = game / "mods"
            mods.mkdir()
            (mods / "extra.jar").touch()
            with redirect_stderr(io.StringIO()):
                self.assertEqual(launcher.main(["--mods", str(mods)]), 1)
            run.assert_not_called()
            self.assertTrue((mods / "extra.jar").exists())

    def test_client_exit_during_test_fails_report(self):
        report = self.root / "build/26.3/reports/game-tests/fabric/vanilla-opengl/results.json"

        def crash(*args, **kwargs):
            report.write_text(json.dumps([{"scene": "model", "gun": "standard", "status": "running"}]))
            return launcher.subprocess.CompletedProcess(args, 1)

        with patch.object(launcher, "ROOT", self.root), patch.object(launcher.subprocess, "run", side_effect=crash):
            with redirect_stdout(io.StringIO()):
                self.assertEqual(launcher.main(["model"]), 1)
        result, = json.loads(report.read_text())
        self.assertEqual(result["status"], "failed")
        self.assertIn("launch.log", result["error"])

    def test_one_missing_photo_fails_test(self):
        for name in launcher.PHOTOS["bump"]:
            (self.root / (name + ".png")).write_bytes(b"example")
        launcher.verify_output(self.root, "bump")
        (self.root / "edge-after.png").write_bytes(b"")
        with self.assertRaisesRegex(ValueError, "edge-after.png"):
            launcher.verify_output(self.root, "bump")

    def test_benchmark_requires_metrics_and_dry_land_photos(self):
        for name in launcher.PHOTOS["benchmark"]:
            (self.root / f"{name}.png").write_bytes(b"image")
        with self.assertRaisesRegex(ValueError, "loaded.frames.json"):
            launcher.verify_output(self.root, "benchmark")
        (self.root / "loaded.frames.json").write_bytes(b"{}")
        with self.assertRaisesRegex(ValueError, "performance.frames.json"):
            launcher.verify_output(self.root, "benchmark")
        (self.root / "performance.frames.json").write_bytes(b"{}")
        launcher.verify_output(self.root, "benchmark")


if __name__ == "__main__":
    unittest.main()
