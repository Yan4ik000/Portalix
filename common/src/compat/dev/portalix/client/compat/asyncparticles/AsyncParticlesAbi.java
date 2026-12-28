package dev.portalix.client.compat.asyncparticles;

import com.mojang.logging.LogUtils;
import dev.portalix.platform.ModPresence;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

// Inspect the installed declarations without loading optional classes during mixin selection.
record AsyncParticlesAbi(String clientPackage, QueueAccess queues) {
  enum QueueAccess { ENGINE, REMAPPED_GROUP, GROUP }

  @FunctionalInterface
  interface Resources {
    @Nullable InputStream open(String path) throws IOException;
  }

  private static final String MOD_ID = "asyncparticles";
  static final String CLIENT = "fun/qu_an/minecraft/asyncparticles/client/";
  private static final String GPU = "core/particle/gpu_acceleration/";

  static final String BEGIN_FRAME = "beginFrame(F)V";
  static final String COMPUTE = "compute()V";

  private static final int NO_INSTANCE_BODY = Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE;

  static AsyncParticlesAbi forLoader(String loader) {
    var access = AsyncParticlesApi.QUEUES;
    return new AsyncParticlesAbi(access == QueueAccess.GROUP ? CLIENT : loader + "/" + CLIENT, access);
  }

  boolean supportsTarget(String className) {
    return !className.endsWith(".GpuParticleBehavior")
        || className.replace('.', '/').equals(clientPackage + GPU + "GpuParticleBehavior");
  }

  boolean checkInstalledMod() {
    if (!ModPresence.INSTANCE.isLoaded(MOD_ID)) return false;
    String reason;
    try {
      reason = mismatch(path -> ModPresence.INSTANCE.openResource(MOD_ID, path));
    } catch (FileNotFoundException missing) {
      reason = "missing " + missing.getMessage();
    } catch (IOException | IllegalArgumentException unreadable) {
      reason = "could not read GPU declarations: " + unreadable.getMessage();
    }
    if (reason == null) return true;
    LogUtils.getLogger().warn("Portalix disabled its AsyncParticles GPU integration for AsyncParticles {}: {}",
        ModPresence.INSTANCE.version(MOD_ID), reason);
    return false;
  }

  @Nullable String mismatch(Resources resources) throws IOException {
    var behavior = readClass(resources, clientPackage + GPU + "GpuParticleBehavior");
    if ((behavior.access & Opcodes.ACC_INTERFACE) != 0) return "expected a class at " + behavior.name;
    if (!hasMethod(behavior, BEGIN_FRAME, 0, NO_INSTANCE_BODY))
      return "expected an instance method with a body at " + behavior.name + "." + BEGIN_FRAME;
    if (queues == QueueAccess.ENGINE) return engineMismatch(behavior);

    if (!hasMethod(behavior, COMPUTE, 0, NO_INSTANCE_BODY))
      return "expected an instance method with a body at " + behavior.name + "." + COMPUTE;
    // The portal pass cancels the method without accessing the returned GPU object.
    var ready = behavior.methods.stream().filter(method -> method.name.equals("ensureComputeReady")).toList();
    String gpu = clientPackage + GPU;
    if (ready.size() != 1 || (ready.getFirst().access & NO_INSTANCE_BODY) != 0
        || !(ready.getFirst().desc.equals("()L" + gpu + "ComputeResult;")
            || ready.getFirst().desc.equals("()L" + gpu + "ParticleLayout;")))
      return "expected an unambiguous GPU result at " + behavior.name + ".ensureComputeReady";
    String result = ready.getFirst().desc;
    readClass(resources, result.substring(3, result.length() - 1));

    var config = readClass(resources, clientPackage + "config/ConfigHelper");
    if ((config.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE)) != Opcodes.ACC_PUBLIC
        || !hasMethod(config, "isGpuParticles()Z", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, 0))
      return "expected a public static " + config.name + ".isGpuParticles()Z";

    var group = readClass(resources, clientPackage + "addon/GpuParticleGroup");
    int publicInterface = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE;
    if ((group.access & publicInterface) != publicInterface
        || group.methods.stream().noneMatch(method ->
            method.name.equals("asyncparticles$getGpuParticles")
                && method.desc.equals("()Ljava/util/Queue;")
                && (queues == QueueAccess.REMAPPED_GROUP
                    || "()Ljava/util/Queue<Lnet/minecraft/client/particle/SingleQuadParticle;>;".equals(method.signature))
                && (method.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC)) == Opcodes.ACC_PUBLIC))
      return "expected a public interface method " + group.name
          + ".asyncparticles$getGpuParticles(): Queue<SingleQuadParticle>";
    return null;
  }

  private static @Nullable String engineMismatch(ClassNode behavior) {
    if (behavior.fields.stream().noneMatch(field -> field.name.equals("gpuParticles")
        && field.desc.equals("Ljava/util/Map;") && (field.access & Opcodes.ACC_STATIC) == 0))
      return "expected an instance field " + behavior.name + ".gpuParticles: Map";
    // The 1.21.1 renderer takes a mapped Camera and returns either ComputeResult or
    // ParticleLayout. The hooks neither consume the camera nor dereference the result.
    for (String name : new String[] {"compute", "ensureComputeReady"}) {
      var methods = behavior.methods.stream().filter(method -> method.name.equals(name)).toList();
      if (methods.size() != 1 || (methods.getFirst().access & NO_INSTANCE_BODY) != 0
          || !methods.getFirst().desc.matches(name.equals("compute") ? "\\(L[^;]+;F\\)V" : "\\(\\)L[^;]+;"))
        return "expected an unambiguous instance method at " + behavior.name + "." + name;
    }
    return null;
  }

  private static ClassNode readClass(Resources resources, String name) throws IOException {
    String path = name + ".class";
    try (var bytes = resources.open(path)) {
      if (bytes == null) throw new FileNotFoundException(path);
      var type = new ClassNode();
      new ClassReader(bytes).accept(type, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
      if (!name.equals(type.name)) throw new IOException(path + " declares " + type.name);
      return type;
    }
  }

  private static boolean hasMethod(ClassNode owner, String selector, int required, int excluded) {
    return owner.methods.stream().anyMatch(method ->
        selector.equals(method.name + method.desc) && (method.access & (required | excluded)) == required);
  }
}
