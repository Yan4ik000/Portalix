package dev.portalix.client.compat.sodium.v08;

import it.unimi.dsi.fastutil.objects.Object2ReferenceMap;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.quad.TQuad;
import org.joml.Vector3fc;

public record SodiumTopoSnapshot(TQuad[] quads, Vector3fc[] centroids,
    Object2ReferenceMap<Vector3fc, float[]> normals) {}
