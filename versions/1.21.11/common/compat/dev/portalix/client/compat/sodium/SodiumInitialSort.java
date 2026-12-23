package dev.portalix.client.compat.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.CombinedCameraPos;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.data.DynamicSorter;
import net.minecraft.world.phys.Vec3;

public record SodiumInitialSort(Vec3 camera, SodiumIndexSortResult result) {
  public static SodiumInitialSort capture(DynamicSorter sorter, CombinedCameraPos camera) {
    var buffer = sorter.getIndexBuffer().getDirectBuffer().duplicate();
    byte[] indices = new byte[buffer.remaining()];
    buffer.get(indices);
    var position = camera.getAbsoluteCameraPos();
    var topology = sorter instanceof SodiumTopoSorterAccess topo ? topo.portalix$state() : null;
    return new SodiumInitialSort(
        new Vec3(position.x(), position.y(), position.z()), new SodiumIndexSortResult(indices, topology));
  }
}
