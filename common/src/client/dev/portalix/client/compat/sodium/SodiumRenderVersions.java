package dev.portalix.client.compat.sodium;

import java.util.regex.Pattern;

public final class SodiumRenderVersions {
  private static final Pattern RELEASE = Pattern.compile("[0-9]+\\.[0-9]+\\.[0-9]+(?:\\+mc[0-9]+(?:\\.[0-9]+)+)?");
  public static final boolean SECTION_COLLECTORS = present("lists/SectionCollector");
  public static final boolean ASYNC_SECTION_MAP = present("async/CullTask") && !present("storage/SectionStorage");

  private SodiumRenderVersions() {}

  public static boolean isStable(String version) {
    return RELEASE.matcher(version).matches();
  }

  private static boolean present(String type) {
    return SodiumRenderVersions.class.getClassLoader().getResource(
        "net/caffeinemc/mods/sodium/client/render/chunk/" + type + ".class") != null;
  }
}
