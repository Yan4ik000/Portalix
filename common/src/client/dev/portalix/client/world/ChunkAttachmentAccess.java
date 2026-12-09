package dev.portalix.client.world;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public interface ChunkAttachmentAccess<T> {
  void portalix$receivedAttachment(T type, boolean present);

  @SuppressWarnings("unchecked")
  static <T> void attachmentReceived(LevelChunk chunk, T type, boolean present) {
    ((ChunkAttachmentAccess<T>) chunk).portalix$receivedAttachment(type, present);
  }

  static <T> @Nullable Set<T> remember(@Nullable Set<T> types, T type, boolean present) {
    if (present) {
      if (types == null) types = new HashSet<>();
      types.add(type);
    } else if (types != null) {
      types.remove(type);
    }
    return types;
  }
}
