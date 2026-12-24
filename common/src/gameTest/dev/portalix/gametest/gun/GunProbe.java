package dev.portalix.gametest.gun;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_SAMPLE_OFFSET;

import dev.portalix.client.gun.animation.GunAnimationClip;
import dev.portalix.client.portal.audio.PortalAudioRouter;
import dev.portalix.client.portal.scene.PortalSceneManager;
import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.ModNetworking;
import dev.portalix.network.gun.GunCommand;
import dev.portalix.network.gun.GunEventKind;
import dev.portalix.network.gun.GunEventPayload;
import dev.portalix.network.gun.GunShotPayload;
import dev.portalix.network.gun.GunStatePayload;
import dev.portalix.network.gun.PortalImpactPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalRoutes;
import dev.portalix.sound.GunSounds;
import java.nio.FloatBuffer;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;

/** Installed only for the lifetime of a gun scene. Audio samples come from the OpenAL thread. */
public final class GunProbe implements AutoCloseable {
  public enum Layer { NORMAL, COMBINED, SURFACE, PARTICLES }
  public enum Response { FIRE, REJECT, GRAB, RELEASE, EMPTY }

  public static volatile GunProbe active;
  public volatile Layer layer = Layer.NORMAL;
  public volatile PortalSceneManager.Scene backdrop;
  public volatile Response response;
  public final boolean beam;
  public volatile boolean hideHud;
  public volatile int indicatorMask;
  public final ConcurrentLinkedQueue<GunShotPayload> shots = new ConcurrentLinkedQueue<>();
  public final ConcurrentLinkedQueue<PortalImpactPayload> impacts = new ConcurrentLinkedQueue<>();
  private final Map<GunAnimationClip, Integer> animations = new EnumMap<>(GunAnimationClip.class);
  private final Map<GunCommand, Integer> commands = new EnumMap<>(GunCommand.class);
  private final Set<Integer> colors = new HashSet<>();
  private final IdentityHashMap<SoundInstance, Voice> voices = new IdentityHashMap<>();
  private final UUID owner;
  private DiscPlayback disc;

  GunProbe(UUID owner, boolean beam) {
    this.owner = owner;
    this.beam = beam;
    active = this;
  }

  @Override public void close() {
    active = null;
  }

  public synchronized void animation(GunAnimationClip clip) {
    animations.merge(clip, 1, Integer::sum);
  }

  synchronized int count(GunAnimationClip clip) {
    return animations.getOrDefault(clip, 0);
  }

  synchronized int count(GunCommand command) {
    return commands.getOrDefault(command, 0);
  }

  public synchronized void light(int rgb) {
    colors.add(rgb);
  }

  synchronized void resetLights() {
    colors.clear();
  }

  synchronized boolean saw(int rgb) {
    return colors.contains(rgb);
  }

  synchronized boolean dark() {
    return colors.isEmpty();
  }

  private static final class Voice {
    int source;
    int buffer;
    int offset;
    boolean wrapped;

    void sampleLoop(int source) {
      int buffer = alGetSourcei(source, AL_BUFFER);
      int offset = alGetSourcei(source, AL_SAMPLE_OFFSET);
      // A channel restart or the handoff from the intro is not a wrap of the loop buffer.
      if (this.source != source || this.buffer != buffer) {
        wrapped = false;
      } else if (buffer != 0 && offset < this.offset) {
        int bytesPerFrame = alGetBufferi(buffer, AL_CHANNELS) * alGetBufferi(buffer, AL_BITS) / 8;
        if (bytesPerFrame > 0) {
          int frames = alGetBufferi(buffer, AL_SIZE) / bytesPerFrame;
          wrapped |= this.offset > frames * 3 / 4 && offset < frames / 4;
        }
      }
      this.source = source;
      this.buffer = buffer;
      this.offset = offset;
    }
  }

  public synchronized void audio(int source, SoundInstance sound, PortalAudioRouter.Playback playback) {
    if (disc != null) {
      if (sound.getSource() == SoundSource.RECORDS) disc.observe(source, sound, playback);
      else disc.sources.remove(source);
    }
    if (!GunVersion.id(sound).startsWith("portalix:") || !playing(source)) return;
    var voice = voices.computeIfAbsent(sound, key -> new Voice());
    if (GunVersion.id(sound).equals("portalix:hold") && alGetSourcei(source, AL_LOOPING) == AL_TRUE)
      voice.sampleLoop(source);
  }

  private static boolean playing(int source) {
    if (!alIsSource(source) || alGetSourcei(source, AL_SOURCE_STATE) != AL_PLAYING) return false;
    float gain = alGetSourcef(source, AL_GAIN);
    return gain > 0 && Float.isFinite(gain);
  }

  synchronized int count(GunSounds sound) {
    return (int) voices.keySet().stream().filter(v -> GunVersion.id(v).equals("portalix:" + sound.id())).count();
  }

  synchronized boolean loopingHold() {
    return voices.values().stream().anyMatch(voice -> voice.wrapped);
  }

  record Disc(int samples, float gain, Vec3 position, int simultaneous, boolean correctRoute) {}

  private static final class DiscPlayback {
    final BlockPos origin;
    final List<PortalLink> expected;
    final Set<Integer> sources = new HashSet<>();
    final FloatBuffer xyz = BufferUtils.createFloatBuffer(3);
    int simultaneous;
    int samples;
    float peak;
    Vec3 position;
    boolean correctRoute = true;

    DiscPlayback(BlockPos origin, List<PortalLink> expected) {
      this.origin = origin;
      this.expected = expected;
    }

    void observe(int source, SoundInstance sound, PortalAudioRouter.Playback playback) {
      if (!playing(source)) return;
      // Count live AL sources before filtering by the original block. A duplicate can
      // reuse the same SoundInstance or have its own coordinates near a portal.
      sources.removeIf(id -> !playing(id));
      sources.add(source);
      simultaneous = Math.max(simultaneous, sources.size());
      if (!origin.equals(BlockPos.containing(sound.getX(), sound.getY(), sound.getZ()))) return;
      samples++;
      peak = Math.max(peak, alGetSourcef(source, AL_GAIN));
      // PortalSoundVoice writes non-relative emitter positions in world coordinates.
      alGetSourcefv(source, AL_POSITION, xyz);
      position = new Vec3(xyz.get(0), xyz.get(1), xyz.get(2));
      correctRoute &= !playback.relative() && alGetSourcei(source, AL_SOURCE_RELATIVE) == AL_FALSE
          && PortalRoutes.matches(playback.route(), expected) && position.distanceTo(playback.position()) < .001;
    }
  }

  synchronized void startDisc(BlockPos origin, List<PortalLink> expected) {
    disc = new DiscPlayback(origin, expected);
  }

  synchronized Disc disc() {
    return new Disc(disc.samples, disc.peak, disc.position, disc.simultaneous, disc.correctRoute);
  }

  synchronized void endDisc() {
    disc = null;
  }

  /** Replace the gameplay part of the command while retaining the input, packets, animator and audio. */
  public boolean respond(ServerPlayer player, GunCommand command) {
    Response reply = response;
    if (!owner.equals(player.getUUID()) || command == GunCommand.SYNC_STATE) return false;
    synchronized (this) {
      commands.merge(command, 1, Integer::sum);
    }
    if (reply == null) return false;
    GunEventKind event = switch (reply) {
      case FIRE, REJECT -> {
        if (!command.firing()) throw new IllegalStateException("Expected a shot, got " + command);
        yield GunEventKind.fire(command == GunCommand.FIRE_ORANGE);
      }
      case GRAB -> GunEventKind.GRABBED;
      case RELEASE -> GunEventKind.RELEASED;
      case EMPTY -> GunEventKind.GRAB_FAILED;
    };
    if (reply == Response.GRAB || reply == Response.RELEASE) {
      // Only the binding drives the hold loop. No world entity or server carry physics are needed.
      int target = reply == Response.GRAB ? Integer.MAX_VALUE : -1;
      ModNetworking.sendToPlayer(player, new GunStatePayload(player.getId(), owner, target,
          GunStatePayload.EMPTY_TARGET, 0, 0, false));
    }
    ModNetworking.sendToPlayer(player, new GunEventPayload(player.getId(), event));
    if (reply == Response.REJECT) {
      Vec3 look = player.getLookAngle();
      Vec3 origin = player.getEyePosition();
      ModNetworking.sendToPlayer(player, new PortalImpactPayload(
          player.tickCount, origin, origin.add(look.scale(4)), look.scale(-1),
          command == GunCommand.FIRE_ORANGE, false, player.level().getGameTime(),
          PortalGunVariant.of(player.getMainHandItem())));
    }
    return true;
  }
}
