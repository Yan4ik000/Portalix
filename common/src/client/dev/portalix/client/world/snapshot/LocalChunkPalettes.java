package dev.portalix.client.world.snapshot;

import dev.portalix.compat.java.ScopedValue;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jspecify.annotations.Nullable;

/**
 * Coordinates zero-copy chunk palette sharing on integrated (memory) connections using three
 * scoped contexts:
 * <ol>
 *   <li>{@link #send}: active while the server sends a distant portal chunk.</li>
 *   <li>{@link #decode}: binds the captured {@link PaletteSnapshot} list from a
 *       {@link LocalPaletteBuffer} while decoding the packet.</li>
 *   <li>{@link #read}: feeds each section snapshot sequentially via {@link #next()} while
 *       installing section data into the client chunk.</li>
 * </ol>
 */
public final class LocalChunkPalettes {
  private static final ScopedValue<Boolean> SENDING = ScopedValue.newInstance();
  private static final ScopedValue<Reader> READING = ScopedValue.newInstance();
  private static final ScopedValue<List<@Nullable PaletteSnapshot<BlockState>>> DECODING =
      ScopedValue.newInstance();

  private LocalChunkPalettes() {}

  public static void send(Runnable action) {
    ScopedValue.where(SENDING, true).run(action);
  }

  @SuppressWarnings("unchecked")
  public static @Nullable List<@Nullable PaletteSnapshot<BlockState>> capture(LevelChunk chunk) {
    if (!SENDING.isBound() || !(chunk.getLevel() instanceof ServerLevel level)
        || !level.getServer().isSameThread()) return null;
    var sections = chunk.getSections();
    var snapshots = new ArrayList<@Nullable PaletteSnapshot<BlockState>>(sections.length);
    // Keep an entry for every section. A null slot is decoded by the original reader.
    for (var section : sections) {
      var states = section.getStates();
      snapshots.add(states.getClass() == PalettedContainer.class
          ? ((PaletteSnapshotAccess<BlockState>) states).portalix$packetSnapshot() : null);
    }
    return Collections.unmodifiableList(snapshots);
  }

  public static void decode(ByteBuf input, Runnable action) {
    if (input instanceof LocalPaletteBuffer local)
      ScopedValue.where(DECODING, local.palettes()).run(action);
    else action.run();
  }

  public static @Nullable List<@Nullable PaletteSnapshot<BlockState>> decoding() {
    return DECODING.isBound() ? DECODING.get() : null;
  }

  public static void read(ClientboundLevelChunkPacketData packet, Runnable action) {
    var snapshots = ((ChunkPaletteSnapshots) packet).portalix$palettes();
    if (snapshots == null) action.run();
    else ScopedValue.where(READING, new Reader(snapshots)).run(action);
  }

  public static @Nullable PaletteSnapshot<BlockState> next() {
    if (!READING.isBound()) return null;
    var reader = READING.get();
    return reader.index < reader.snapshots.size() ? reader.snapshots.get(reader.index++) : null;
  }

  private static final class Reader {
    final List<@Nullable PaletteSnapshot<BlockState>> snapshots;
    int index;

    Reader(List<@Nullable PaletteSnapshot<BlockState>> snapshots) {
      this.snapshots = snapshots;
    }
  }
}
