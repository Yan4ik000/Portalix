[Русский](../ru/compatibility.md) | **English** · [Mod overview](../../README.md) · [Features](features.md)

# Mod compatibility

| Mod | Support | Description |
| --- | --- | --- |
| **Sodium** | Built-in support | Portalix renders terrain and translucent blocks from the viewpoint of each portal. |
| **Iris** | Built-in support | Shaders and shadows apply to the world on the other side. |
| **AsyncParticles** | Built-in support | Smoke, sparks, and other particles face the correct way when viewed through a portal. |
| **Entity Culling** | Built-in support | Mobs and chests stay visible through portals even when a wall blocks your direct view. |
| **C2ME** | Built-in support | Portalix refreshes the view through a portal when chunks reload. |
| **Lithium** | Built-in support | Portalix accounts for how Lithium tracks block changes and finds targets for projectiles. |
| **Mod Menu** | Built-in support | On Fabric, the mod list opens Portalix settings. |
| **Dynamic FPS** | No known conflicts | |
| **Krypton** | No known conflicts | |
| **ModernFix** | No known conflicts | |
| **FerriteCore** | No known conflicts | |
| **ImmediatelyFast** | No known conflicts | |
| **Hold My Items** | No known conflicts | |
| **LambDynamicLights** | No known conflicts | |
| **Sound Physics Remastered** | No known conflicts | |
| **Zoomify** | No known conflicts | |
| **Polydium** | Version limit | On Fabric, Portalix blocks Polydium versions below 1.4.46. |

On Minecraft 26.3, shaders through portals on Vulkan require a version of Iris with native Vulkan support. If your version lacks it, use OpenGL.

## Mod versions

`+` marks the minimum version for the available loaders. Versions without `+` were tested on Fabric. Portalix supports only stable releases of Sodium.

| Mod / Minecraft | 26.4.1 (Fabric) | 26.3 | 26.2 | 26.1.2 | 1.21.11 | 1.21.1 |
| --- | --- | --- | --- | --- | --- | --- |
| **Sodium** | 0.9.4+ | 0.9.2+ | 0.9.0+ | 0.8.12+ | 0.8.12+ | 0.6.9+ |
| **Iris** | 1.12.5+ | 1.11.5+ | 1.11.0+ | 1.10.9+ | 1.10.7+ | 1.8.7+ |
| **AsyncParticles** | 26.4.5.1-alpha.2 | 26.3.2.3 | 26.2.2.13 | 26.1.2.10 | 21.11.2.8 | 21.1.4.14 |
| **Entity Culling** | 1.12.3 | 1.12.3 | 1.12.3 | 1.12.3 | 1.12.3 | 1.12.3 |
| **C2ME** | 0.4.2-alpha.0.175 | 0.4.2-alpha.0.126 | 0.4.2-alpha.0.73 | 0.4.0-alpha.0.78 | 0.4.0-alpha.0.28 | 0.4.0-alpha.0.30 |
| **Lithium** | 0.27.1 | 0.26.6 | 0.25.3 | 0.24.7 | 0.21.4 | 0.15.4 |
| **Mod Menu** | 22.0.0-rc.3 | 21.0.3 | 20.0.5 | 18.0.2 | 17.0.1 | 11.0.5 |

On Minecraft 26.4.1, Lithium 0.27.1 requires Fabric Loader 0.20.1 or later.

Portalix checks **AsyncParticles** at startup. If the installed version is incompatible, Portalix disables only its support for GPU particles from that mod.
