package dev.portalix.client.world.snapshot;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.DuplicatedByteBuf;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

@SuppressWarnings("deprecation")
public final class LocalPaletteBuffer extends DuplicatedByteBuf {
  private final List<@Nullable PaletteSnapshot<BlockState>> palettes;

  public LocalPaletteBuffer(ByteBuf buffer, List<@Nullable PaletteSnapshot<BlockState>> palettes) {
    super(buffer);
    this.palettes = palettes;
  }

  public List<@Nullable PaletteSnapshot<BlockState>> palettes() {
    return palettes;
  }
}
