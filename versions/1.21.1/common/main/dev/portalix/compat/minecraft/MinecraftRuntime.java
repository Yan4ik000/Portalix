package dev.portalix.compat.minecraft;

import java.util.concurrent.Executor;
import net.minecraft.SharedConstants;
import net.minecraft.Util;

public final class MinecraftRuntime {
  private MinecraftRuntime() {}

  public static String versionId() {
    return SharedConstants.getCurrentVersion().getId();
  }

  public static long millis() {
    return Util.getMillis();
  }

  public static Executor ioPool() {
    return Util.ioPool();
  }
}
