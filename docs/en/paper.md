[Русский](../ru/paper.md) | **English**

# Paper server

Portalix has a Paper server version. Players still need the matching Portalix client mod on Fabric or NeoForge. On Fabric, install Fabric API too. Use matching Minecraft and Portalix versions on the server and clients.

## Requirements and compatibility

Use Horizon `1.0.0+93` and Java 25. Choose the Paper build for your Minecraft version.

| Minecraft | Paper build | Clients with Portalix |
| --- | --- | --- |
| 26.4.1 | 93 (beta) | Fabric |
| 26.3 | 278 | Fabric, NeoForge |
| 26.2 | 135 | Fabric, NeoForge |
| 26.1.2 | 74 | Fabric, NeoForge |
| 1.21.11 | 133 | Fabric, NeoForge |
| 1.21.1 | 133 | Fabric, NeoForge |

## Installation

1. Place [Paper](https://papermc.io/downloads/paper) and [Horizon](https://github.com/CraftCanvasMC/Horizon#readme) in the server directory. Name the files `server.jar` and `horizon.jar`, respectively.
2. Copy the `Portalix-paper-*.jar` build for your Minecraft version into `plugins`.
3. From the server directory, run `java -jar horizon.jar --nogui` with Java 25.
