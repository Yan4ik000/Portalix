package dev.portalix.paper;

import dev.portalix.platform.ModPresence;
import io.canvasmc.horizon.HorizonLoader;
import java.io.IOException;
import java.io.InputStream;
import org.jspecify.annotations.Nullable;

public final class PaperModPresence implements ModPresence {
  @Override
  public String loaderId() {
    return "paper";
  }

  @Override
  public boolean isLoaded(String id) {
    return HorizonLoader.getInstance().getPlugins().findPluginById(id).isPresent();
  }

  @Override
  public @Nullable String version(String id) {
    return HorizonLoader.getInstance().getPlugins().findPluginById(id)
        .map(plugin -> plugin.pluginMetadata().version()).orElse(null);
  }

  @Override
  public @Nullable InputStream openResource(String id, String path) throws IOException {
    var plugin = HorizonLoader.getInstance().getPlugins().findPluginById(id);
    if (plugin.isEmpty()) return null;
    var jar = plugin.get().file().jarFile();
    var entry = jar.getJarEntry(path);
    return entry == null || entry.isDirectory() ? null : jar.getInputStream(entry);
  }
}
