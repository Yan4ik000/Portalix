package dev.portalix.paper.mixin.item;

import java.util.List;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LootTable.class)
public interface LootPoolsAccessor {
  @Accessor("pools")
  List<LootPool> portalix$pools();

  @Mutable
  @Accessor("pools")
  void portalix$pools(List<LootPool> pools);
}
