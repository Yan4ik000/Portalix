package dev.portalix.client.portal.clip;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.BitSet;
import org.junit.jupiter.api.Test;
import org.lwjgl.util.shaderc.Shaderc;

final class PortalClipShaderInterfacesTest {
  @Test
  void reflectsWideMatricesNestedArraysAndSparseBlockMembers() throws Exception {
    String source = """
        #version 450
        struct Pair { vec2 uv; dvec3 normal; };
        layout(location = 1) out Data { Pair pairs[2]; mat2 basis; } data;
        layout(constant_id = 0) const int columns = 2;
        layout(location = 10) out dmat2x3 wide[columns];
        out Sparse { layout(location = 20) vec4 color; layout(location = 27) dvec4 tangent; } sparseData;
        void main() { gl_Position = vec4(0); }
        """;
    long compiler = Shaderc.shaderc_compiler_initialize();
    long result = Shaderc.shaderc_compile_into_spv(compiler, source, Shaderc.shaderc_vertex_shader,
        "clip-interface.vert", "main", 0);
    try {
      assertEquals(Shaderc.shaderc_compilation_status_success, Shaderc.shaderc_result_get_compilation_status(result),
          Shaderc.shaderc_result_get_error_message(result));
      var expected = new BitSet();
      expected.set(1, 9);
      expected.set(10, 18);
      expected.set(20);
      expected.set(27, 29);
      var spirv = Shaderc.shaderc_result_get_bytes(result).asIntBuffer();
      assertEquals(expected, PortalClipShaderInterfaces.occupiedLocations(spirv, ShaderType.VERTEX));
    } finally {
      Shaderc.shaderc_result_release(result);
      Shaderc.shaderc_compiler_release(compiler);
    }
  }

  @Test
  void findsOneContiguousRangeAcrossBothStages() {
    var vertex = new BitSet();
    vertex.set(0, 4);
    vertex.set(18);
    var fragment = new BitSet();
    fragment.set(10, 11);

    assertEquals(11, PortalClipShaderInterfaces.firstFreeRange(vertex, fragment, 7));
    assertEquals(19, PortalClipShaderInterfaces.firstFreeRange(vertex, fragment, 8));
    assertEquals(5, vertex.cardinality());
    assertEquals(1, fragment.cardinality());
  }
}
