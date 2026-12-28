package dev.portalix.paper.mixin.world;

import ca.spottedleaf.moonrise.patches.chunk_system.level.entity.ChunkEntitySlices;
import java.util.List;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkEntitySlices.class)
public interface PaperEntitySlicesAccessor {
  @Invoker("getAllEntities")
  List<Entity> portalix$entities();
}
