package dev.portalix.neoforge.mixin;

import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = AttachmentHolder.class, remap = false)
public interface AttachmentHolderAccessor {
  @Invoker("getExposedHolder")
  IAttachmentHolder portalix$exposedHolder();
}
