import argparse
import hashlib
import json
import os
import re
import subprocess
import tempfile
import tomllib
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import quote, urlencode
from zipfile import BadZipFile, ZipFile


ROOT = Path(__file__).resolve().parents[2]
CURSEFORGE = "https://minecraft.curseforge.com/api"
CURSEFORGE_MOD_PROJECT_ID = 1786970
CURSEFORGE_PAPER_PROJECT_ID = 1914758
MODRINTH = "https://api.modrinth.com/v2"
USER_AGENT = "Yan4ik000/Portalix release publisher (https://github.com/Yan4ik000/Portalix)"
MOD_LOADERS = {"fabric": "Fabric", "neoforge": "NeoForge"}
RELEASE_JAR_NAME = re.compile(r"Portalix-(fabric|neoforge|paper)-([0-9][A-Za-z0-9.-]*)-([0-9]+(?:\.[0-9]+)+)\.jar")
_MISSING = object()


def gradle_property(path, name, default=_MISSING):
    value = re.search(rf"^[ \t]*{name}[ \t]*=[ \t]*(\S+)[ \t]*$", path.read_text(encoding="utf-8"), re.M)
    if value is None:
        if default is _MISSING:
            raise ValueError(f"Missing {name} in {path}")
        return default
    return value[1]


@dataclass(frozen=True)
class ReleaseJar:
    name: str
    loader: str
    minecraft: str
    version: str
    java: int
    loader_version: str | None
    fabric_api: str | None
    fabric_api_min: str | None
    size: int
    digest: str
    revision: str | None

    def validate(self, path):
        if path.stat().st_size != self.size:
            raise ValueError(f"{self.name}: size differs from the GitHub release asset")
        with path.open("rb") as file:
            sha256 = hashlib.file_digest(file, "sha256").hexdigest()
        if self.digest != f"sha256:{sha256}":
            raise ValueError(f"{self.name}: SHA-256 differs from the GitHub release asset")

        with ZipFile(path) as jar:
            if self.revision:
                # Signing adds per-entry digests after the manifest's main section.
                manifest = read_manifest(jar, "META-INF/MANIFEST.MF", limit=1024 * 1024)
                main = manifest.replace(b"\r\n", b"\n").partition(b"\n\n")[0].replace(b"\n ", b"")
                revisions = re.findall(rb"^Portalix-Revision: (.*)$", main, re.M | re.I)
                if revisions != [self.revision.encode("ascii")]:
                    raise ValueError(f"{self.name}: expected a clean build of release commit {self.revision}")

            if self.loader == "fabric":
                metadata = json.loads(read_manifest(jar, "fabric.mod.json"))
                depends = metadata["depends"]
                matches = (
                    metadata["id"] == "portalix"
                    and metadata["version"] == self.version
                    and depends["minecraft"] == self.minecraft
                    and depends["java"] == f">={self.java}"
                    and depends["fabricloader"] == f">={self.loader_version}"
                    and depends["fabric-api"] == f">={self.fabric_api_min}"
                )
            elif self.loader == "paper":
                metadata = json.loads(read_manifest(jar, "horizon.plugin.json"))
                plugin = read_manifest(jar, "paper-plugin.yml").decode("utf-8").splitlines()
                matches = (
                    metadata["id"] == "portalix"
                    and metadata["version"] == self.version
                    and metadata["dependencies"]["minecraft"] == self.minecraft
                    and metadata["dependencies"]["java"] == f">={self.java}"
                    and {"server_bootstrap": "dev.portalix.paper.PortalixPaper"} in metadata["entrypoints"]
                    and jar.namelist().count("dev/portalix/paper/PortalixPaper.class") == 1
                    and "name: Portalix" in plugin
                    and f"version: '{self.version}'" in plugin
                    and f"api-version: '{self.minecraft}'" in plugin
                    and "main: dev.portalix.paper.PortalixPlugin" in plugin
                    and jar.namelist().count("dev/portalix/paper/PortalixPlugin.class") == 1
                )
            else:
                metadata = tomllib.loads(read_manifest(jar, "META-INF/neoforge.mods.toml").decode("utf-8"))
                required = {dep["modId"]: dep["versionRange"] for dep in metadata["dependencies"]["portalix"]
                            if dep["type"] == "required"}
                matches = (
                    metadata["modLoader"] == "javafml"
                    and any(mod["modId"] == "portalix" and mod["version"] == self.version for mod in metadata["mods"])
                    and required.get("minecraft") == f"[{self.minecraft}]"
                    and required.get("neoforge") == f"[{self.loader_version},)"
                )
            if not matches:
                raise ValueError(f"{self.name}: metadata differs from the release configuration")

            class_name = "dev/portalix/PortalixMod.class"
            if jar.namelist().count(class_name) != 1:
                raise ValueError(f"{self.name}: expected one {class_name}")
            with jar.open(class_name) as class_file:
                header = class_file.read(8)
            if len(header) != 8 or header[:4] != b"\xca\xfe\xba\xbe" or int.from_bytes(header[6:8], "big") != self.java + 44:
                raise ValueError(f"{self.name}: expected Java {self.java} bytecode")


def read_manifest(jar, name, limit=64 * 1024):
    if jar.namelist().count(name) != 1:
        raise ValueError(f"{jar.filename}: expected one {name}")
    with jar.open(name) as file:
        data = file.read(limit + 1)
    if len(data) > limit:
        raise ValueError(f"{jar.filename}: {name} exceeds {limit} bytes")
    return data


def release_jars(release, source):
    root_properties = source / "gradle.properties"
    version = gradle_property(root_properties, "version")
    if not re.fullmatch(r"[0-9]+(?:\.[0-9]+)+", version):
        raise ValueError(f"Expected a numeric Portalix version, got {version!r}")
    tag = release["tag_name"]
    if tag not in {version, f"v{version}", f"v.{version}"}:
        raise ValueError(f"Release tag {tag} differs from Gradle version {version}")

    default_java = gradle_property(root_properties, "default_java_version", None)
    if default_java is None:
        default_java = gradle_property(root_properties, "java_version")

    # Older tags predate revision stamps and may have published only part of the matrix.
    revision = None
    if tuple(map(int, version.split("."))) >= (1, 4, 0):
        revision = setting("RELEASE_COMMIT")
        if not re.fullmatch(r"[0-9a-f]{40}", revision):
            raise ValueError("Expected the Git commit of the release tag in RELEASE_COMMIT")

    artifacts = {}
    for asset in release["assets"]:
        name = asset["name"]
        match = RELEASE_JAR_NAME.fullmatch(name)
        if match is None:
            continue
        loader, minecraft, jar_version = match.groups()
        if jar_version != version:
            raise ValueError(f"{name}: JAR version differs from release version {version}")
        if name in artifacts:
            raise ValueError(f"The GitHub release contains more than one asset named {name}")
        properties = source / "versions" / minecraft / "gradle.properties"
        if not properties.is_file():
            raise ValueError(f"{name}: no Gradle configuration for Minecraft {minecraft}")
        if asset["state"] != "uploaded":
            raise ValueError(f"{name}: GitHub has not finished receiving the file")
        size = asset["size"]
        if type(size) is not int or size <= 0:
            raise ValueError(f"{name}: missing or invalid size from GitHub")
        digest = asset.get("digest")
        if not isinstance(digest, str) or not re.fullmatch(r"sha256:[0-9a-f]{64}", digest):
            raise ValueError(f"{name}: missing or invalid SHA-256 from GitHub")
        # Horizon uses Java 25 even for Minecraft 1.21.x (see paper/build.gradle).
        java = 25 if loader == "paper" else int(gradle_property(properties, "java_version", default_java))
        fabric_api = None
        fabric_api_min = None
        if loader == "fabric":
            loader_version = (gradle_property(properties, "loader_min_version", None)
                              or gradle_property(properties, "loader_version"))
            fabric_api = gradle_property(properties, "fabric_api_version")
            fabric_api_min = gradle_property(properties, "fabric_api_min_version", fabric_api.split("+", 1)[0])
        elif loader == "neoforge":
            loader_version = (gradle_property(properties, "neoforge_min_version", None)
                              or gradle_property(properties, "neoforge_version"))
        else:
            if not gradle_property(properties, "paper_dev_bundle", None):
                raise ValueError(f"{name}: no Paper configuration for Minecraft {minecraft}")
            loader_version = None
        artifacts[name] = ReleaseJar(name, loader, minecraft, version, java, loader_version, fabric_api,
                                     fabric_api_min, size, digest, revision)

    if not artifacts:
        raise ValueError("Attach the Portalix release JARs before publishing the GitHub release")
    if revision:
        expected = {
            f"Portalix-{loader}-{properties.parent.name}-{version}.jar"
            for properties in (source / "versions").glob("*/gradle.properties") if properties.is_file()
            for loader, key in (("fabric", None), ("neoforge", "neoforge_version"), ("paper", "paper_dev_bundle"))
            if key is None or gradle_property(properties, key, None)
        }
        missing = expected - artifacts.keys()
        if missing:
            raise ValueError(f"Missing release JARs: {', '.join(sorted(missing))}")
    return artifacts


def upload_order(artifact):
    # Both sites list recent uploads first, so upload Fabric last for each Minecraft version.
    minecraft = tuple(int(part) if part.isdigit() else part for part in re.split(r"([0-9]+)", artifact.minecraft))
    return minecraft, ("paper", "neoforge", "fabric").index(artifact.loader)


def download_release_jars(tag, artifacts, directory):
    command = ["gh", "release", "download", "--repo", setting("GITHUB_REPOSITORY"), "--dir", str(directory)]
    for artifact in artifacts:
        command.extend(("--pattern", artifact.name))
    result = subprocess.run(command + ["--", tag], capture_output=True, text=True, encoding="utf-8")
    if result.returncode:
        raise ValueError(f"Could not download the GitHub release JARs: {result.stderr.strip()}")
    for artifact in artifacts:
        artifact.validate(directory / artifact.name)


def request_json(url, headers=(), form=()):
    command = ["curl", "--silent", "--show-error", "--connect-timeout", "15", "--max-time", "180",
               "--user-agent", USER_AGENT, "--header", "@-", "--write-out", "\n%{response_code}"]
    for field in form:
        command.extend(("--form", field))
    result = subprocess.run(command + [url], input="\n".join(headers), capture_output=True, text=True, encoding="utf-8")
    if result.returncode:
        raise ValueError(f"Request to {url} failed: {result.stderr.strip()}")
    body, _, status = result.stdout.rpartition("\n")
    if not status.startswith("2"):
        raise ValueError(f"{url} returned HTTP {status}: {body[:500]}")
    return json.loads(body)


def setting(name):
    value = os.environ.get(name)
    if not value:
        raise ValueError(f"Configure {name} in GitHub Actions")
    return value


def upload(url, headers, artifact_path, metadata_field, metadata):
    with tempfile.TemporaryDirectory() as directory:
        metadata_path = Path(directory) / "metadata.json"
        metadata_path.write_text(json.dumps(metadata, ensure_ascii=False), encoding="utf-8")
        result = request_json(url, headers, (
            f"{metadata_field}=<{metadata_path};type=application/json",
            f"file=@{artifact_path};type=application/java-archive",
        ))
    print(f"Uploaded {artifact_path.name} to {url}: {result['id']}")


def publish_curseforge(artifact, path, changelog, channel):
    headers = [f"X-Api-Token: {setting('CURSEFORGE_TOKEN')}"]
    types = request_json(f"{CURSEFORGE}/game/version-types", headers)
    versions = request_json(f"{CURSEFORGE}/game/versions", headers)
    type_slugs = {version_type["id"]: version_type["slug"] for version_type in types}
    if artifact.loader == "paper":
        # /game/versions uses type 1 for Bukkit even when /game/version-types omits it.
        type_slugs.setdefault(1, "bukkit")
        project = CURSEFORGE_PAPER_PROJECT_ID
        tags = [("bukkit", artifact.minecraft)]
    else:
        project = CURSEFORGE_MOD_PROJECT_ID
        tags = [
            ("minecraft", artifact.minecraft),
            ("modloader", MOD_LOADERS[artifact.loader]),
            ("environment", "Client"),
            ("environment", "Server"),
            ("java", f"Java {artifact.java}"),
        ]
    version_ids = []
    for category, name in tags:
        matching_types = {
            type_id for type_id, slug in type_slugs.items()
            if slug == category or (category in ("minecraft", "bukkit") and slug.startswith(category + "-"))
        }
        named_tags = [row for row in versions if row["name"].casefold() == name.casefold()]
        matches = [row["id"] for row in named_tags if row["gameVersionTypeID"] in matching_types]
        if len(matches) != 1:
            options = [(row["id"], type_slugs.get(row["gameVersionTypeID"], row["gameVersionTypeID"])) for row in named_tags]
            raise ValueError(f"Expected one CurseForge {category} tag named {name!r}, found {len(matches)}. Catalog: {options}")
        version_ids.append(matches[0])

    metadata = {
        "displayName": artifact.name,
        "changelog": changelog,
        "changelogType": "markdown",
        "releaseType": channel,
        "isMarkedForManualRelease": False,
        "gameVersions": version_ids,
    }
    if artifact.fabric_api:
        metadata["relations"] = {"projects": [{"slug": "fabric-api", "type": "requiredDependency"}]}

    upload(f"{CURSEFORGE}/projects/{project}/upload-file", headers, path, "metadata", metadata)


def publish_modrinth(artifact, path, changelog, channel):
    project = setting("MODRINTH_PROJECT_ID")
    if not re.fullmatch(r"[A-Za-z0-9]+", project):
        raise ValueError("MODRINTH_PROJECT_ID must be the Modrinth project ID")
    headers = [f"Authorization: {setting('MODRINTH_TOKEN')}"]
    query = urlencode({"game_versions": json.dumps([artifact.minecraft]), "loaders": json.dumps([artifact.loader])})
    versions = request_json(f"{MODRINTH}/project/{project}/version?{query}", headers)
    for version in versions:
        if version["version_number"] != artifact.version:
            continue
        with path.open("rb") as file:
            sha512 = hashlib.file_digest(file, "sha512").hexdigest()
        if any(item["hashes"]["sha512"] == sha512 for item in version["files"]):
            print(f"{artifact.name} is already on Modrinth: {version['id']}")
            return
        raise ValueError(f"Modrinth version {artifact.version} already exists with a different JAR for "
                         f"{artifact.loader} {artifact.minecraft}")

    dependencies = []
    if artifact.fabric_api:
        versions = request_json(f"{MODRINTH}/project/fabric-api/version?{query}")
        matches = [item for item in versions if item["version_number"] == artifact.fabric_api]
        if len(matches) != 1:
            raise ValueError(f"Expected one Modrinth Fabric API release {artifact.fabric_api!r}, found {len(matches)}")
        dependency = matches[0]
        dependencies.append({
            "project_id": dependency["project_id"],
            "version_id": dependency["id"],
            "dependency_type": "required",
        })

    upload(f"{MODRINTH}/version", headers, path, "data", {
        "project_id": project,
        "name": f"Portalix v{artifact.version}",
        "version_number": artifact.version,
        "version_type": channel,
        "changelog": changelog,
        "loaders": [artifact.loader],
        "game_versions": [artifact.minecraft],
        "environment": "dedicated_server_only" if artifact.loader == "paper" else "client_and_server",
        "dependencies": dependencies,
        "featured": False,
        "file_parts": ["file"],
        "primary_file": "file",
    })


def release_info():
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text(encoding="utf-8"))
    if "release" in event:
        return event["release"]

    tag = quote(setting("RELEASE_TAG"), safe="")
    repository = setting("GITHUB_REPOSITORY")
    result = subprocess.run(["gh", "api", f"repos/{repository}/releases/tags/{tag}"],
                            capture_output=True, text=True, encoding="utf-8")
    if result.returncode:
        raise ValueError(f"Could not read the GitHub release: {result.stderr.strip()}")
    release = json.loads(result.stdout)
    if release["draft"]:
        raise ValueError("Publish the GitHub release before uploading its JARs")
    return release


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=("plan", "curseforge", "modrinth"))
    args = parser.parse_args()

    source = Path(os.environ.get("RELEASE_SOURCE", ROOT))
    release = release_info()
    jars = release_jars(release, source)
    digests = {name: artifact.digest for name, artifact in jars.items()}
    if args.command != "plan" and digests != json.loads(setting("EXPECTED_DIGESTS")):
        raise ValueError("The GitHub release JARs changed after preparation")

    start = os.environ.get("CURSEFORGE_START_AT")
    artifacts = sorted(jars.values(), key=upload_order)
    if start and start not in jars:
        raise ValueError(f"Cannot resume CurseForge upload: {start} is not a release JAR")
    if args.command == "curseforge":
        # Finish the mod project before starting the separate plugin project.
        artifacts.sort(key=lambda jar: jar.loader == "paper")
        if start:
            artifacts = artifacts[artifacts.index(jars[start]):]

    with tempfile.TemporaryDirectory() as temp:
        directory = Path(temp)
        if args.command == "plan":
            download_release_jars(release["tag_name"], jars.values(), directory)
            print(json.dumps(digests))
            return

        download_release_jars(release["tag_name"], artifacts, directory)
        changelog = release["body"] or ""
        channel = "beta" if release["prerelease"] else "release"
        publish = publish_curseforge if args.command == "curseforge" else publish_modrinth
        for artifact in artifacts:
            print(f"Publishing {artifact.name} to {args.command}", flush=True)
            publish(artifact, directory / artifact.name, changelog, channel)


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, KeyError, OSError, ValueError) as error:
        raise SystemExit(str(error)) from error
