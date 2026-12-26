package dev.portalix.client.compat.minecraft;

import dev.portalix.compat.minecraft.ChunkPositions;
import dev.portalix.compat.minecraft.LevelHeights;
import dev.portalix.portal.audio.PortalSoundPropagation;
import dev.portalix.sound.SoundAttenuation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MinecraftSoundOcclusion implements PortalSoundPropagation.Transmission {
  private final ClientLevel level;
  private final @Nullable Entity listener;
  private SoundColumns.@Nullable Snapshot columns;

  private MinecraftSoundOcclusion(ClientLevel level, @Nullable Entity listener) {
    this.level = level;
    this.listener = listener;
  }

  static PortalSoundPropagation.Transmission prepare() {
    var client = Minecraft.getInstance();
    return client.level == null ? (start, end, radius) -> 1
        : new MinecraftSoundOcclusion(client.level, client.player);
  }

  public static double transmission(Vec3 start, Vec3 end, double sourceRadius) {
    return prepare().gain(start, end, sourceRadius);
  }

  @Override
  public double gain(Vec3 start, Vec3 end, double sourceRadius) {
    var emitter = BlockPos.containing(end);
    double steps = Math.abs(end.x - start.x) + Math.abs(end.y - start.y)
        + Math.abs(end.z - start.z) + 2 * sourceRadius;
    var source = level.getChunkSource();
    SoundColumns.Snapshot chunks = null;
    if (steps > source.getLoadedChunksCount()) {
      if (columns == null)
        columns = ((MinecraftPortalChunks.Access) source).portalix$chunks().soundColumns();
      chunks = columns;
    }
    if (clear(start, end, emitter, chunks)) return 1;
    if (sourceRadius <= 0) return SoundAttenuation.occlusionGain(4);
    var direction = start.subtract(end).normalize();
    double horizontal = Math.hypot(direction.x, direction.z);
    var right = horizontal == 0 ? new Vec3(0, 0, 1)
        : new Vec3(-direction.z / horizontal, 0, direction.x / horizontal);
    var up = right.cross(direction);
    var first = right.add(up).normalize();
    // Sample below high emitters too, rather than placing both diagonals above their cover.
    if (end.y > start.y + 3.0) up = new Vec3(up.x, -up.y, up.z);
    var second = up.subtract(right).normalize();
    int obscured = 0;
    for (int band = 1; band <= 2; band++) {
      double radius = sourceRadius * band / 2;
      if (!clear(start, end.add(first.scale(radius)), emitter, chunks)) obscured++;
      if (!clear(start, end.add(second.scale(radius)), emitter, chunks)) obscured++;
    }
    return SoundAttenuation.occlusionGain(obscured);
  }

  private boolean clear(Vec3 start, Vec3 end, BlockPos emitter,
      SoundColumns.@Nullable Snapshot chunks) {
    var context = new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, listener);
    if (chunks == null) return clear(start, end, emitter, context, null);
    var ray = new SoundColumnRay(start, end, LevelHeights.minY(level), LevelHeights.maxY(level) + 1);
    return chunks.clear(ray, (x, z, from, to) ->
        clear(from, to, emitter, context, level.getChunkSource().getChunk(x, z, false)));
  }

  private boolean clear(Vec3 start, Vec3 end, BlockPos emitter, ClipContext context, @Nullable LevelChunk chunk) {
    return BlockGetter.traverseBlocks(start, end, context, (ray, pos) -> {
      // A sound emitted inside a solid block must not be occluded by that block itself.
      if (pos.equals(emitter)) return null;
      // Traversal expands both ends slightly and may visit a neighboring column.
      var state = chunk != null && ChunkPositions.pack(pos) == ChunkPositions.pack(chunk.getPos())
          && pos.getY() >= LevelHeights.minY(level) && pos.getY() <= LevelHeights.maxY(level)
          ? chunk.getBlockState(pos) : level.getBlockState(pos);
      var shape = ray.getBlockShape(state, level, pos);
      return level.clipWithInteractionOverride(start, end, pos, shape, state) == null ? null : false;
    }, ray -> true);
  }
}
