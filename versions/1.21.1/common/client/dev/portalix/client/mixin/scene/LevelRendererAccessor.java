package dev.portalix.client.mixin.scene;

import com.mojang.blaze3d.vertex.VertexBuffer;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.SortedSet;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.server.level.BlockDestructionProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
  @Accessor("cullingFrustum")
  Frustum portalix$frustum();

  @Accessor("cullingFrustum")
  void portalix$frustum(Frustum frustum);

  @Accessor("visibleSections")
  ObjectArrayList<SectionRenderDispatcher.RenderSection> portalix$visibleSections();

  @Mutable
  @Accessor("visibleSections")
  void portalix$visibleSections(ObjectArrayList<SectionRenderDispatcher.RenderSection> sections);

  @Accessor("level")
  void portalix$level(ClientLevel level);

  @Accessor("lastViewDistance")
  void portalix$viewDistance(int distance);

  @Accessor("ticks")
  int portalix$ticks();

  @Accessor("ticks")
  void portalix$ticks(int ticks);

  @Accessor("globalBlockEntities")
  java.util.Set<net.minecraft.world.level.block.entity.BlockEntity> portalix$globalEntities();

  @Mutable
  @Accessor("globalBlockEntities")
  void portalix$globalEntities(java.util.Set<net.minecraft.world.level.block.entity.BlockEntity> entities);

  @Accessor("destructionProgress")
  Long2ObjectMap<SortedSet<BlockDestructionProgress>> portalix$destructionProgress();

  @Mutable
  @Accessor("destructionProgress")
  void portalix$destructionProgress(Long2ObjectMap<SortedSet<BlockDestructionProgress>> progress);

  @Invoker("setupRender")
  void portalix$cullTerrain(Camera camera, Frustum frustum, boolean captured, boolean spectator);

  @Invoker("compileSections")
  void portalix$compileSections(Camera camera);

  @Accessor("viewArea")
  ViewArea portalix$viewArea();

  @Accessor("viewArea")
  void portalix$viewArea(ViewArea area);

  @Accessor("sectionRenderDispatcher")
  void portalix$sections(SectionRenderDispatcher dispatcher);

  @Accessor("starBuffer")
  VertexBuffer portalix$stars();

  @Accessor("starBuffer")
  void portalix$stars(VertexBuffer buffer);

  @Accessor("skyBuffer")
  VertexBuffer portalix$sky();

  @Accessor("skyBuffer")
  void portalix$sky(VertexBuffer buffer);

  @Accessor("darkBuffer")
  VertexBuffer portalix$darkSky();

  @Accessor("darkBuffer")
  void portalix$darkSky(VertexBuffer buffer);

  @Accessor("cloudBuffer")
  VertexBuffer portalix$clouds();
}
