package dev.portalix.paper;

import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.GETFIELD;
import static org.objectweb.asm.Opcodes.INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.PUTFIELD;
import static org.objectweb.asm.Opcodes.RETURN;
import static org.objectweb.asm.Opcodes.SWAP;

import io.canvasmc.horizon.service.transform.TransformPhase;
import io.canvasmc.horizon.service.transform.TransformationService;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Horizon's pack discovery expects the newer repository constructor that keeps the world's validator. */
public final class HorizonPacks implements TransformationService {
  private static final String PACKS = "net/minecraft/server/packs/repository/";
  private static final String REPOSITORY = PACKS + "PackRepository";
  private static final String SERVER_PACKS = PACKS + "ServerPacksSource";
  private static final String VALIDATOR = "Lnet/minecraft/world/level/validation/DirectoryValidator;";
  private static final String SOURCES = "[L" + PACKS + "RepositorySource;";
  private static final String ORIGINAL = "(" + SOURCES + ")V";
  private static final String VALIDATED = "(" + VALIDATOR + SOURCES + ")V";

  @Override
  public void preboot() {}

  @Override
  public int priority(TransformPhase phase) {
    // Inspect the classes after Horizon has applied its own mixins and pack fixes.
    return phase == TransformPhase.INITIALIZE ? Integer.MAX_VALUE : -1;
  }

  @Override
  public boolean shouldTransform(Type type, ClassNode node) {
    return REPOSITORY.equals(node.name) || SERVER_PACKS.equals(node.name);
  }

  @Override
  public @Nullable ClassNode transform(Type type, ClassNode node, TransformPhase phase) {
    if (node.name.equals(REPOSITORY)) return addRepositorySupport(node);
    if (!readsValidator(node)) return null;

    for (var method : node.methods) {
      if (!method.name.equals("createPackRepository")
          || !method.desc.equals("(Ljava/nio/file/Path;" + VALIDATOR + ")L" + REPOSITORY + ";")) continue;
      for (var instruction : method.instructions) {
        if (instruction instanceof MethodInsnNode call && call.owner.equals(REPOSITORY)
            && call.name.equals("<init>")) {
          if (call.desc.equals(VALIDATED)) return null;
          if (!call.desc.equals(ORIGINAL)) continue;
          method.instructions.insertBefore(call, new VarInsnNode(ALOAD, 1));
          method.instructions.insertBefore(call, new InsnNode(SWAP));
          call.desc = VALIDATED;
          return node;
        }
      }
    }
    return null;
  }

  private static boolean readsValidator(ClassNode node) {
    for (var method : node.methods) {
      for (var instruction : method.instructions) {
        if (instruction instanceof FieldInsnNode field && field.getOpcode() == GETFIELD
            && field.owner.equals(REPOSITORY) && field.name.equals("validator") && field.desc.equals(VALIDATOR))
          return true;
      }
    }
    return false;
  }

  private static @Nullable ClassNode addRepositorySupport(ClassNode node) {
    if (node.methods.stream().noneMatch(method -> method.name.equals("<init>") && method.desc.equals(ORIGINAL)))
      return null;
    boolean addField = node.fields.stream().noneMatch(field ->
        field.name.equals("validator") && field.desc.equals(VALIDATOR));
    if (addField) node.visitField(ACC_PUBLIC, "validator", VALIDATOR, null, null).visitEnd();
    if (node.methods.stream().anyMatch(method -> method.name.equals("<init>") && method.desc.equals(VALIDATED)))
      return addField ? node : null;
    var init = node.visitMethod(ACC_PUBLIC, "<init>", VALIDATED, null, null);
    init.visitCode();
    init.visitVarInsn(ALOAD, 0);
    init.visitVarInsn(ALOAD, 2);
    init.visitMethodInsn(INVOKESPECIAL, REPOSITORY, "<init>", ORIGINAL, false);
    init.visitVarInsn(ALOAD, 0);
    init.visitVarInsn(ALOAD, 1);
    init.visitFieldInsn(PUTFIELD, REPOSITORY, "validator", VALIDATOR);
    init.visitInsn(RETURN);
    init.visitMaxs(2, 3);
    init.visitEnd();
    return node;
  }
}
