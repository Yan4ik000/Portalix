package dev.portalix.paper.mixin.bootstrap;

import io.papermc.paper.plugin.entrypoint.classloader.PaperPluginClassLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PaperPluginClassLoader.class)
abstract class PaperPluginClassLoaderMixin extends ClassLoader {
  // Horizon puts the whole JAR on the parent class path. Paper must define the JavaPlugin itself.
  @Inject(method = "loadClass(Ljava/lang/String;ZZZ)Ljava/lang/Class;", at = @At("HEAD"), cancellable = true)
  private void portalix$loadPlugin(String name, boolean resolve, boolean checkGroup, boolean checkLibraries,
      CallbackInfoReturnable<Class<?>> cir) throws ClassNotFoundException {
    if (!"dev.portalix.paper.PortalixPlugin".equals(name)) return;
    var loader = (PaperPluginClassLoader) (Object) this;
    if (!name.equals(loader.getConfiguration().getMainClass())) return;
    synchronized (getClassLoadingLock(name)) {
      Class<?> plugin = findLoadedClass(name);
      if (plugin == null) plugin = findClass(name);
      if (resolve) resolveClass(plugin);
      cir.setReturnValue(plugin);
    }
  }
}
