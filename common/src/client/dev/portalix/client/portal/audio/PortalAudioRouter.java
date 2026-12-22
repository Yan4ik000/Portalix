package dev.portalix.client.portal.audio;

import dev.portalix.client.PortalFrameWorkers;
import dev.portalix.client.gun.sound.PositionalGunSound;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.audio.PortalSoundPropagation;
import dev.portalix.portal.audio.PortalSoundPropagation.PathSearch;
import dev.portalix.portal.audio.PortalSoundPropagation.Routes;
import dev.portalix.portal.audio.PortalSoundPropagation.Transmission;
import dev.portalix.sound.SoundAttenuation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public final class PortalAudioRouter {
  private static Supplier<Routes> routes = () -> PortalTopology.soundRoutes(null);
  private static Channels channels = new Channels();
  private static Vec3 listener = Vec3.ZERO;
  private static Transmission transmission = (start, end, radius) -> 1;

  private PortalAudioRouter() {}

  public static void configure(Supplier<Routes> supplier, Transmission segmentTransmission) {
    channels = new Channels();
    routes = supplier;
    transmission = segmentTransmission;
  }

  public static void reset() {
    channels = new Channels();
    listener = Vec3.ZERO;
  }

  public static boolean positional(SoundInstance sound) {
    return sound instanceof PositionalGunSound
        || sound.getSource() != SoundSource.MUSIC
            && !sound.isRelative()
            && sound.getAttenuation() == SoundInstance.Attenuation.LINEAR;
  }

  public static double delayDistanceSquared(Vec3 listener, Vec3 emitter) {
    return routes.get().delayDistanceSquared(listener, emitter);
  }

  public static boolean withinDistance(Vec3 listener, Vec3 emitter, double range) {
    return routes.get().withinDistance(listener, emitter, range);
  }

  public static Playback playback(SoundInstance sound) {
    return playback(sound, transmission);
  }

  public static Playback playback(SoundInstance sound, Transmission segmentTransmission) {
    var channel = new Channel(sound);
    channel.sample();
    if (!channel.relative) {
      channel.begin(routes.get(), segmentTransmission);
      channel.search.resolve(segmentTransmission, channel);
    }
    return channel.playback;
  }

  public static Map<SoundInstance, Playback> updates(
      Collection<SoundInstance> sounds, Transmission transmission) {
    return channels.update(sounds, transmission);
  }

  /** Only the owner thread touches channel state. Audio callbacks may still hold earlier results. */
  private static final class Channels {
    private final IdentityHashMap<SoundInstance, Channel> remaining = new IdentityHashMap<>();
    private final ArrayList<Channel> ordered = new ArrayList<>();
    private final ArrayList<PathSearch> pending = new ArrayList<>();
    private Map<SoundInstance, Playback> published = Map.of();

    Map<SoundInstance, Playback> update(Collection<SoundInstance> sounds, Transmission transmission) {
      pending.clear();
      boolean changed = collect(sounds);
      int positionalCount = 0;
      for (var channel : ordered) {
        channel.sample();
        if (!channel.relative) positionalCount++;
      }
      if (positionalCount > 0) trace(positionalCount, transmission);

      for (int i = 0; !changed && i < ordered.size(); i++) changed = ordered.get(i).changed;
      if (changed) {
        var next = new IdentityHashMap<SoundInstance, Playback>(ordered.size());
        for (var channel : ordered) {
          next.put(channel.sound, channel.playback);
          channel.changed = false;
        }
        published = Collections.unmodifiableMap(next);
      }
      return published;
    }

    private boolean collect(Collection<SoundInstance> sounds) {
      int count = 0;
      boolean reordered = false;
      for (var sound : sounds) {
        if (!positional(sound)) continue;
        // Most frames keep the same channel order. Index only the unmatched suffix
        // and consume each workspace once before handing it to a worker.
        var channel = count < ordered.size() ? ordered.get(count) : null;
        if (reordered || channel == null || channel.sound != sound) {
          if (!reordered) {
            for (int i = count; i < ordered.size(); i++) {
              var previous = ordered.get(i);
              remaining.put(previous.sound, previous);
            }
            reordered = true;
          }
          channel = remaining.remove(sound);
          if (channel == null) channel = new Channel(sound);
          if (count < ordered.size()) ordered.set(count, channel);
          else ordered.add(channel);
        }
        count++;
      }
      if (reordered) remaining.clear();
      while (ordered.size() > count) ordered.removeLast();
      return reordered || published.size() != count;
    }

    private void trace(int count, Transmission transmission) {
      var topology = routes.get();
      // Serial searches prune as they trace. Larger batches screen immutable geometry first.
      boolean split = PortalFrameWorkers.canSplit(count) && topology.size() >= 64;
      for (var channel : ordered) {
        if (channel.relative) continue;
        boolean screened = channel.begin(topology, transmission);
        if (!split) channel.search.resolve(transmission, channel);
        else if (!screened) pending.add(channel.search);
      }
      if (!split) return;
      PortalFrameWorkers.forEach(pending, PathSearch::screen);
      for (var channel : ordered)
        if (!channel.relative) channel.search.resolve(transmission, channel);
    }
  }

  private record SourceGain(int level) implements DoubleUnaryOperator {
    @Override
    public double applyAsDouble(double distance) {
      return SoundAttenuation.gain(level, distance);
    }
  }

  private record LinearGain(double range) implements DoubleUnaryOperator {
    @Override
    public double applyAsDouble(double distance) {
      return Math.max(0, 1 - distance / range);
    }
  }

  private static final class Channel implements PortalSoundPropagation.PathResult<Playback> {
    private final SoundInstance sound;
    private Vec3 emitter;
    private boolean relative;
    private Routes topology;
    private DoubleUnaryOperator curve;
    private PathSearch search;
    private Playback playback;
    private boolean changed;

    Channel(SoundInstance sound) {
      this.sound = sound;
    }

    void sample() {
      double x = sound.getX(), y = sound.getY(), z = sound.getZ();
      if (emitter == null || Double.compare(x, emitter.x) != 0 || Double.compare(y, emitter.y) != 0
          || Double.compare(z, emitter.z) != 0) emitter = new Vec3(x, y, z);
      relative = sound.isRelative();
      if (relative) {
        topology = null;
        search = null;
        create(List.of(), emitter, 1, 1, 0);
      }
    }

    boolean begin(Routes routes, Transmission transmission) {
      int level = 75;
      var next = curve;
      if (sound instanceof PositionalGunSound imported) {
        level = imported.portalSoundLevel();
        if (!(curve instanceof SourceGain gain) || gain.level != level) next = new SourceGain(level);
      } else {
        double range = Math.max(1, sound.getVolume()) * sound.getSound().getAttenuationDistance();
        if (!(curve instanceof LinearGain gain) || gain.range != range) next = new LinearGain(range);
      }
      if (topology == routes && next == curve) return search.restart(listener, emitter, transmission);
      search = routes.beginSearch(listener, emitter, next, SoundAttenuation.occlusionRadius(level),
          transmission);
      topology = routes;
      curve = next;
      return false;
    }

    @Override
    public Playback create(List<PortalLink> route, Vec3 position, double gain, double cover, double distance) {
      if (playback == null || playback.route != route || !playback.position.equals(position)
          || playback.gain != gain || playback.occlusion != cover || playback.relative != relative) {
        playback = new Playback(route, position, gain, cover, relative);
        changed = true;
      }
      return playback;
    }
  }

  public static Vec3 subtitlePosition(SoundInstance sound) {
    var playback = playback(sound);
    return playback.relative() ? listener : playback.position();
  }

  public static void updateListener(Vec3 listener) {
    PortalAudioRouter.listener = listener;
  }

  public static List<PortalSoundPropagation.Observer> effectObservers(
      Vec3 listener, double range, BlockPos primary) {
    return routes.get().effectObservers(listener, range, primary);
  }

  public record Playback(
      List<PortalLink> route, Vec3 position, double gain, double occlusion, boolean relative) {}
}
