package dev.portalix.gametest;

import dev.portalix.item.PortalGunVariant;
import dev.portalix.network.gun.GunCommand;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Blocking calls for the game test thread. Game objects must be used inside their callbacks. */
public interface Course {
  void client(Consumer<Minecraft> action);
  <T> T readClient(Function<Minecraft,T> action);
  void server(Consumer<ServerPlayer> action);
  <T> T readServer(Function<ServerPlayer,T> action);
  void ticks(int count);
  void await(String condition, int timeoutTicks, BooleanSupplier predicate);
  void check(boolean ok, String description);
  /** Report a failed observation after the scene has recorded its remaining phases. */
  void expect(boolean ok, String description);
  void metric(String name, Object value);
  void label(String label);
  void teleport(double x, double y, double z, float yaw, float pitch);
  void look(float yaw, float pitch, int ticks);
  void aim(Vec3 target, int ticks);
  record Pose(double yaw, double pitch, Vec3 feet) {
    public Pose(double yaw, double pitch) { this(yaw, pitch, null); }
  }
  default void motion(int ticks, DoubleFunction<Pose> path) {
    motion(ticks, path, () -> {});
  }
  void motion(int ticks, DoubleFunction<Pose> path, Runnable observe);
  void equip(PortalGunVariant variant);
  void command(GunCommand command);
  void keys(String... pressed);
  PortalGunVariant variant();
  void startTiming(String name);
  void mark(String phase);
  void stopTiming();
  BufferedImage frame();
  void save(String name, BufferedImage image);
  default void photo(String name) { save(name, frame()); }
  Path output();
}
