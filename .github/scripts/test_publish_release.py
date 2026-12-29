from contextlib import redirect_stdout
import hashlib
import io
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import publish_release as publisher


class ReleaseTest(unittest.TestCase):
    commit = "a" * 40

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.enterContext(patch.dict(os.environ, {"RELEASE_COMMIT": self.commit}, clear=True))
        for minecraft in ("26.2", "26.3"):
            directory = self.root / "versions" / minecraft
            directory.mkdir(parents=True)
            (directory / "gradle.properties").write_text(
                "loader_version=0.20.1\nfabric_api_version=0.163.0+26.3\nneoforge_version=26.3.0.115\n")
        self.release = self.create_release("1.4.0")

    def create_release(self, version):
        (self.root / "gradle.properties").write_text(f"version={version}\ndefault_java_version=25\n")
        assets = [
            {"name": f"Portalix-{loader}-{mc}-{version}.jar", "state": "uploaded",
             "size": 1, "digest": "sha256:" + "0" * 64}
            for mc in ("26.3", "26.2") for loader in ("fabric", "neoforge")
        ]
        return {"tag_name": f"v{version}", "assets": assets, "body": "", "prerelease": False}

    def fabric_jar(self, revision):
        asset = self.release["assets"][0]
        path = self.root / asset["name"]
        with ZipFile(path, "w") as jar:
            jar.writestr("fabric.mod.json", json.dumps({
                "id": "portalix", "version": self.release["tag_name"][1:],
                "depends": {"minecraft": "26.3", "java": ">=25", "fabricloader": ">=0.20.1",
                            "fabric-api": ">=0.163.0"},
            }))
            jar.writestr("dev/portalix/PortalixMod.class", bytes.fromhex("cafebabe 0000 0045"))
            header = "Manifest-Version: 1.0\r\n"
            if revision:
                header += f"Portalix-Revision: {revision}\r\n"
            jar.writestr("META-INF/MANIFEST.MF", header + "\r\nName: test\r\n" + "x" * 70000)
        asset.update(size=path.stat().st_size, digest="sha256:" + hashlib.sha256(path.read_bytes()).hexdigest())
        return publisher.release_jars(self.release, self.root)[path.name], path

    def test_missing_loader_for_one_minecraft_version(self):
        missing = self.release["assets"].pop()["name"]
        with self.assertRaisesRegex(ValueError, missing):
            publisher.release_jars(self.release, self.root)

    def test_fabric_only_version_still_requires_fabric(self):
        directory = self.root / "versions" / "26.4.1"
        directory.mkdir()
        (directory / "gradle.properties").write_text("loader_version=0.20.1\nfabric_api_version=0.170.1+26.4.1\n")
        name = "Portalix-fabric-26.4.1-1.4.0.jar"
        with self.assertRaisesRegex(ValueError, name):
            publisher.release_jars(self.release, self.root)
        self.release["assets"].append(dict(self.release["assets"][0], name=name))
        self.assertIn(name, publisher.release_jars(self.release, self.root))

    def add_paper(self, minecraft, java):
        directory = self.root / "versions" / minecraft
        directory.mkdir()
        (directory / "gradle.properties").write_text(
            f"java_version={java}\nloader_version=0.20.1\nfabric_api_version=0.170.1+{minecraft}\n"
            f"paper_dev_bundle={minecraft}.build.93-beta\n")
        for loader in ("fabric", "paper"):
            name = f"Portalix-{loader}-{minecraft}-1.4.0.jar"
            self.release["assets"].append(dict(self.release["assets"][0], name=name))
        return self.release["assets"][-1]

    def test_paper_required_even_without_neoforge(self):
        paper = self.add_paper("26.4.1", 25)
        self.release["assets"].remove(paper)
        with self.assertRaisesRegex(ValueError, paper["name"]):
            publisher.release_jars(self.release, self.root)
        self.release["assets"].append(dict(paper, state="new"))
        with self.assertRaisesRegex(ValueError, "not finished"):
            publisher.release_jars(self.release, self.root)

    def test_paper_validates_both_descriptors_and_revision_on_java_21_minecraft(self):
        paper = self.add_paper("1.21.1", 21)
        path = self.root / paper["name"]
        for minecraft, api, revision, error in (
            ("1.21.1", "1.21.1", self.commit, None),
            ("1.21.1", "1.21.1", "dirty", "release commit"),
            ("26.4.1", "1.21.1", self.commit, "metadata"),
            ("1.21.1", "26.4.1", self.commit, "metadata"),
            ("1.21.1", None, self.commit, "paper-plugin.yml"),
        ):
            with self.subTest(minecraft=minecraft, api=api, revision=revision):
                with ZipFile(path, "w") as jar:
                    jar.writestr("META-INF/MANIFEST.MF", f"Portalix-Revision: {revision}\r\n\r\n")
                    jar.writestr("horizon.plugin.json", json.dumps({
                        "id": "portalix", "version": "1.4.0",
                        "entrypoints": [{"server_bootstrap": "dev.portalix.paper.PortalixPaper"}],
                        "dependencies": {"minecraft": minecraft, "java": ">=25"},
                    }))
                    if api:
                        jar.writestr("paper-plugin.yml",
                                     "name: Portalix\nversion: '1.4.0'\nmain: dev.portalix.paper.PortalixPlugin\n"
                                     f"api-version: '{api}'\n")
                    for name in ("PortalixMod", "paper/PortalixPaper", "paper/PortalixPlugin"):
                        jar.writestr(f"dev/portalix/{name}.class", bytes.fromhex("cafebabe 0000 0045"))
                digest = hashlib.sha256(path.read_bytes()).hexdigest()
                paper.update(size=path.stat().st_size, digest="sha256:" + digest)
                artifact = publisher.release_jars(self.release, self.root)[path.name]
                if error:
                    with self.assertRaisesRegex(ValueError, error):
                        artifact.validate(path)
                else:
                    artifact.validate(path)

    def test_paper_included_in_both_uploads_and_curseforge_resume(self):
        paper = self.add_paper("26.4.1", 25)
        first_paper = self.add_paper("1.21.1", 21)
        os.environ["RELEASE_SOURCE"] = str(self.root)
        digests = {a["name"]: a["digest"] for a in self.release["assets"]}
        with (
            patch.object(sys, "argv", ["publish_release.py", "plan"]),
            patch.object(publisher, "release_info", return_value=self.release),
            patch.object(publisher, "download_release_jars") as download,
            redirect_stdout(io.StringIO()) as output,
        ):
            publisher.main()
            self.assertEqual(json.loads(output.getvalue()), digests)
            self.assertEqual({jar.name for jar in download.call_args.args[1]}, set(digests))
            os.environ["EXPECTED_DIGESTS"] = output.getvalue()
            for platform in ("curseforge", "modrinth"):
                sys.argv[1] = platform
                with patch.object(publisher, "publish_" + platform) as upload:
                    publisher.main()
                    uploaded = [call.args[0].name for call in upload.call_args_list]
                    self.assertCountEqual(uploaded, digests)
                    if platform == "curseforge":
                        self.assertEqual(uploaded[-2:], [first_paper["name"], paper["name"]])
                    else:
                        self.assertEqual(uploaded[-1], "Portalix-fabric-26.4.1-1.4.0.jar")
            os.environ["CURSEFORGE_START_AT"] = paper["name"]
            sys.argv[1] = "curseforge"
            with patch.object(publisher, "publish_curseforge") as upload:
                publisher.main()
                self.assertEqual([call.args[0].name for call in upload.call_args_list], [paper["name"]])
            del os.environ["CURSEFORGE_START_AT"]
            paper["digest"] = "sha256:" + "1" * 64
            with self.assertRaisesRegex(ValueError, "changed after preparation"):
                publisher.main()

    def test_curseforge_separates_plugins_from_mods(self):
        paper = self.add_paper("26.4.1", 25)
        jars = publisher.release_jars(self.release, self.root)
        os.environ["CURSEFORGE_TOKEN"] = "test"
        tags = [("minecraft-26", "26.4.1"), ("modloader", "Fabric"), ("environment", "Client"),
                ("environment", "Server"), ("java", "Java 25"), ("minecraft-26", "26.3"), ("modloader", "NeoForge"),
                ("bukkit", "26.4.1"), ("bukkit", "26.3")]
        types = [{"id": i, "slug": slug} for i, (slug, _) in enumerate(tags)]
        versions = [{"id": i, "gameVersionTypeID": i, "name": name} for i, (_, name) in enumerate(tags)]
        for asset, project, ids in ((paper, 1914758, [7]), (self.release["assets"][0], 1786970, [5, 1, 2, 3, 4]),
                                    (self.release["assets"][1], 1786970, [5, 6, 2, 3, 4])):
            jar = jars[asset["name"]]
            with (
                self.subTest(loader=jar.loader),
                patch.object(publisher, "request_json", side_effect=[types, versions]),
                patch.object(publisher, "upload") as upload,
            ):
                publisher.publish_curseforge(jar, self.root / jar.name, "changes", "release")
                url, _, _, _, metadata = upload.call_args.args
                self.assertEqual(url, f"{publisher.CURSEFORGE}/projects/{project}/upload-file")
                self.assertCountEqual(metadata["gameVersions"], ids)
                self.assertEqual("relations" in metadata, jar.loader == "fabric")

    def test_paper_resolves_bukkit_when_missing_from_version_types(self):
        paper = self.add_paper("1.21.1", 25)
        jar = publisher.release_jars(self.release, self.root)[paper["name"]]
        os.environ["CURSEFORGE_TOKEN"] = "test"
        types = [{"id": 2, "slug": "minecraft-1-21"}, {"id": 3, "slug": "addons"}]
        versions = [{"id": 11779, "gameVersionTypeID": 2, "name": "1.21.1"},
                    {"id": 12735, "gameVersionTypeID": 1, "name": "1.21.1"},
                    {"id": 16115, "gameVersionTypeID": 3, "name": "1.21.1"}]
        with (
            patch.object(publisher, "request_json", side_effect=[types, versions]),
            patch.object(publisher, "upload") as upload,
        ):
            publisher.publish_curseforge(jar, self.root / jar.name, "changes", "release")
            self.assertEqual(upload.call_args.args[-1]["gameVersions"], [12735])

    def test_paper_rejects_minecraft_only_version_before_upload(self):
        paper = self.add_paper("1.21.1", 25)
        jar = publisher.release_jars(self.release, self.root)[paper["name"]]
        os.environ["CURSEFORGE_TOKEN"] = "test"
        types = [{"id": 1, "slug": "minecraft-1-21"}]
        versions = [{"id": 11779, "gameVersionTypeID": 1, "name": "1.21.1"}]
        with (
            patch.object(publisher, "request_json", side_effect=[types, versions]),
            patch.object(publisher, "upload") as upload,
            self.assertRaisesRegex(ValueError, "bukkit.*1.21.1"),
        ):
            publisher.publish_curseforge(jar, self.root / jar.name, "changes", "release")
        upload.assert_not_called()

    def test_modrinth_paper_uses_existing_project_and_checks_for_duplicates(self):
        paper = self.add_paper("26.4.1", 25)
        jar = publisher.release_jars(self.release, self.root)[paper["name"]]
        path = self.root / jar.name
        path.write_bytes(b"paper")
        os.environ.update(MODRINTH_TOKEN="test", MODRINTH_PROJECT_ID="existing")
        version = {"id": "published", "version_number": jar.version,
                   "files": [{"hashes": {"sha512": hashlib.sha512(path.read_bytes()).hexdigest()}}]}
        with (
            patch.object(publisher, "request_json", side_effect=[[], [version]]) as request,
            patch.object(publisher, "upload") as upload,
            redirect_stdout(io.StringIO()),
        ):
            publisher.publish_modrinth(jar, path, "changes", "beta")
            publisher.publish_modrinth(jar, path, "changes", "beta")
            self.assertIn("/project/existing/version?", request.call_args.args[0])
            self.assertIn("paper", request.call_args.args[0])
            upload.assert_called_once()
            metadata = upload.call_args.args[-1]
            self.assertEqual(metadata["project_id"], "existing")
            self.assertEqual(metadata["loaders"], ["paper"])
            self.assertEqual(metadata["environment"], "dedicated_server_only")
            self.assertEqual(metadata["game_versions"], ["26.4.1"])
            self.assertEqual(metadata["dependencies"], [])

    def test_only_clean_tag_commit_passes_even_with_matching_asset_digest(self):
        artifact, path = self.fabric_jar(self.commit)
        artifact.validate(path)
        for revision in (None, "dirty", "b" * 40):
            with self.subTest(revision=revision):
                artifact, path = self.fabric_jar(revision)
                with self.assertRaisesRegex(ValueError, "release commit"):
                    artifact.validate(path)

    def test_manual_upload_of_older_tag_without_revision_stamp(self):
        del os.environ["RELEASE_COMMIT"]
        self.release = self.create_release("1.3.2")
        self.release["assets"] = self.release["assets"][:1]
        artifact, path = self.fabric_jar(None)
        artifact.validate(path)

    def test_release_cannot_disable_revision_check_by_omitting_commit(self):
        del os.environ["RELEASE_COMMIT"]
        with self.assertRaisesRegex(ValueError, "RELEASE_COMMIT"):
            publisher.release_jars(self.release, self.root)

    def test_curseforge_resume_checks_full_plan_then_uploads_remaining_files(self):
        assets = self.release["assets"]
        os.environ.update(RELEASE_SOURCE=str(self.root), CURSEFORGE_START_AT=assets[1]["name"],
                          EXPECTED_DIGESTS=json.dumps({a["name"]: a["digest"] for a in assets}))
        with (
            patch.object(sys, "argv", ["publish_release.py", "curseforge"]),
            patch.object(publisher, "release_info", return_value=self.release),
            patch.object(publisher, "download_release_jars"),
            patch.object(publisher, "publish_curseforge") as upload,
            redirect_stdout(io.StringIO()),
        ):
            publisher.main()
            self.assertEqual([call.args[0].name for call in upload.call_args_list],
                             [assets[1]["name"], assets[0]["name"]])
