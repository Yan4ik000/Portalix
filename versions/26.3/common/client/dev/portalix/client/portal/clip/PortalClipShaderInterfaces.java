package dev.portalix.client.portal.clip;

import com.google.common.collect.MapMaker;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.frontend.shaders.SpvUtil;
import com.mojang.renderpearl.util.ShaderCompileException;
import dev.portalix.client.compat.minecraft.MinecraftShaderAbi;
import dev.portalix.client.compat.sodium.SodiumShaderAbi;
import java.nio.IntBuffer;
import java.util.BitSet;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.spvc.Spv;
import org.lwjgl.util.spvc.Spvc;
import org.lwjgl.util.spvc.SpvcReflectedResource;

public final class PortalClipShaderInterfaces {
  private record Stage(Identifier id, ShaderType type, String source, ShaderDefines defines) {}

  // An include can change on reload without changing either stage's source text.
  private final ConcurrentMap<Object, ConcurrentMap<Stage, BitSet>> locations =
      new MapMaker().weakKeys().makeMap();

  public String shader(PortalShaderCompiler compiler, String source, ShaderType type,
      ShaderDefines defines, LocalRef<Integer> varyingStart) throws ShaderCompileException {
    var shader = new MinecraftShaderAbi(compiler.pipeline().getShaders().get(type));
    if (defines.flags().contains("PORTALIX_CLIP")) {
      boolean hardwareClipping = PortalClipShaders.hardwareClipping();
      Integer location = varyingStart.get();
      if (location == null) {
        location = firstLocation(compiler, defines, type, source, hardwareClipping);
        varyingStart.set(location);
      }
      return PortalClipShaders.shader(shader, source, type == ShaderType.VERTEX, hardwareClipping, location);
    }
    return type == ShaderType.VERTEX && SodiumShaderAbi.terrain(shader)
        ? PortalClipShaders.shader(shader, source, true)
        : source;
  }

  private int firstLocation(PortalShaderCompiler compiler,
      ShaderDefines defines, ShaderType stage, String source, boolean hardwareClipping)
      throws ShaderCompileException {
    var stages = locations.computeIfAbsent(compiler.shaders(), ignored -> new ConcurrentHashMap<>());
    var vertex = stage(compiler, defines, stage, source, ShaderType.VERTEX);
    var fragment = stage(compiler, defines, stage, source, ShaderType.FRAGMENT);
    return firstFreeRange(occupied(compiler, stages, vertex),
        occupied(compiler, stages, fragment), hardwareClipping ? 7 : 8);
  }

  private static Stage stage(PortalShaderCompiler compiler, ShaderDefines defines,
      ShaderType current, String source, ShaderType type) throws ShaderCompileException {
    var id = compiler.pipeline().getShaders().get(type);
    String text = current == type ? source : id == null ? null : compiler.shaders().getShader(id, type);
    if (text == null)
      throw new ShaderCompileException("Missing " + type.getName() + " shader for " + compiler.pipeline().getLocation());
    return new Stage(id, type, text, defines);
  }

  private static BitSet occupied(PortalShaderCompiler compiler,
      ConcurrentMap<Stage, BitSet> stages, Stage stage) throws ShaderCompileException {
    try {
      return stages.computeIfAbsent(stage, key -> {
        // Reflect the actual shaderc interface after includes and pipeline defines are applied.
        try (var compiled = compiler.compile(key.id, key.source, key.type, key.defines)) {
          return occupiedLocations(compiled.spv().asIntBuffer(), key.type);
        } catch (ShaderCompileException failure) {
          throw new CompletionException(failure);
        }
      });
    } catch (CompletionException failure) {
      if (failure.getCause() instanceof ShaderCompileException shaderFailure) throw shaderFailure;
      throw failure;
    }
  }

  static BitSet occupiedLocations(IntBuffer spirv, ShaderType stage) throws ShaderCompileException {
    try (var stack = MemoryStack.stackPush()) {
      var handle = stack.mallocPointer(1);
      SpvUtil.throwIfError(Spvc.spvc_context_create(handle), "Creating shader reflection context");
      long context = handle.get(0);
      try {
        SpvUtil.throwIfError(Spvc.spvc_context_parse_spirv(context, spirv, spirv.remaining(), handle),
            "Parsing shader interface");
        SpvUtil.throwIfError(Spvc.spvc_context_create_compiler(context, Spvc.SPVC_BACKEND_NONE, handle.get(0),
            Spvc.SPVC_CAPTURE_MODE_TAKE_OWNERSHIP, handle), "Reflecting shader interface");
        long compiler = handle.get(0);
        SpvUtil.throwIfError(Spvc.spvc_compiler_create_shader_resources(compiler, handle), "Listing shader resources");
        var length = stack.mallocPointer(1);
        int kind = stage == ShaderType.VERTEX
            ? Spvc.SPVC_RESOURCE_TYPE_STAGE_OUTPUT : Spvc.SPVC_RESOURCE_TYPE_STAGE_INPUT;
        SpvUtil.throwIfError(Spvc.spvc_resources_get_resource_list_for_type(handle.get(0), kind, handle, length),
            "Listing shader interface variables");
        var occupied = new BitSet();
        int count = Math.toIntExact(length.get(0));
        if (count > 0) {
          for (var variable : SpvcReflectedResource.create(handle.get(0), count)) {
            int location = Spvc.spvc_compiler_has_decoration(compiler, variable.id(), Spv.SpvDecorationLocation)
                ? Spvc.spvc_compiler_get_decoration(compiler, variable.id(), Spv.SpvDecorationLocation) : -1;
            markLocations(compiler, variable.type_id(), location, occupied);
          }
        }
        return occupied;
      } finally {
        Spvc.spvc_context_destroy(context);
      }
    }
  }

  private static int markLocations(long compiler, int typeId, int start, BitSet occupied)
      throws ShaderCompileException {
    long type = Spvc.spvc_compiler_get_type_handle(compiler, typeId);
    int elements = 1;
    for (int axis = 0; axis < Spvc.spvc_type_get_num_array_dimensions(type); axis++) {
      int length = Spvc.spvc_type_get_array_dimension(type, axis);
      if (!Spvc.spvc_type_array_dimension_is_literal(type, axis)) {
        // RenderPearl uses the SPIR-V defaults when creating its graphics pipelines.
        long constant = Spvc.spvc_compiler_get_constant_handle(compiler, length);
        if (constant == 0) throw new ShaderCompileException("Unresolved array length in shader stage interface");
        length = Spvc.spvc_constant_get_scalar_u32(constant, 0, 0);
      }
      elements = Math.multiplyExact(elements, length);
    }
    if (Spvc.spvc_type_get_basetype(type) == Spvc.SPVC_BASETYPE_STRUCT) {
      int struct = Spvc.spvc_type_get_base_type_id(type);
      int next = start;
      for (int i = 0; i < elements; i++) {
        for (int member = 0; member < Spvc.spvc_type_get_num_member_types(type); member++) {
          if (Spvc.spvc_compiler_has_member_decoration(compiler, struct, member, Spv.SpvDecorationBuiltIn)) continue;
          if (Spvc.spvc_compiler_has_member_decoration(compiler, struct, member, Spv.SpvDecorationLocation))
            next = Spvc.spvc_compiler_get_member_decoration(compiler, struct, member, Spv.SpvDecorationLocation);
          next = markLocations(compiler, Spvc.spvc_type_get_member_type(type, member), next, occupied);
        }
      }
      return next;
    }
    if (start < 0) throw new ShaderCompileException("Shader interface variable has no location");
    int columnWidth = Spvc.spvc_type_get_bit_width(type) == 64 && Spvc.spvc_type_get_vector_size(type) > 2 ? 2 : 1;
    int count = Math.multiplyExact(elements, Spvc.spvc_type_get_columns(type) * columnWidth);
    int end = Math.addExact(start, count);
    occupied.set(start, end);
    return end;
  }

  static int firstFreeRange(BitSet vertex, BitSet fragment, int width) {
    var occupied = (BitSet) vertex.clone();
    occupied.or(fragment);
    for (int start = occupied.nextClearBit(0); ; ) {
      int next = occupied.nextSetBit(start);
      if (next < 0 || next - start >= width) return start;
      start = occupied.nextClearBit(next);
    }
  }
}
