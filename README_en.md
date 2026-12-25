<p align="center">
  <a href="README.md">Русский</a> · <strong>English ✓</strong>
</p>

<p align="center">
  <img src="docs/media/Portalix-banner.webp" width="640" alt="Portalix">
</p>

<p align="center">
  A mod that adds a portal gun to Minecraft, like the one in <a href="https://store.steampowered.com/app/620/Portal_2/">Portal®</a>.
</p>
<p align="center">
  Right now this mod has the best portal system in Minecraft, from the view you get through a portal to the physics of moving through it and how seamless that feels.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Fabric-dbd0b4?style=flat-square" alt="Fabric">
  <img src="https://img.shields.io/badge/NeoForge-d7742f?style=flat-square" alt="NeoForge">
  <a href="https://github.com/Yan4ik000/Portalix/releases"><img src="https://img.shields.io/github/v/release/Yan4ik000/Portalix?label=Release&color=0aa8e8&style=flat-square" alt="Latest release"></a>
  <a href="https://modrinth.com/mod/portalix"><img src="https://img.shields.io/modrinth/dt/portalix?label=Modrinth&color=0f8741&style=flat-square" alt="Modrinth downloads"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/portalix"><img src="https://img.shields.io/curseforge/dt/1786970?label=CurseForge&color=f16436&style=flat-square" alt="CurseForge downloads"></a>
  <br>
  <sub>Supported Minecraft versions: 26.3 · 26.2 · 26.1.2 · 1.21.11 · 1.21.1</sub>
</p>

<p align="center">
  <a href="#installation">Installation</a> · <a href="#controls">Controls</a> · <a href="#building">Building</a> · <a href="#plans">Plans</a>
</p>

<p align="center">
  <img src="docs/media/portals.webp" width="640" alt="First-person view of a player opening two portals and walking through them">
</p>

---

> [!WARNING]
>
> FPS drops and/or freezes are likely on lower-end computers, especially in the following situations:
>
> - Using Iris shaders, especially when going through portals
> - Having many active portals in view

**Why does this happen?** To show the world through a portal, Minecraft renders it from another angle. The more portals you can see at once, including those visible through other portals, the more work Minecraft has to do. If shaders are enabled, Iris applies them to these additional views too.

Portalix also prepares chunks around portal exits for rendering. The mod spreads this work across frames, but it can still noticeably affect performance at longer view distances.

To reduce the load, lower the portal view distance or the recursive rendering depth in [Portalix settings](#settings).

## Compatibility

Portalix already supports the most popular optimization mods, but because it modifies many of Minecraft's subsystems, I can't guarantee compatibility with every optimization mod. If you encounter a bug or an incompatibility with another mod, open an issue in the Portalix GitHub repository.

For now, I strongly advise against using mods that render distant chunks with Level of Detail (LoD) techniques.

## Installation

Choose the JAR for your Minecraft version and mod loader. [Portalix releases](https://github.com/Yan4ik000/Portalix/releases)

| Minecraft | Fabric Loader | Fabric API (minimum) | NeoForge |
| --- | --- | --- | --- |
| 26.3 | 0.20.1+ | 0.163.0+26.3 | 26.3.0.115+ |
| 26.2 | 0.19.5+ | 0.156.0+26.2 | 26.2.0.93+ |
| 26.1.2 | 0.19.5+ | 0.153.0+26.1.2 | 26.1.2.129+ |

<details>
  <summary>Previous versions (1.21.11, 1.21.1)</summary>

| Minecraft | Fabric Loader | Fabric API (minimum) | NeoForge |
| --- | --- | --- | --- |
| 1.21.11 | 0.19.5+ | 0.141.1+1.21.11 | 21.11.48+ |
| 1.21.1 | 0.19.3+ | 0.116.16+1.21.1 | 21.1.264+ |

</details>
<br>

Put the JAR in `mods` on both the client and server. On Fabric, add Fabric API too. The Portalix version must match on the client and server.

## Controls

| Key | Action |
| --- | --- |
| Left mouse button | Create the first portal / throw object |
| Right mouse button | Create the second portal / release object |
| F | Pick up / release object |
| R | Reset portals |

## Settings

Open Mods → Portalix → Configure. On Fabric, install [Mod Menu](https://modrinth.com/mod/modmenu) to access this screen. NeoForge has a built-in mod list.

You can turn off the crosshair and ambient portal sound, and adjust how far you can see through portals.

- **View distance** ranges from 4 to 32 chunks for your own portals and 2 to 16 for other players' portals. Both default to 8 chunks and are capped by Minecraft's render distance.
- **Recursion depth** ranges from 0 to 3. At 0, you can see through the first portal only. At 1 (the default), you can also see through a second portal inside the first.

Everyone can use the gun by default. Even if you restrict gun access, everyone can still walk through portals.

Run these commands as an operator or from the server console. The `/portalix limits` commands work only on dedicated servers. Limits take effect immediately and leave players' saved settings unchanged.

| Command | Action |
| --- | --- |
| `/portalix access mode restricted` | Allow only operators and allowlisted players to use the gun |
| `/portalix access mode all` | Allow everyone to use the gun |
| `/portalix access list` | Show the allowlist |
| `/portalix access add <player>` | Add a player to the allowlist |
| `/portalix access remove <name or UUID>` | Remove a player from the allowlist |
| `/portalix limits` | Show current limits |
| `/portalix limits own <4-32>` | Limit view distance through your own portals (chunks) |
| `/portalix limits other <2-16>` | Limit view distance through other players' portals (chunks) |
| `/portalix limits recursion <0-3>` | Limit recursion depth |

Portalix saves access rules and limits in `portalix-server.json` in the world folder. Stop the server before editing the file.

## Media

| Grabbing and throwing objects | Riding through a portal |
| --- | --- |
| <img src="docs/media/carry.webp" width="384" alt="A player picks up a creeper with the portal gun and launches it into the air"> | <img src="docs/media/rails.webp" width="384" alt="A minecart ride through portals seen from the rider's perspective and from above"> |

<h3 align="center">Well, have fun)</h3>

<p align="center">
  The portal gun is useful in many different scenarios, so use your imagination and do whatever you want.
</p>

<p align="center">
  <img src="docs/media/have-fun.webp" width="640" alt="A day and night cycle at a portal in the desert">
</p>

## Building

Run Gradle with JDK 25. Minecraft 1.21.1 and 1.21.11 also require JDK 21. Use `gradlew.bat` on Windows.

Run `./gradlew build` to build the mod for all supported Minecraft versions on Fabric and NeoForge. Use `-PmcVersion` to build a single version.

```sh
./gradlew build
./gradlew build -PmcVersion=26.3
./gradlew build -PmcVersion=26.2
./gradlew build -PmcVersion=26.1.2
./gradlew build -PmcVersion=1.21.11
./gradlew build -PmcVersion=1.21.1
```

JARs go to `common/build/libs/`. Use `:fabric:build` or `:neoforge:build` to build for one loader. These tasks and `clean` target one Minecraft version, defaulting to 26.3. Pass `-PmcVersion=26.2` or another version number to change it.

For details on the project structure, Gradle build, and tests, see the [developer documentation](docs/en/README.md).

## Plans

- Simplify the code to make updates and ports to other Minecraft versions easier
- Improve compatibility with other mods
- Port the mod to other Minecraft versions

## License

The project's original code is licensed under [PolyForm Perimeter 1.0.1](LICENSE.md).

Portalix includes [materials from Portal 2](common/src/main/resources/META-INF/THIRD_PARTY_NOTICES.md), some in modified form. Valve Corporation and its licensors retain their rights to the original materials. The license for Portalix's code does not cover those materials.
