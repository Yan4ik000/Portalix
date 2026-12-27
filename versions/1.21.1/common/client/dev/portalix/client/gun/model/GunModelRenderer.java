package dev.portalix.client.gun.model;

import static dev.portalix.client.gun.model.GunVertexSkinning.AXIS_TO_MODEL;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.iris.IrisDrawContext;
import dev.portalix.client.compat.iris.IrisShaders;
import dev.portalix.client.gun.model.GunMaterialTypes.Kind;
import dev.portalix.client.platform.ClientPlatform;
import dev.portalix.client.render.PortalRenderQueue;
import dev.portalix.item.PortalGunVariant;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public final class GunModelRenderer {
  private static final String TEXTURE_DIRECTORY = "textures/model/";
  private final Matrix4f rigidTransform = new Matrix4f();
  private final List<PreparedGroup> groups;
  private final boolean world;
  private final GunModel model;
  private final Map<GunModelAsset.Group, SkinnedGroup> skinned = new IdentityHashMap<>();

  GunModelRenderer(GunModel model, List<GunModelAsset.Group> sourceGroups) {
    this.model = model;
    this.groups = sourceGroups.stream().map(PreparedGroup::new).toList();
    this.world = model.world;
  }

  void warmup(Matrix4f[] matrices) {
    var textures = Minecraft.getInstance().getTextureManager();
    for (PreparedGroup group : groups) {
      var vertices = group.bone >= 0 ? group.rigidVertices : skin(group.skinnedGroup, matrices);
      group.gpu.upload(vertices);
      group.mirroredGpu.upload(vertices);
      for (PortalGunVariant variant : PortalGunVariant.values()) {
        if (group.requiresPotato && variant != PortalGunVariant.STANDARD) continue;
        for (int pass = 0; pass < group.passCount(); pass++) {
          textures.getTexture(group.textureForPass(pass, variant));
        }
      }
    }
  }

  void warmupActiveShaders(Matrix4f[] matrices) {
    if (!IrisShaders.active()) return;
    try (var shaders = new GunShaderWarmup()) {
      for (var group : groups) {
        var vertices = group.bone >= 0 ? group.rigidVertices : skin(group.skinnedGroup, matrices);
        shaders.upload(group, vertices, world);
      }
    }
  }

  public void submit(
      PoseStack pose,
      PortalRenderQueue collector,
      Matrix4f[] matrices,
      int light,
      boolean icon,
      PortalGunVariant variant,
      boolean potato,
      int indicator) {
    // GUI items share the same world model, but every pass uses the icon projection.
    var shaders = icon ? null : IrisDrawContext.capture();
    for (PreparedGroup prepared : this.groups) {
      if (prepared.requiresPotato && !potato) continue;
      pose.pushPose();
      if (prepared.bone >= 0) {
        rigidTransform.set(AXIS_TO_MODEL).mul(matrices[prepared.bone]).mul(AXIS_TO_MODEL);
        pose.mulPose(rigidTransform);
      }
      boolean mirrored = pose.last().pose().determinant() < 0.0F;
      for (int passIndex = 0; passIndex < prepared.passCount(); passIndex++) {
        GunMaterialTypes pass = prepared.pass(passIndex, icon, world, variant);
        GunMeshFeatureRenderer.SurfaceLight surfaceLight = null;
        if (indicator != 0 && passIndex == 0 && !icon && prepared.skinTexture != null) {
          var origin = model.indicatorOrigin(prepared.bone);
          if (origin != null) {
            surfaceLight = new GunMeshFeatureRenderer.SurfaceLight(
                origin, indicator);
          }
        }
        GunModel.PoseLease lease =
            prepared.bone >= 0 ? GunModel.PoseLease.IMMUTABLE : model.retain(matrices);
        try {
          collector.submit(
              pass.blending()
                  ? ClientPlatform.Phase.TRANSLUCENT_CUSTOM_GEOMETRY
                  : ClientPlatform.Phase.SOLID,
              new GunMeshFeatureRenderer.Submit(
                  new Matrix4f(pose.last().pose()),
                  pass,
                  prepared.gpu(mirrored),
                  prepared.bone >= 0
                      ? () -> prepared.rigidVertices
                      : () -> this.skin(prepared.skinnedGroup, matrices),
                  light,
                  lease,
                  shaders,
                  surfaceLight));
        } catch (RuntimeException | Error failure) {
          lease.close();
          throw failure;
        }
      }
      pose.popPose();
    }
  }

  static final class PreparedGroup {
    final GunModelAsset.Group skinnedGroup;
    final String skinTexture;
    final GunModelAsset.MaterialMode mode;
    final ResourceLocation baseTexture;
    final int bone;
    final boolean requiresPotato;
    final GunMeshVertices rigidVertices;
    final GunMaterialTypes[] passes = new GunMaterialTypes[PortalGunVariant.values().length * 4];
    final GunMeshFeatureRenderer.Geometry gpu = new GunMeshFeatureRenderer.Geometry(false);
    final GunMeshFeatureRenderer.Geometry mirroredGpu = new GunMeshFeatureRenderer.Geometry(true);

    GunMeshFeatureRenderer.Geometry gpu(boolean mirrored) {
      return mirrored ? mirroredGpu : gpu;
    }

    PreparedGroup(GunModelAsset.Group group) {
      this.bone = group.bone();
      this.skinnedGroup = bone < 0 ? group : null;
      String material = group.material();
      String textureName = group.texture();
      this.skinTexture =
          material.equals("v_portal_gun") || material.equals("w_portal_gun") ? textureName : null;
      this.mode = group.mode();
      this.baseTexture = PortalixMod.id(TEXTURE_DIRECTORY + textureName + ".png");
      this.requiresPotato = material.toLowerCase(Locale.ROOT).contains("potat");
      if (bone >= 0) {
        rigidVertices = new GunMeshVertices(group);
        Matrix4f[] identity = new Matrix4f[bone + 1];
        identity[bone] = new Matrix4f();
        GunVertexSkinning.skin(group.vertices(), identity, rigidVertices.values);
      } else rigidVertices = null;
    }

    GunMaterialTypes pass(int index, boolean asIcon, boolean world, PortalGunVariant variant) {
      int key = variant.ordinal() * 4 + (asIcon ? 2 : 0) + index;
      if (passes[key] == null) passes[key] = createPass(index, asIcon, world, textureForPass(index, variant));
      return passes[key];
    }

    int passCount() {
      return mode == GunModelAsset.MaterialMode.SELF_ILLUMINATED ? 2 : 1;
    }

    ResourceLocation textureForPass(int index, PortalGunVariant variant) {
      ResourceLocation selected = baseTexture;
      if (skinTexture != null && !variant.skin().isEmpty())
        selected = PortalixMod.id(TEXTURE_DIRECTORY + skinTexture + variant.skin() + ".png");
      return index == 0 && mode != GunModelAsset.MaterialMode.ADDITIVE
          ? GunOpaqueTexture.of(selected) : selected;
    }

    private GunMaterialTypes createPass(int index, boolean asIcon, boolean world, ResourceLocation texture) {
      Kind kind;
      if (index == 1) kind = Kind.EMISSIVE;
      else if (mode == GunModelAsset.MaterialMode.ADDITIVE) kind = Kind.ADDITIVE;
      else if (asIcon) kind = Kind.ICON;
      else kind = world ? Kind.WORLD : Kind.HAND;
      return new GunMaterialTypes(texture, kind);
    }
  }

  void close() {
    for (PreparedGroup group : groups) {
      group.gpu.close();
      group.mirroredGpu.close();
    }
  }

  private GunMeshVertices skin(GunModelAsset.Group group, Matrix4f[] matrices) {
    SkinnedGroup result = this.skinned.computeIfAbsent(group, SkinnedGroup::new);
    long revision = this.model.revision(matrices);
    if (result.matrices != matrices || result.revision != revision) {
      GunVertexSkinning.skin(group.vertices(), matrices, result.vertices.values);
      result.vertices.revision++;
      result.matrices = matrices;
      result.revision = revision;
    }

    return result.vertices;
  }

  private static final class SkinnedGroup {
    final GunMeshVertices vertices;
    Matrix4f[] matrices;
    long revision = -1;

    SkinnedGroup(GunModelAsset.Group group) {
      this.vertices = new GunMeshVertices(group);
    }
  }
}
