package dev.portalix.client.compat.minecraft;

import net.minecraft.client.renderer.LevelRenderer;

public interface SceneTransientBlocks {
  void portalix$terrainOwner(LevelRenderer owner);
  LevelRenderer portalix$terrainOwner();
  void portalix$clearTransientBlocks();
}
