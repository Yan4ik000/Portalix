package dev.portalix.client.portal.audio;

import dev.portalix.portal.PortalTopology;
import dev.portalix.portal.audio.PortalSoundPropagation;
import dev.portalix.portal.audio.PortalSoundPropagation.Observer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PortalEffectObservers {
  private static final int NEAR_RADIUS = 16;
  private static final int FAR_RADIUS = 32;

  private PortalEffectObservers() {}

  public static void warmup(PortalSoundPropagation.Routes routes) {
    var observers = new ArrayList<Observer>();
    observers.add(new Observer(List.of(), Vec3.ZERO, null));
    observers.addAll(routes.effectObservers(Vec3.ZERO, FAR_RADIUS, BlockPos.ZERO));
    // Sample the remote grids without touching a level or consuming its random sequence.
    var animation = new Animation(observers, BlockPos.ZERO);
    var sample = new BlockPos.MutableBlockPos();
    animation.animateRemote(RandomSource.create(0), (observer, x, y, z) -> {
      sample.set(x, y, z);
      animation.ownsLocal(sample, NEAR_RADIUS);
      animation.ownsLocal(sample, FAR_RADIUS);
    });
  }

  public static @Nullable Animation animation(ClientLevel level, Vec3 listener, BlockPos primary) {
    var observers = collect(level, listener, primary, FAR_RADIUS - 1, FAR_RADIUS - 1);
    return observers.isEmpty() ? null : new Animation(observers, primary);
  }

  public static @Nullable Sampling sample(
      ClientLevel level, Vec3 listener, BlockPos primary, int horizontalRadius, int verticalRadius) {
    var observers = collect(level, listener, primary, horizontalRadius, verticalRadius);
    return observers.isEmpty() ? null
        : new Sampling(observers, primary, horizontalRadius, verticalRadius);
  }

  private static List<Observer> collect(
      ClientLevel level, Vec3 listener, BlockPos primary, int horizontalRadius, int verticalRadius) {
    if (PortalTopology.links(level).isEmpty()) return List.of();
    double horizontal = horizontalRadius + 1.0;
    double vertical = verticalRadius + 1.0;
    double range = Math.sqrt(2 * horizontal * horizontal + vertical * vertical);
    var remote = PortalAudioRouter.effectObservers(listener, range, primary);
    if (remote.isEmpty()) return List.of();
    var observers = new ArrayList<Observer>(remote.size() + 1);
    observers.add(new Observer(List.of(), listener, null));
    for (var observer : remote) {
      var exit = BlockPos.containing(observer.exit().center());
      if (level.getChunkSource().hasChunk(exit.getX() >> 4, exit.getZ() >> 4))
        observers.add(observer);
    }
    return observers.size() == 1 ? List.of() : List.copyOf(observers);
  }

  public static final class Sampling {
    private final List<Observer> observers;
    private final EffectGrid grid;

    Sampling(List<Observer> observers, BlockPos primary, int horizontal, int vertical) {
      this.observers = observers;
      grid = new EffectGrid(observers, primary, horizontal, vertical, 8);
    }

    public List<Observer> observers() {
      return observers;
    }

    public boolean owns(Observer observer, BlockPos sample) {
      return grid.owner(sample) == observer;
    }
  }

  @FunctionalInterface
  public interface BlockAnimation {
    void tick(Observer observer, int x, int y, int z);
  }

  private record RemoteTicks(
      ClientLevel level, @Nullable Block marker, ThreadLocal<Observer> current,
      RandomSource random, BlockPos.MutableBlockPos pos) implements BlockAnimation {
    @Override
    public void tick(Observer observer, int x, int y, int z) {
      current.set(observer);
      // A radius of one keeps vanilla's block, fluid and ambient effects at the chosen position.
      level.doAnimateTick(x, y, z, 1, random, marker, pos);
    }
  }

  public static final class Animation {
    private final EffectGrid near;
    private final EffectGrid far;
    private final boolean filtersLocal;

    Animation(List<Observer> observers, BlockPos primary) {
      near = EffectGrid.animation(observers, primary, NEAR_RADIUS);
      far = EffectGrid.animation(observers, primary, FAR_RADIUS);
      filtersLocal = EffectGrid.canDisplaceLocal(observers, primary, FAR_RADIUS - 1);
    }

    public boolean filtersLocal() {
      return filtersLocal;
    }

    public boolean ownsLocal(BlockPos sample, int radius) {
      var owner = (radius == NEAR_RADIUS ? near : far).owner(sample);
      return owner != null && owner.exit() == null;
    }

    public void animateRemote(ClientLevel level, @Nullable Block marker, ThreadLocal<Observer> current) {
      var ticks = new RemoteTicks(
          level, marker, current, RandomSource.create(), new BlockPos.MutableBlockPos());
      try {
        animateRemote(level.getRandom(), ticks);
      } finally {
        current.remove();
      }
    }

    public void animateRemote(RandomSource random, BlockAnimation animation) {
      near.animateRemote(random, animation);
      far.animateRemote(random, animation);
    }
  }
}
