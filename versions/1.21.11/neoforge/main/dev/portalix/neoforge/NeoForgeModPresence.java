package dev.portalix.neoforge;

import dev.portalix.platform.ModPresence;
import java.io.IOException;
import java.io.InputStream;
import net.neoforged.fml.loading.FMLLoader;
import org.jspecify.annotations.Nullable;

public final class NeoForgeModPresence implements ModPresence {
  @Override
  public String loaderId() {
    return "neoforge";
  }

  @Override
  public boolean isLoaded(String id) {
    return FMLLoader.getCurrent().getLoadingModList().getModFileById(id) != null;
  }

  @Override
  public @Nullable String version(String id) {
    var file = FMLLoader.getCurrent().getLoadingModList().getModFileById(id);
    return file == null ? null : file.getMods().stream().filter(mod -> mod.getModId().equals(id))
        .map(mod -> mod.getVersion().toString()).findFirst().orElse(null);
  }

  @Override
  public @Nullable InputStream openResource(String id, String path) throws IOException {
    var modFile = FMLLoader.getCurrent().getLoadingModList().getModFileById(id);
    return modFile == null ? null : modFile.getFile().getContents().openFile(path);
  }
}
