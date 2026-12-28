package dev.portalix.paper.mixin.entity;

import dev.portalix.network.portal.EntityPortalDataPayload;
import dev.portalix.paper.PaperPortalData;
import dev.portalix.portal.traversal.PortalPassagePose;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Player.class)
abstract class PlayerPortalDataMixin implements PortalPassagePose.Access, PaperPortalData {
  @Unique private float portalix$scale = 1;
  @Unique private boolean portalix$scaleChanged;

  @Override
  public float portalix$poseScale() {
    return portalix$scale;
  }

  @Override
  public void portalix$poseScale(float scale) {
    if (scale == portalix$scale) return;
    portalix$scale = scale;
    portalix$scaleChanged = true;
    PortalPassagePose.changed((Player) (Object) this);
  }

  @Override
  public EntityPortalDataPayload.@Nullable State portalix$portalData(boolean initial) {
    if (initial ? portalix$scale == 1 : !portalix$scaleChanged) return null;
    if (!initial) portalix$scaleChanged = false;
    return new EntityPortalDataPayload.PlayerPose(portalix$scale);
  }
}
