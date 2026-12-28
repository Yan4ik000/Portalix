package dev.portalix.paper;

import static org.objectweb.asm.Opcodes.ACC_ENUM;
import static org.objectweb.asm.Opcodes.ACC_FINAL;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.ACC_STATIC;
import static org.objectweb.asm.Opcodes.AASTORE;
import static org.objectweb.asm.Opcodes.ANEWARRAY;
import static org.objectweb.asm.Opcodes.ARETURN;
import static org.objectweb.asm.Opcodes.DUP;
import static org.objectweb.asm.Opcodes.GETSTATIC;
import static org.objectweb.asm.Opcodes.ICONST_0;
import static org.objectweb.asm.Opcodes.ICONST_M1;
import static org.objectweb.asm.Opcodes.INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.NEW;
import static org.objectweb.asm.Opcodes.PUTSTATIC;

import io.canvasmc.horizon.service.transform.TransformPhase;
import io.canvasmc.horizon.service.transform.TransformationService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Bukkit builds its material and entity registries from enum constants before plugins load. */
public final class BukkitTypes implements TransformationService {
  private static final String MATERIAL = "org/bukkit/Material";
  private static final String ENTITY_TYPE = "org/bukkit/entity/EntityType";

  // Horizon's transformer is loaded before Minecraft. It cannot initialize ModItems or PortalGunVariant.
  private static final List<String> ITEMS = List.of(
      "PORTAL_GUN", "ORANGE_PORTAL_GUN", "BLUE_PORTAL_GUN", "GREEN_PORTAL_GUN",
      "AMETHYST_PORTAL_GUN", "NEON_PORTAL_GUN", "MONOCHROME_PORTAL_GUN",
      "COPPER_PORTAL_GUN", "ICE_PORTAL_GUN", "MAGMA_PORTAL_GUN",
      "CONTROL_BOARD", "PORTAL_CORE", "PORTAL_GUN_SHELL", "MINIATURE_BLACK_HOLE",
      "COOLING_UNIT", "AI_MODULE", "POTATOS");

  @Override
  public void preboot() {}

  @Override
  public int priority(TransformPhase phase) {
    return phase == TransformPhase.INITIALIZE ? 0 : -1;
  }

  @Override
  public boolean shouldTransform(Type type, ClassNode node) {
    return MATERIAL.equals(node.name) || ENTITY_TYPE.equals(node.name);
  }

  @Override
  public ClassNode transform(Type type, ClassNode node, TransformPhase phase) {
    var constants = new ArrayList<FieldNode>();
    for (var field : node.fields) {
      if ((field.access & ACC_ENUM) != 0) constants.add(field);
    }

    var additions = MATERIAL.equals(node.name) ? ITEMS : List.of("CARRIED_BLOCK");
    int first = constants.size();
    var clinit = method(node, "<clinit>");
    if (MATERIAL.equals(node.name)) {
      // CraftLegacy splits the enum at LEGACY_AIR, including for ordinal remapping.
      var ordinals = new HashMap<String, Integer>();
      for (int i = 0; i < constants.size(); i++) {
        var field = constants.get(i);
        if (field.name.equals("LEGACY_AIR")) first = i;
        if (i >= first) ordinals.put(field.name, i + additions.size());
      }
      if (ordinals.isEmpty()) throw new IllegalStateException("Missing legacy Bukkit materials");
      for (var instruction : clinit.instructions.toArray()) {
        if (instruction instanceof LdcInsnNode name && name.cst instanceof String value
            && ordinals.containsKey(value)) {
          clinit.instructions.set(name.getNext(), new LdcInsnNode(ordinals.get(value)));
        }
      }
    }

    String descriptor = type.getDescriptor();
    int position = node.fields.indexOf(constants.get(first - 1)) + 1;
    // Older Material constructors store the stack limit. Newer Paper reads it from the item registry.
    boolean stackLimit = node.methods.stream().anyMatch(method ->
        method.name.equals("<init>") && method.desc.equals("(Ljava/lang/String;III)V"));
    var extra = new MethodNode();
    for (int i = 0; i < additions.size(); i++) {
      var name = "PORTALIX_" + additions.get(i);
      var field = new FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL | ACC_ENUM, name, descriptor, null, null);
      node.fields.add(position + i, field);
      constants.add(first + i, field);
      extra.visitTypeInsn(NEW, node.name);
      extra.visitInsn(DUP);
      extra.visitLdcInsn(name);
      extra.visitLdcInsn(first + i);
      if (MATERIAL.equals(node.name)) {
        extra.visitInsn(ICONST_M1);
        if (stackLimit) extra.visitLdcInsn(name.endsWith("_GUN") ? 1 : 64);
        extra.visitMethodInsn(INVOKESPECIAL, node.name, "<init>",
            stackLimit ? "(Ljava/lang/String;III)V" : "(Ljava/lang/String;II)V", false);
      } else {
        extra.visitLdcInsn(name.toLowerCase(Locale.ROOT));
        extra.visitLdcInsn(Type.getObjectType("dev/portalix/paper/CraftCarriedBlock"));
        extra.visitInsn(ICONST_M1);
        extra.visitInsn(ICONST_0);
        extra.visitMethodInsn(INVOKESPECIAL, node.name, "<init>",
            "(Ljava/lang/String;ILjava/lang/String;Ljava/lang/Class;IZ)V", false);
      }
      extra.visitFieldInsn(PUTSTATIC, node.name, name, descriptor);
    }

    var values = method(node, "$values");
    for (var instruction : clinit.instructions) {
      if (instruction instanceof MethodInsnNode call
          && call.owner.equals(node.name) && call.name.equals(values.name)) {
        clinit.instructions.insertBefore(call, extra.instructions);
        break;
      }
    }
    values.instructions.clear();
    values.visitLdcInsn(constants.size());
    values.visitTypeInsn(ANEWARRAY, node.name);
    for (int i = 0; i < constants.size(); i++) {
      values.visitInsn(DUP);
      values.visitLdcInsn(i);
      values.visitFieldInsn(GETSTATIC, node.name, constants.get(i).name, descriptor);
      values.visitInsn(AASTORE);
    }
    values.visitInsn(ARETURN);

    for (var method : node.methods) {
      if (!method.name.equals("<init>")) continue;
      for (var instruction : method.instructions) {
        if (instruction instanceof MethodInsnNode call && call.owner.equals("org/bukkit/NamespacedKey")
            && call.name.equals("minecraft")) {
          call.owner = "dev/portalix/paper/BukkitNames";
          call.name = "key";
        }
      }
    }
    return node;
  }

  private static MethodNode method(ClassNode node, String name) {
    return node.methods.stream().filter(method -> method.name.equals(name)).findFirst().orElseThrow();
  }
}
