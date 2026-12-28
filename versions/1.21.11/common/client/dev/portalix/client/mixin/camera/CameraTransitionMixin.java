package dev.portalix.client.mixin.camera;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.camera.CameraOrientationAccess;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.client.portal.camera.PortalCameraEnvironment;
import dev.portalix.client.portal.camera.PortalNearPlane;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.camera.PortalEyePose;
import dev.portalix.portal.camera.PortalLookAngles;
import dev.portalix.portal.traversal.EntityPortalState;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraTransitionMixin implements CameraOrientationAccess {
  @Shadow @Final private Quaternionf rotation;
  @Shadow @Final private Vector3f forwards;
  @Shadow @Final private Vector3f up;
  @Shadow @Final private Vector3f left;
  @Shadow private float eyeHeight;
  @Shadow private float eyeHeightOld;

  @Override
  @Invoker("setPosition")
  public abstract void portalix$setPosition(Vec3 position);

  @Shadow
  protected abstract void setRotation(float yaw, float pitch);

  @Unique private float portalix$partialTick;
  @Unique private Entity portalix$eyeEntity;
  @Unique private double portalix$eyeShift;

  @Inject(method = "tick", at = @At("HEAD"))
  private void portalix$rebaseEye(CallbackInfo ci) {
    portalix$updateEyeHeight((Camera) (Object) this);
  }

  @Unique
  private void portalix$updateEyeHeight(Camera camera) {
    if (camera.entity() instanceof Player player) {
      double shift = EntityPortalState.of(player).cameraEyeHeightShift();
      if (portalix$eyeEntity == player) {
        eyeHeight += (float) (shift - portalix$eyeShift);
        eyeHeightOld += (float) (shift - portalix$eyeShift);
      }
      portalix$eyeShift = shift;
    }
    portalix$eyeEntity = camera.entity();
  }

  @WrapOperation(
      method = "getFluidInCamera",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/Camera;getNearPlane()Lnet/minecraft/client/Camera$NearPlane;"))
  private Camera.NearPlane portalix$fluidSamples(
      Camera camera,
      Operation<Camera.NearPlane> original,
      @Share("portalix$fluidLinks") LocalRef<List<PortalLink>> links) {
    links.set(PortalCameraEnvironment.samplingLinks(camera));
    if (PortalCameraController.currentView() == null) return original.call(camera);
    var client = Minecraft.getInstance();
    var window = client.getWindow();
    float aspect = (float) window.getWidth() / window.getHeight();
    float fov = client.options.fov().get();
    float near = PortalNearPlane.distance(camera, GameRenderer.PROJECTION_Z_NEAR,
        client.gameRenderer.getDepthFar(), fov, aspect);
    return MinecraftRenderAccess.nearPlane(camera, fov, near, aspect);
  }

  @WrapOperation(
      method = "getFluidInCamera",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
  private Vec3 portalix$fluidSample(
      Vec3 eye,
      Vec3 offset,
      Operation<Vec3> original,
      @Share("portalix$fluidLinks") LocalRef<List<PortalLink>> links) {
    var point = original.call(eye, offset);
    return links.get().isEmpty() ? point : PortalCameraEnvironment.sample(eye, point, links.get());
  }

  @Inject(method = "setup", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
      target = "Lnet/minecraft/client/Camera;partialTickTime:F", shift = At.Shift.AFTER))
  private void portalix$prepare(Level level, Entity entity, boolean detached, boolean mirrored,
      float partialTick, CallbackInfo ci) {
    var camera = (Camera) (Object) this;
    portalix$partialTick = partialTick;
    portalix$updateEyeHeight(camera);
    PortalCameraController.prepare(camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks() / 20);
  }

  @Inject(method = "setup", at = @At("TAIL"))
  private void portalix$transition(Level level, Entity entity, boolean detached, boolean mirrored,
      float partialTick, CallbackInfo ci) {
    PortalCameraController.update((Camera) (Object) this, partialTick);
  }

  @WrapOperation(
      method = "setup",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V"))
  private void portalix$position(
      Camera camera, double x, double y, double z, Operation<Void> original) {
    Vec3 shift =
        PortalEyePose.interpolatedFeet(camera.entity(), portalix$partialTick)
            .subtract(camera.entity().getPosition(portalix$partialTick));
    original.call(camera, x + shift.x, y + shift.y, z + shift.z);
  }

  @WrapOperation(
      method = "setup",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/Camera;setPosition(Lnet/minecraft/world/phys/Vec3;)V"))
  private void portalix$minecartPosition(Camera camera, Vec3 position, Operation<Void> original) {
    if (EntityPortalState.of(camera.entity())
        .cameraHistory()
        .hasPosition(camera.entity().tickCount)) {
      position =
          PortalEyePose.interpolatedFeet(camera.entity(), portalix$partialTick)
              .add(0, portalix$eyeHeight(portalix$partialTick), 0);
    }
    original.call(camera, position);
  }

  @WrapOperation(
      method = "setup",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
  private float portalix$requestedDistance(Camera camera, float distance, Operation<Float> original,
      @Share("boom") LocalRef<PortalCameraController.Boom> boom) {
    if (camera.entity() instanceof LocalPlayer player && !player.isSleeping()) {
      var resolved = PortalCameraController.portalBoom(camera, portalix$partialTick, distance);
      if (resolved != null) {
        boom.set(resolved);
        return distance;
      }
      PortalCameraController.nativeThirdPerson();
    }
    return original.call(camera, distance);
  }

  @WrapOperation(
      method = "setup",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;move(FFF)V"))
  private void portalix$thirdPerson(
      Camera camera, float forwards, float up, float right, Operation<Void> original,
      @Share("boom") LocalRef<PortalCameraController.Boom> boom) {
    var resolved = boom.get();
    if (resolved != null) PortalCameraController.thirdPerson(camera, resolved);
    else original.call(camera, forwards, up, right);
  }

  @Unique
  private float portalix$eyeHeight(float partialTick) {
    return Mth.lerp(partialTick, eyeHeightOld, eyeHeight);
  }

  @Override
  public float portalix$takeEyeOffset(float partialTick) {
    var camera = (Camera) (Object) this;
    portalix$updateEyeHeight(camera);
    float target = camera.entity().getEyeHeight();
    float offset = portalix$eyeHeight(partialTick) - target;
    eyeHeight = target;
    eyeHeightOld = target;
    return offset;
  }

  @Override
  public void portalix$setPose(Vec3 position, Quaternionf orientation) {
    portalix$setPosition(position);
    var pose = new Quaternionf(orientation);
    float previousYaw = ((Camera) (Object) this).yRot();
    var angles = PortalLookAngles.from(new Quaterniond(pose), previousYaw);
    float yaw = previousYaw + Mth.wrapDegrees(angles.yaw() - previousYaw);
    if ((Object) this instanceof CameraOrientationAccess.Roll camera)
      camera.portalix$setRotation(yaw, angles.pitch(), angles.roll(pose));
    else setRotation(yaw, angles.pitch());
    rotation.set(pose);
    rotation.transform(forwards.set(0, 0, -1));
    rotation.transform(up.set(0, 1, 0));
    rotation.transform(left.set(-1, 0, 0));
  }
}
