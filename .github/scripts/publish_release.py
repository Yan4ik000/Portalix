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
CURSEFORGE_PROJECT_ID = 1786970
MODRINTH = "https://api.modrinth.com/v2"
USER_AGENT = "Yan4ik000/Portalix release publisher (https://github.com/Yan4ik000/Portalix)"
LOADER_NAMES = {"fabric": "Fabric", "neoforge": "NeoForge"}
RELEASE_JAR_NAME = re.compile(r"Portalix-(fabric|neoforge)-([0-9][A-Za-z0-9.-]*)-([0-9]+(?:\.[0-9]+)+)\.jar")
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
    loader_version: str
    fabric_api: str | None
    fabric_api_min: str | None
    size: int
    digest: str

    def validate(self, path):
        if path.stat().st_size != self.size:
            raise ValueError(f"{self.name}: size differs from the GitHub release asset")
        with path.open("rb") as file:
            sha256 = hashlib.file_digest(file, "sha256").hexdigest()
        if self.digest != f"sha256:{sha256}":
            raise ValueError(f"{self.name}: SHA-256 differs from the GitHub release asset")

        with ZipFile(path) as jar:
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
                raise ValueError(f"{self.name}: mod metadata differs from the release configuration")

            class_name = "dev/portalix/PortalixMod.class"
            if jar.namelist().count(class_name) != 1:
                raise ValueError(f"{self.name}: expected one {class_name}")
            with jar.open(class_name) as class_file:
                header = class_file.read(8)
            if len(header) != 8 or header[:4] != b"\xca\xfe\xba\xbe" or int.from_bytes(header[6:8], "big") != self.java + 44:
                raise ValueError(f"{self.name}: expected Java {self.java} bytecode")


def read_manifest(jar, name):
    if jar.namelist().count(name) != 1:
        raise ValueError(f"{jar.filename}: expected one {name}")
    with jar.open(name) as file:
        limit = 64 * 1024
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
        java = int(gradle_property(properties, "java_version", default_java))
        loader_key = "loader_min_version" if loader == "fabric" else "neoforge_min_version"
        loader_version = gradle_property(properties, loader_key, None)
        if loader_version is None:
            loader_version = gradle_property(properties, "loader_version" if loader == "fabric" else "neoforge_version")
        fabric_api = gradle_property(properties, "fabric_api_version") if loader == "fabric" else None
        fabric_api_min = None
        if loader == "fabric":
            fabric_api_min = gradle_property(properties, "fabric_api_min_version", fabric_api.split("+", 1)[0])
        artifacts[name] = ReleaseJar(name, loader, minecraft, version, java, loader_version, fabric_api, fabric_api_min, size, digest)

    if not artifacts:
        raise ValueError("Attach the Portalix release JARs before publishing the GitHub release")
    return artifacts


def validate_release_jars(tag, artifacts):
    with tempfile.TemporaryDirectory() as directory:
        command = ["gh", "release", "download", "--repo", setting("GITHUB_REPOSITORY"), "--dir", directory]
        for name in artifacts:
            command.extend(("--pattern", name))
        result = subprocess.run(command + ["--", tag], capture_output=True, text=True, encoding="utf-8")
        if result.returncode:
            raise ValueError(f"Could not download the GitHub release JARs: {result.stderr.strip()}")
        for artifact in artifacts.values():
            artifact.validate(Path(directory) / artifact.name)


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
    tags = [
        ("minecraft", artifact.minecraft),
        ("modloader", LOADER_NAMES[artifact.loader]),
        ("environment", "Client"),
        ("environment", "Server"),
        ("java", f"Java {artifact.java}"),
    ]
    version_ids = []
    for category, name in tags:
        matching_types = {
            type_id for type_id, slug in type_slugs.items()
            if slug == category or (category == "minecraft" and slug.startswith("minecraft-"))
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

    upload(f"{CURSEFORGE}/projects/{CURSEFORGE_PROJECT_ID}/upload-file", headers, path, "metadata", metadata)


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
        "environment": "client_and_server",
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
    subparsers = parser.add_subparsers(dest="command", required=True)
    subparsers.add_parser("plan")
    for platform in ("curseforge", "modrinth"):
        upload_parser = subparsers.add_parser(platform)
        upload_parser.add_argument("path", type=Path)
        upload_parser.add_argument("--expected-digest", required=True)
    args = parser.parse_args()

    source = Path(os.environ.get("RELEASE_SOURCE", ROOT))
    release = release_info()
    artifacts = release_jars(release, source)
    if args.command == "plan":
        validate_release_jars(release["tag_name"], artifacts)
        print(json.dumps([{"name": artifact.name, "digest": artifact.digest} for artifact in artifacts.values()]))
        return

    artifact = artifacts.get(args.path.name)
    if artifact is None or artifact.digest != args.expected_digest:
        raise ValueError(f"{args.path.name}: the GitHub release asset changed after preparation")
    artifact.validate(args.path)
    changelog = release["body"] or ""
    channel = "beta" if release["prerelease"] else "release"

    if args.command == "curseforge":
        publish_curseforge(artifact, args.path, changelog, channel)
    else:
        publish_modrinth(artifact, args.path, changelog, channel)


if __name__ == "__main__":
    try:
        main()
    except (BadZipFile, KeyError, OSError, ValueError) as error:
        raise SystemExit(str(error)) from error
