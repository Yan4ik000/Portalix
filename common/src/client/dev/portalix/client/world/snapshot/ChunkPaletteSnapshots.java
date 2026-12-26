package dev.portalix.client.world.snapshot;

import java.util.List;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public interface ChunkPaletteSnapshots {
  @Nullable List<@Nullable PaletteSnapshot<BlockState>> portalix$palettes();
}
