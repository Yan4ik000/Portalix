[Русский](../ru/architecture.md) | **English**

# Architecture

Portalix builds for both Fabric and NeoForge across multiple Minecraft versions (`26.3`, `26.2`, `26.1.2`, `1.21.11`, `1.21.1`). To avoid duplicating code for each version, shared logic lives in `common`, while loader-specific and version-specific code is separated into its own layers.

```mermaid
flowchart TD
    CommonMain["common/src/main (shared logic and server)"]
    CommonClient["common/src/client (rendering, camera, input, audio)"]
    CommonCompat["common/src/compat (Sodium, Iris, AsyncParticles)"]
    Versions["versions/&lt;version&gt; (per-MC differences)"]
    Fabric["fabric/ (Fabric entrypoints and code)"]
    NeoForge["neoforge/ (NeoForge entrypoints and code)"]

    CommonMain --> Fabric
    CommonClient --> Fabric
    CommonCompat --> Fabric
    Versions --> Fabric

    CommonMain --> NeoForge
    CommonClient --> NeoForge
    CommonCompat --> NeoForge
    Versions --> NeoForge
```

## Top-Level Directories

- `common/src/main` - shared gameplay logic, traversal physics, server side, networking, resources, commands.
- `common/src/client` - client side: input, camera, portal rendering, gun, particles, audio, settings screen.
- `common/src/compat` - integrations with other mods (`sodium`, `iris`, `asyncparticles`).
- `common/src/test` - standard JUnit tests without launching the game.
- `common/src/gameTest` - in-game scenes for automated testing in a Minecraft client.
- `fabric/` and `neoforge/` - loader-specific code (entrypoints, networking, registries, access wideners/transformers, loader mixins).
- `versions/<version>/` - overrides and extra files for a specific Minecraft version. Paths mirror the module layout (`versions/26.3/common/main/...`, `versions/26.3/fabric/client/...`, etc.).
- `gradle/` - build scripts split out from `build.gradle`.

## Inside `common/src/main/dev/portalix`

- `api/` - shared contracts between subsystems.
- `portal/` - core portal mechanics:
  - `geometry/` - coordinates, planes, and transforms between entry and exit portals.
  - `placement/` - surface checks and portal placement.
  - `physics/` - exit momentum, gravity, and launch physics.
  - `traversal/` - moving entities and players through a portal.
  - `camera/` - camera pose and transition calculations.
  - `audio/` - sound propagation through portals.
  - `query/` - portal lookups and checks.
- `carry/` - picking up, carrying, and throwing objects with the gun.
- `gun/` - portal gun logic (shots, rays, muzzle position).
- `item/` - items.
- `world/` - chunk handling, tracking, and world snapshots.
- `network/` - packets and serialization between client and server.
- `server/` - server queues, view limits, and `/portalix` access commands.
- `platform/` - abstractions over Fabric and NeoForge differences.
- `resource/` - resource loading and validation.
- `sound/` - shared sound data.
- `compat/` - shared (not client-only) compatibility code.
- `mixin/` - server and shared mixins.

## Inside `common/src/client/dev/portalix/client`

- `portal/` - client-side portal rendering and audio:
  - `scene/` - additional portal views, projections, and recursion.
  - `render/` - drawing the portal itself.
  - `terrain/` - preparing and rendering chunks around portal exits.
  - `clip/` - geometry clipping against the portal plane.
  - `entity/` - entities visible through or crossing a portal.
  - `camera/` - client camera and transition smoothing.
  - `audio/` - positional sound and occlusion.
- `carry/` - client-side prediction and smoothing for carried entities (including correction and rollback under latency).
- `gun/` - gun model, animations, sounds, and effects.
- `render/` - shared rendering utilities and components.
- `particle/` - portal and effect particles.
- `world/` - client world state.
- `config/` - Portalix settings screen.
- `compat/` - client-side compatibility code.
- `mixin/` - client mixins.

Separately, `common/src/compat/dev/portalix/client/compat` contains adapters for `sodium/`, `iris/`, and `asyncparticles/`. See [Build and Gradle](build-and-gradle.md) for how they are compiled.

## The `versions/` Rule

Files in `versions/<version>` cannot share the same path as files in `common`, `fabric`, or `neoforge` - Gradle fails with `Duplicate source`. When a file differs between versions, the original stays in the earliest version that introduces it, and newer versions either provide their own implementation or link directly to that original with a relative link.

To check which file a version uses:

```sh
./gradlew sourceOrigins -PsourceFile=SomeClass.java
./gradlew sourceOrigins -PmcVersion=26.3 -PsourceFile=SomeClass.java
```

## Where to Start When Making Changes

- **Portal crossing, jitter, momentum** - `portal/traversal/`, `portal/physics/`, and client-side `client/portal/camera/`. If the issue only affects one MC version, check `sourceOrigins` first.
- **View through portals, visual artifacts, performance** - `client/portal/scene/`, `client/portal/render/`, `client/portal/terrain/`. If it only happens with Sodium or Iris, check `common/src/compat/dev/portalix/client/compat/`.
- **Carrying and throwing objects** - server side in `carry/`, client prediction and correction in `client/carry/`.
- **Latency, desync, packets** - `network/` and `server/`.
- **Commands and `/portalix` limits** - `server/` and `portalix-server.json` in the world folder.
- **Client and compatibility mixins** - listed in `client-mixins.json`, `client-mixins-base.json`, and `compat-mixins.json` for that version (see `sourceOrigins`).
