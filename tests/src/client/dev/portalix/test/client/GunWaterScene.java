package dev.portalix.test.client;

import static dev.portalix.test.client.ClientAssertions.check;

import dev.portalix.PortalixMod;
import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.MinecraftRenderAccess;
import dev.portalix.client.portal.camera.PortalCameraEnvironment;
import dev.portalix.gun.GunMoisture;
import dev.portalix.item.PortalixVariant;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.sound.GunSounds;
import dev.portalix.test.WorldScenarioFixture;
import dev.portalix.test.client.mixin.SoundEngineAccessor;
import dev.portalix.test.client.mixin.SoundManagerAccessor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

public final class GunWaterScene extends CourseSceneSupport {
  private enum Step { SETUP, WADE, SHALLOW_TRIGGER, DIVE, WET_BLUE, WET_ORANGE, RAISE_CAMERA, CAMERA_TRIGGER, SURFACE, DARK, RED, DRY_TRIGGER, BLINK_OFF, GREEN, FIRE, END }
  private static final Vec3 SHORE = WorldScenarioFixture.course().spawn();
  private static final Vec3 AIM = new Vec3(6.5, 99.87, 5.5);
  private static GunWaterScene active;
  private final List<GunShotPayload> shots = new ArrayList<>();
  private int impacts;
  private Step step = Step.SETUP;
  private CompletableFuture<Void> move;
  private CompletableFuture<FrameCapture.Frame> image;
  private FrameCapture.Frame dark;
  private FrameCapture.Frame red;
  private FrameCapture.Frame green;
  private final List<String> passed = new ArrayList<>();
  private final Set<SoundInstance> warnings = new HashSet<>();
  private boolean wetBlue;
  private boolean wetOrange;
  private boolean grabDenied;

  GunWaterScene(Minecraft client, ScenarioFrames frames) {
    super(client, frames, WorldScenarioFixture.Area.WATER);
    active = this;
  }

  public static void shot(GunShotPayload data) {
    if (active != null) active.shots.add(data);
  }

  public static void impact() {
    if (active != null) active.impacts++;
  }

  private void teleport(Vec3 position) {
    var server = client.getSingleplayerServer();
    move = server.submit(() -> {
      var owner = server.getPlayerList().getPlayer(playerId);
      check(owner.teleportTo(owner.level(), position.x, position.y, position.z, Set.of(),
          owner.getYRot(), owner.getXRot(), true), "Water course teleport failed");
    });
  }

  private void next(Step next) { step = next; age = 0; }

  private GunMoisture.Indicator light() {
    return GunMoisture.indicator(GunMoisture.dryingSince(PortalixClient.displayedGun()), client.level.getGameTime());
  }

  private Set<SoundInstance> channels() {
    var engine = ((SoundManagerAccessor) client.getSoundManager()).portalix$engine();
    return ((SoundEngineAccessor) engine).portalix$channels().keySet();
  }

  private boolean playing(GunSounds sound) {
    return channels().stream()
        .anyMatch(instance -> instance.getIdentifier().equals(PortalixMod.id(sound.id())));
  }

  private FrameCapture.Frame frame(GunMoisture.Indicator expected) {
    if (image == null)
      image = frames.reservedCheckpoint("water-" + step.name().toLowerCase(java.util.Locale.ROOT),
          () -> {
            long since = GunMoisture.dryingSince(PortalixClient.displayedGun());
            long now = client.level.getGameTime();
            return light() == expected && GunMoisture.indicator(since, now - 3) == expected;
          });
    if (!image.isDone()) return null;
    var result = image.join();
    image = null;
    return result;
  }

  private static int colored(FrameCapture.Frame frame, FrameCapture.Material material) {
    var hand = new FrameCapture.Region(frame.width() / 2, frame.height() / 2, frame.width() / 2, frame.height() - frame.height() / 2);
    return frame.statistics(hand, material).matched();
  }

  public boolean tick() {
    check(++age < 500, "Water scene timed out at " + step + ", shots=" + shots.size());
    for (var voice : channels()) {
      if (voice.getIdentifier().equals(PortalixMod.id(GunSounds.DRYING_WARNING.id())) && warnings.add(voice))
        check(light() == GunMoisture.Indicator.RED, "Calibration sounded outside the red phase");
    }
    switch (step) {
      case SETUP -> {
        if (!prepare(SHORE, AIM)) return false;
        if (client.player.getInventory().getSelectedSlot() != 0) { input.slot(0); return false; }
        if (!GunEquipReadiness.ready(client, fixture.gunId(), PortalixVariant.STANDARD)) return false;
        frames.monitor(true);
        teleport(new Vec3(6.5, 98.5, 5.5));
        next(Step.WADE);
      }
      case WADE -> {
        if (!move.isDone()) return false;
        move.join();
        if (GunMoisture.dryingSince(client.player.getMainHandItem()) != GunMoisture.SUBMERGED) return false;
        check(client.player.getEyeY() > 99 + 8.0 / 9, "Shallow ledge submerged the listener's eyes");
        input.click(client.options.keyAttack);
        next(Step.SHALLOW_TRIGGER);
      }
      case SHALLOW_TRIGGER -> {
        if (!playing(GunSounds.FIRE_BLUE)) return false;
        check(!playing(GunSounds.WET_FIRE_BLUE) && shots.isEmpty(), "Wet muzzle with eyes above water fired or sounded muffled");
        teleport(new Vec3(8.699, 98, 5.5)); // Face the pool wall with the muzzle against it.
        next(Step.DIVE);
      }
      case DIVE -> {
        if (!move.isDone()) return false;
        move.join();
        if (client.player.getEyeY() >= 99 + 8.0 / 9 || age < 8) return false;
        input.click(client.options.keyAttack);
        next(Step.WET_BLUE);
      }
      case WET_BLUE -> {
        wetBlue |= playing(GunSounds.WET_FIRE_BLUE);
        if (!wetBlue || age < 8) return false;
        input.click(client.options.keyUse);
        next(Step.WET_ORANGE);
      }
      case WET_ORANGE -> {
        wetOrange |= playing(GunSounds.WET_FIRE_ORANGE);
        if (!wetOrange || age < 8) return false;
        check(shots.isEmpty() && impacts == 0, "Wet trigger produced remote projectile or impact effects");
        passed.add("water/both wet triggers use filtered audio without projectile effects");
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        next(Step.RAISE_CAMERA);
      }
      case RAISE_CAMERA -> {
        if (!input.lookAt(client.player.position().add(0, -3, .01))) return false;
        var camera = MinecraftRenderAccess.camera(client);
        if (PortalCameraEnvironment.inFluidAt(client.level, camera.position(), FluidTags.WATER)) return false;
        check(PortalCameraEnvironment.inFluidAt(client.level, client.player.getEyePosition(), FluidTags.WATER),
            "Third-person listener test did not keep the player's eyes underwater");
        input.click(client.options.keyAttack);
        next(Step.CAMERA_TRIGGER);
      }
      case CAMERA_TRIGGER -> {
        if (!playing(GunSounds.FIRE_BLUE)) return false;
        check(shots.isEmpty(), "Submerged gun emitted a projectile with the camera above water");
        passed.add("water/third-person listener above water hears the unfiltered trigger");
        client.options.setCameraType(CameraType.FIRST_PERSON);
        teleport(SHORE);
        next(Step.SURFACE);
      }
      case SURFACE -> {
        if (!move.isDone()) return false;
        move.join();
        if (GunMoisture.dryingSince(client.player.getMainHandItem()) < 0 || !input.lookAt(AIM)) return false;
        next(Step.DARK);
      }
      case DARK -> {
        dark = frame(GunMoisture.Indicator.OFF);
        if (dark != null) {
          input.grab();
          next(Step.RED);
        }
      }
      case RED -> {
        grabDenied |= playing(GunSounds.GRAB_FAILED);
        red = frame(GunMoisture.Indicator.RED);
        if (red != null) {
          check(grabDenied, "Grab during drying had no refusal sound");
          check(colored(red, FrameCapture.Material.RED) > colored(dark, FrameCapture.Material.RED) + 5,
              "Warning did not add red pixels to the dark gun");
          input.click(client.options.keyUse);
          next(Step.DRY_TRIGGER);
        }
      }
      case DRY_TRIGGER -> {
        if (!playing(GunSounds.FIRE_ORANGE)) return false;
        check(!playing(GunSounds.WET_FIRE_ORANGE) && shots.isEmpty() && impacts == 0,
            "Trigger on shore kept the underwater audio or produced a live shot during drying");
        passed.add("water/drying gun on shore has normal trigger audio without projectile effects");
        next(Step.BLINK_OFF);
      }
      case BLINK_OFF -> {
        var off = frame(GunMoisture.Indicator.OFF);
        if (off != null) {
          check(colored(off, FrameCapture.Material.RED) + 5 < colored(red, FrameCapture.Material.RED),
              "Red warning stayed lit during its off phase");
          next(Step.GREEN);
        }
      }
      case GREEN -> {
        green = frame(GunMoisture.Indicator.GREEN);
        if (green != null) {
          check(colored(green, FrameCapture.Material.GREEN) > colored(dark, FrameCapture.Material.GREEN) + 5,
              "Ready light did not add green pixels");
          check(warnings.size() == 8, "Expected eight calibration pulses, heard " + warnings.size());
          passed.add("water/calibration sound on all eight red flashes");
          input.click(client.options.keyAttack);
          next(Step.FIRE);
        }
      }
      case FIRE -> {
        if (shots.isEmpty() || light() != GunMoisture.Indicator.NORMAL) return false;
        var shot = shots.getFirst();
        check(shot.endKind() == GunShotPayload.End.WATER && shot.end().x >= 4 && shot.end().x < 9
            && Math.abs(shot.end().y - (99 + 8.0 / 9)) < 1e-4, "Live shot missed pool surface: " + shot);
        check(playing(GunSounds.FIRE_BLUE), "First working shot did not restore dry audio");
        next(Step.END);
      }
      case END -> {
        check(impacts == 0 && !playing(GunSounds.INVALID_SURFACE), "Pool surface produced impact feedback");
        if (age < 12) return false;
        var normal = frame(GunMoisture.Indicator.NORMAL);
        if (normal == null) return false;
        check(colored(normal, FrameCapture.Material.GREEN) + 5 < colored(green, FrameCapture.Material.GREEN),
            "First live shot left the green light on");
        passed.add("water/presented dark, blinking red, green and post-shot lamps");
        passed.add("water/live shot ends at the pool surface without impact feedback");
        return true;
      }
    }
    return false;
  }

  public List<String> passed() { return List.copyOf(passed); }

  public CompletableFuture<Void> cleanup() {
    active = null;
    return super.cleanup();
  }
}
