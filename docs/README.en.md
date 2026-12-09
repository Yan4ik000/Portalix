<p align="center">
  <a href="../README.md">Русский</a> · <strong>English ✓</strong>
</p>

<p align="center">
  <img src="../common/src/main/resources/assets/portalix/icon.png" width="144" alt="Portalix">
</p>

<h1 align="center">Portalix</h1>

<p align="center">
  A mod that adds a portal gun to Minecraft, like the one in <a href="https://store.steampowered.com/app/620/Portal_2/">Portal®</a>.
</p>
<p align="center">
  Right now this mod has the best portal system in Minecraft, from the view you get through a portal to the physics of moving through it and how seamless that feels.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.11%20%2F%2026.1.2%20%2F%2026.2%20%2F%2026.3-0aa8e8?style=flat-square" alt="Minecraft 1.21.11 / 26.1.2 / 26.2 / 26.3">
  <img src="https://img.shields.io/badge/Fabric%20%2B%20NeoForge-ff6a00?style=flat-square" alt="Fabric + NeoForge">
  <img src="https://img.shields.io/badge/Status-Release-34C924?style=flat-square" alt="Release">
</p>

<p align="center">
  <a href="#installation">Installation</a> · <a href="#controls">Controls</a> · <a href="#building">Building</a> · <a href="TESTING.en.md">Tests</a> · <a href="#plans">Plans</a>
</p>

<p align="center">
  <img src="media/portals.gif" width="640" alt="Placing a portal pair and passing through it in first- and third-person views">
</p>

---

> [!WARNING]
>
> FPS drops and/or freezes are likely on lower-end computers, especially in the following situations:
>
> - Using Iris shaders, especially when going through portals
> - Having many active portals in view


## Compatibility

Portalix changes how many Minecraft subsystems work, so compatibility with optimization mods is not guaranteed. If you encounter a bug or an incompatibility with another mod, open an issue in the Portalix GitHub repository.

For now, I’d strongly advise against playing with mods that use Level of Detail (LoD) to render distant chunks.

## Installation

Choose the JAR for your Minecraft version and mod loader. [Portalix releases](https://github.com/Yan4ik000/Portalix/releases)

| Minecraft | Fabric Loader | Fabric API (minimum) | NeoForge |
| --- | --- | --- | --- |
| 1.21.11 | 0.19.5+ | 0.141.1+1.21.11 | 21.11.48+ |
| 26.1.2 | 0.19.5+ | 0.153.0+26.1.2 | 26.1.2.129+ |
| 26.2 | 0.19.5+ | 0.156.0+26.2 | 26.2.0.93+ |
| 26.3 | 0.20.1+ | 0.163.0+26.3 | 26.3.0.115+ |

Put the JAR in `mods` on both the client and server. On Fabric, add Fabric API too. The Portalix version must match on the client and server.

## Controls

| Key | Action |
| --- | --- |
| Left mouse button | Create the first portal / throw object |
| Right mouse button | Create the second portal / release object |
| F | Pick up / release object |
| R | Reset portals |

## Settings

On Fabric, open Mods → Portalix → Configure through [Mod Menu](https://modrinth.com/mod/modmenu). On NeoForge, use the built-in mod list. You can turn off the Portalix crosshair and ambient portal sound, and set separate view distances for your own portals and other players' portals. The view distance ranges from 4 to 64 chunks and defaults to 8. It is capped by Minecraft's render distance, taking server settings into account. The menu shows the current limit for both sliders. You can also set the recursive rendering depth, which controls how many layers of active portals you can see through a portal. It ranges from 0 to 3 and defaults to 1.

By default, every player may use the gun. Operators and the server console can change the policy and allowlist.

| Command | Action |
| --- | --- |
| `/portalix access mode restricted` | Allow operators and allowlisted players to use the gun |
| `/portalix access mode all` | Allow all players to use the gun |
| `/portalix access add <player>` | Add a player to the allowlist |
| `/portalix access remove <name or UUID>` | Remove a player from the allowlist |
| `/portalix access list` | Show the allowlist |

Rules are stored in `portalix-access.json` in the world folder. Every player can pass through open portals.

## Media

| Grabbing and throwing objects | Riding through a portal |
| --- | --- |
| <img src="media/carry.gif" width="400" alt="The gun lifts a chicken and throws it into the air"> | <img src="media/rails.gif" width="400" alt="A player rides a minecart through a portal"> |

### Well, have fun)

The portal gun is useful in many different scenarios, so use your imagination and do whatever you want

<p align="center">
  <img src="media/have-fun.gif" width="640" alt="Jumping from a height, launching out of a portal and landing with a water bucket">
</p>

## Building

Run Gradle with JDK 25. For Minecraft 1.21.11, also install JDK 21, which Gradle uses to compile and run the game. The `build` task builds the mod for both loaders. The default version is Minecraft 26.3. Use `gradlew.bat` on Windows.

```sh
./gradlew build
./gradlew build -PmcVersion=26.2
./gradlew build -PmcVersion=26.1.2
./gradlew build -PmcVersion=1.21.11
```

JARs go to `common/build/libs/`. To build for one loader, use `:fabric:build` or `:neoforge:build`.

`clean` removes the selected version's build output.

## Plans

- Simplify the code to make updates and ports to other Minecraft versions easier
- Improve compatibility with other mods
- Port the mod to other Minecraft versions

## License

The project's original code is licensed under [PolyForm Perimeter 1.0.1](../LICENSE.md).
