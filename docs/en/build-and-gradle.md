[Русский](../ru/build-and-gradle.md) | **English**

# Build and Gradle

## Prerequisites

- **JDK 25** - runs Gradle and builds `26.1.2`, `26.2`, and `26.3`.
- **JDK 21** - additionally required for building `1.21.1` and `1.21.11`.

Gradle locates installed JDKs through `JAVA_HOME`, `JAVA_21_HOME`, and `JAVA_25_HOME` (configured in `gradle.properties`).

## Common Commands

By default, tasks target `default_minecraft_version` (currently `26.3`).

| Command | Purpose |
| --- | --- |
| `./gradlew build` | Build Fabric and NeoForge for all supported Minecraft versions |
| `./gradlew build -PmcVersion=26.2` | Build both loaders for `26.2` only |
| `./gradlew :fabric:build -PmcVersion=26.3` | Build Fabric only for `26.3` |
| `./gradlew :neoforge:build -PmcVersion=26.3` | Build NeoForge only for `26.3` |
| `./gradlew build26.3` | Dedicated build task for a specific version (generated for each folder in `versions/`) |
| `./gradlew test -PmcVersion=26.3` | Run unit tests on both `:fabric:test` and `:neoforge:test` |
| `./gradlew clean -PmcVersion=26.3` | Clean build outputs for the specified version |
| `./gradlew sourceOrigins -PsourceFile=...` | Show which directory and version supply a file |

Release JARs are copied to `common/build/libs/`. Older JARs with a different version number for the same loader and Minecraft version are removed automatically.

## Custom Gradle Wrapper (`PortalixGradle.java`)

In `gradle/wrapper/PortalixGradle.java`, the launcher injects `--project-cache-dir=.gradle/minecraft/<version>` before invoking `GradleWrapperMain`.

Gradle opens its task execution cache before `settings.gradle` and `build.gradle` execute. Building different Minecraft versions through a single shared `.gradle/` directory causes cache conflicts and overwritten outputs.

`settings.gradle` enforces this: running Gradle outside the wrapper without `--project-cache-dir`, or passing a cache directory for another version, stops the build with an error.

When `./gradlew build` builds all versions in one invocation, non-current versions are launched in nested Gradle processes via `JavaExec` with the matching `--project-cache-dir` and `-PmcVersion=<target>`.

## How `versions/` and Links Work

Source resolution for the active Minecraft version is implemented in `gradle/minecraft-sources.gradle`:

- A directory under `versions/<name>` is treated as a supported Minecraft version if it contains `gradle.properties`.
- `versions/<version>/gradle.properties` defines `java_version` (if different from the default), `minecraft_remap` (`true` for `1.21.1` and `1.21.11`, `false` for `26.x`), and versions of Fabric Loader, Fabric API, NeoForge, Sodium, Iris, and AsyncParticles.
- When a file in a newer version is identical to an older one, it uses a direct relative link to the **original** file in the earlier version (chained links are disallowed).
- On Windows checkouts with `core.symlinks=false`, Git writes plain text files containing only the relative path (`../...`) instead of symlinks. The script handles this with the `resolveMinecraftSources` task, staging a resolved copy under `build/<version>/resolved-sources` without modifying the working tree.

Before moving or editing a file in `versions/`, check which versions reference it:

```sh
./gradlew sourceOrigins -PsourceFile=MyClass.java
```

Without `-PmcVersion`, it compares all versions (`original` or `26.3 -> 26.2`). With `-PmcVersion=26.3`, it prints the exact inputs for that version and all versions linked to the same file.

## Mixin Config Generation

During `processResources`, `build.gradle` expands templates inside `fabric.mod.json`, `META-INF/neoforge.mods.toml`, and `*.mixins.json`:

- `compat-mixins.json` - compatibility mixin groups.
- `client-mixins.json` - client mixin list. When formatted as a map, entries are inserted after anchors in `client-mixins-base.json`. When formatted as a plain list (for older versions with significantly different renderers), it replaces the entire list.

Duplicate entries and unknown anchors fail the build.

## The `common` Module and JARs

`common` compiles shared code and contracts, with its own `jar` and `remapJar` tasks disabled. Final archives are produced by `:fabric` and `:neoforge`.

On `1.21.1` and `1.21.11` (`minecraft_remap=true`), Fabric produces its release JAR via `remapJar`; on `26.x` it uses `jar`. NeoForge always uses `jar`.

Fabric sorts `Fabric-Loom-Client-Only-Entries` in `META-INF/MANIFEST.MF` after packaging for reproducible builds (together with `reproducibleFileOrder = true` and `preserveFileTimestamps = false`).

## Sodium and Iris Adapters (`gradle/render-compat.gradle`)

Because Sodium and Iris change internal APIs between versions, not all code in `common/src/compat` can be compiled against a single dependency version.

`gradle/render-compat.gradle` excludes those files from `compileClientJava` and compiles them in separate tasks against the matching dependency version (`sodiumRegionArena`, `sodiumAsyncMap`, `sodiumSectionCollectors`, `irisNativeBackend`), then adds the compiled classes back to `client` output.

On NeoForge, Sodium 0.7+ stores its main classes inside a nested JarJar archive (jar-in-jar declared in `META-INF/jarjar/metadata.json`), so `neoforge/build.gradle` uses `extractSodiumCompileJar` to extract `net.caffeinemc:neoforge` into `build/.../compile-libraries/`. Sodium 0.6 keeps them in the outer JAR and is used directly.

## Release JAR Signing (`gradle/signing.gradle`)

If `signing.properties` is present in the repository root, release JARs are signed using `jarsigner` (`SHA256withRSA` / `SHA-256`) and immediately verified with `-verify -strict`.

`signing.properties` requires three keys:
- `storeFile` - path to the keystore.
- `passwordFile` - path to the password file.
- `alias` - key alias.

Without `signing.properties`, signing is skipped, so normal local builds require no extra setup. Build caching is disabled for signed archives so local credentials are not cached.
