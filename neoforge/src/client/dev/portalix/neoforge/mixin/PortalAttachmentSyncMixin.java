package dev.portalix.neoforge.mixin;

import dev.portalix.client.world.ChunkAttachmentAccess;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentSync;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AttachmentSync.class, remap = false)
abstract class PortalAttachmentSyncMixin {
  @Inject(method = "receiveSyncedDataAttachments", at = @At("RETURN"), require = 1, allow = 1)
  private static void portalix$rememberChunkAttachments(AttachmentHolder holder, RegistryAccess registries,
      List<AttachmentType<?>> types, byte[] data, CallbackInfo ci) {
    if (((AttachmentHolderAccessor) holder).portalix$exposedHolder() instanceof LevelChunk chunk) {
      for (var type : types) ChunkAttachmentAccess.attachmentReceived(chunk, type, holder.hasData(type));
    }
  }
}
