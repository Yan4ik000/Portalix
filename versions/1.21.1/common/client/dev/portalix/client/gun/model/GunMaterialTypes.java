package dev.portalix.client.gun.model;

import dev.portalix.client.render.PortalShader;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

record GunMaterialTypes(ResourceLocation texture, Kind kind) {
  enum Kind {
    HAND,
    WORLD,
    EMISSIVE,
    ADDITIVE,
    ICON
  }

  boolean blending() {
    return kind == Kind.EMISSIVE || kind == Kind.ADDITIVE;
  }

  PortalShader shader() {
    return switch (kind) {
      case HAND, WORLD -> PortalShader.Program.GUN.shader();
      case ICON -> PortalShader.Program.ICON.shader();
      case ADDITIVE, EMISSIVE -> PortalShader.Program.EMISSIVE.shader();
    };
  }

  RenderType irisType() {
    return switch (kind) {
      case HAND -> RenderType.entitySolid(texture);
      case WORLD -> RenderType.entityCutoutNoCull(texture);
      case ADDITIVE, EMISSIVE -> RenderType.eyes(texture);
      case ICON -> RenderType.entityTranslucentEmissive(texture);
    };
  }
}
