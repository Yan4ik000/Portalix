package dev.portalix.client.compat.asyncparticles;

import com.mojang.logging.LogUtils;
import dev.portalix.platform.ModPresence;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Queue;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

public final class AsyncParticlesCompatibility {
  private static final String MOD_ID = "asyncparticles";
  private static final String CLIENT_PACKAGE = AsyncParticlesApi.CLIENT_PACKAGE;
  private static final String GPU_PACKAGE = CLIENT_PACKAGE + "core/particle/gpu_acceleration/";
  private static final String COMPUTE_RESULT = GPU_PACKAGE + "ComputeResult";

  public static final String BEGIN_FRAME = "beginFrame(F)V";
  public static final String COMPUTE = "compute()V";
  public static final String ENSURE_COMPUTE_READY = "ensureComputeReady()L" + COMPUTE_RESULT + ";";

  private static final int NO_INSTANCE_BODY = Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE;
  private static final boolean SUPPORTED = checkInstalledMod();

  private AsyncParticlesCompatibility() {}

  public static boolean isSupported() {
    return SUPPORTED;
  }

  public static boolean supportsTarget(String className) {
    return !className.endsWith(".GpuParticleBehavior")
        || className.replace('.', '/').equals(GPU_PACKAGE + "GpuParticleBehavior");
  }

  public static @Nullable Queue<SingleQuadParticle> gpuParticles(QuadParticleGroup group) {
    return AsyncParticlesApi.gpuParticles(group);
  }

  private static boolean checkInstalledMod() {
    if (!ModPresence.INSTANCE.isLoaded(MOD_ID)) return false;
    String reason;
    try {
      reason = gpuAbiMismatch();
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

  private static @Nullable String gpuAbiMismatch() throws IOException {
    var behavior = readClass(GPU_PACKAGE + "GpuParticleBehavior");
    if ((behavior.access & Opcodes.ACC_INTERFACE) != 0) return "expected a class at " + behavior.name;
    for (String selector : new String[] {BEGIN_FRAME, COMPUTE, ENSURE_COMPUTE_READY}) {
      if (!hasMethod(behavior, selector, 0, NO_INSTANCE_BODY))
        return "expected an instance method with a body at " + behavior.name + "." + selector;
    }
    readClass(COMPUTE_RESULT);

    var config = readClass(CLIENT_PACKAGE + "config/ConfigHelper");
    if ((config.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE)) != Opcodes.ACC_PUBLIC
        || !hasMethod(config, "isGpuParticles()Z", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, 0))
      return "expected a public static " + config.name + ".isGpuParticles()Z";

    var group = readClass(CLIENT_PACKAGE + "addon/GpuParticleGroup");
    int publicInterface = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE;
    if ((group.access & publicInterface) != publicInterface
        || group.methods.stream().noneMatch(method ->
            method.name.equals("asyncparticles$getGpuParticles")
                && method.desc.equals("()Ljava/util/Queue;")
                && (!AsyncParticlesApi.REQUIRE_QUEUE_SIGNATURE
                    || "()Ljava/util/Queue<Lnet/minecraft/client/particle/SingleQuadParticle;>;".equals(method.signature))
                && (method.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC)) == Opcodes.ACC_PUBLIC))
      return "expected a public interface method " + group.name
          + ".asyncparticles$getGpuParticles(): Queue<SingleQuadParticle>";
    return null;
  }

  private static ClassNode readClass(String name) throws IOException {
    String path = name + ".class";
    try (var bytes = ModPresence.INSTANCE.openResource(MOD_ID, path)) {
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
