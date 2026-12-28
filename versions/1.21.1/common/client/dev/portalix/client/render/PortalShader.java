package dev.portalix.client.render;

import static org.lwjgl.opengl.GL33C.*;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.portalix.PortalixMod;
import dev.portalix.client.compat.ShaderBackend;
import dev.portalix.client.compat.minecraft.GunVertexAbi;
import dev.portalix.client.portal.clip.PortalClipShaders;
import dev.portalix.client.portal.clip.PortalClipping;
import dev.portalix.client.portal.clip.PortalShaderInterface;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

/** 1.21.1 predates render pipelines and dynamic uniform blocks. Keep the shared
 * shader sources and provide their transforms as ordinary uniforms. */
public final class PortalShader {
  public enum Program {
    GUN("gun_mesh", "gun_mesh", "", GunVertexAbi.FORMAT),
    ICON("gun_mesh", "gun_icon", "#define EMISSIVE", GunVertexAbi.FORMAT),
    EMISSIVE("gun_mesh", "gun_mesh", "#define EMISSIVE", GunVertexAbi.FORMAT),
    INDICATOR("gun_indicator", "gun_indicator", "#define PORTALIX_TOWARD_CAMERA -1", GunVertexAbi.FORMAT),
    COMPOSITE("shot_light_composite", "shot_light_composite", "", null),
    PARTICLE("effect_particle", "effect_particle", """
        uniform ivec4 PortalixMaterial;
        #define PARTICLE_OVERBRIGHT PortalixMaterial.x
        #define PARTICLE_SPRITECARD PortalixMaterial.y
        #define PARTICLE_TINTED PortalixMaterial.z
        #define PARTICLE_LINEAR_OUTPUT PortalixMaterial.w"""),
    MARKER("portal_marker", "portal_marker", ""),
    SURFACE("portal", "portal", "#define PORTALIX_TEMPORAL\n#define PORTALIX_LEGACY"),
    RIM("portal_particle", "portal_particle", ""),
    TINTED_RIM("portal_particle", "portal_particle", "#define PORTALIX_TINTED_PARTICLE"),
    REFRACTION("portal_particle", "portal_particle_refract", ""),
    IRIS_HAND("portal", "portal", "#define PORTALIX_IRIS_HAND"),
    IRIS_VIEW("portal", "portal", "#define PORTALIX_IRIS_VIEW"),
    HAND_DEPTH("portal", "portal_hand_depth", "");

    private final String vertex;
    private final String fragment;
    private final String defines;
    private final VertexFormat format;

    Program(String vertex, String fragment, String defines) {
      this(vertex, fragment, defines, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    Program(String vertex, String fragment, String defines, VertexFormat format) {
      this.vertex = vertex + ".vsh";
      this.fragment = fragment + ".fsh";
      this.defines = defines;
      this.format = format;
    }

    private boolean irisOnly() {
      return this == IRIS_HAND || this == IRIS_VIEW || this == HAND_DEPTH;
    }

    public PortalShader shader() {
      var shader = current.linked[ordinal()];
      if (shader == null) throw new IllegalStateException("Unloaded portal shader " + this);
      return shader;
    }
  }

  public record Sources(Map<String, String> files, boolean particles, boolean portalParticles, boolean portals) {
    public Sources {
      files = Map.copyOf(files);
    }
  }

  private static final class Programs {
    final Sources sources;
    final PortalShader[] linked = new PortalShader[Program.values().length];
    final Map<String, PortalShader> customParticles = new HashMap<>();

    Programs(Sources sources) {
      this.sources = sources;
    }

    void delete() {
      for (var shader : linked)
        if (shader != null) glDeleteProgram(shader.program);
      for (var shader : customParticles.values()) glDeleteProgram(shader.program);
    }
  }

  private static final Programs EMPTY = new Programs(new Sources(Map.of(), false, false, false));
  private static Programs current = EMPTY;
  private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*#moj_import\\s+<([^>]+)>");
  private static final Pattern VERSION = Pattern.compile("(?m)^\\s*#version[^\\n]*");
  private final Map<String, Integer> uniforms = new HashMap<>();
  private final int program;
  private boolean clipBlock;

  // Resolve includes and patch each distinct stage once on the resource preparation worker.
  public static Map<String, String> prepare(Function<ResourceLocation, byte[]> resources, boolean iris) {
    var prepared = new HashMap<String, String>();
    for (var key : Program.values()) {
      if (key.irisOnly() && !iris) continue;
      for (var file : new String[] {key.vertex, key.fragment}) {
        if (prepared.containsKey(file)) continue;
        var source = source(resources, PortalixMod.id("shaders/core/" + file), new HashSet<>());
        if (key.format != null)
          source = PortalClipShaders.patch(source, file.endsWith(".vsh"), false,
              new PortalShaderInterface(true, false, ""), false, PortalClipShaders.ClipAbi.VANILLA);
        prepared.put(file, source);
      }
    }
    return prepared;
  }

  public static Sources sources() {
    return current.sources;
  }

  public static void load(Sources prepared) {
    // A texture-only reload keeps the linked programs and their uniform locations.
    if (prepared.equals(current.sources)) return;
    var next = new Programs(prepared);
    // Submit all links before the first status query. Drivers can compile in parallel,
    // and programs with identical stages share the compiled shader object.
    try (var batch = new Batch(prepared)) {
      for (var key : Program.values()) {
        if (key == Program.PARTICLE && !prepared.particles) continue;
        if (key.irisOnly() && ShaderBackend.INSTANCE == null) continue;
        next.linked[key.ordinal()] = new PortalShader(batch, key, key.defines);
      }
      batch.check();
      for (var key : Program.values()) {
        var shader = next.linked[key.ordinal()];
        if (shader != null) shader.check(key);
      }
    } catch (RuntimeException | Error failure) {
      next.delete();
      throw failure;
    }
    // The old programs and all their material switches stay usable while a failed
    // resource reload recovers. Publish the entire new set together on the render thread.
    var previous = current;
    current = next;
    previous.delete();
  }

  static PortalShader particle(int overbright, boolean spritecard, boolean tinted, boolean linear) {
    var programs = current;
    if (programs.sources.particles) return Program.PARTICLE.shader();
    // Keep preprocessor switches for resource pack shaders.
    var defines = "#define PARTICLE_OVERBRIGHT " + overbright
        + "\n#define PARTICLE_SPRITECARD " + (spritecard ? 1 : 0)
        + "\n#define PARTICLE_TINTED " + (tinted ? 1 : 0)
        + "\n#define PARTICLE_LINEAR_OUTPUT " + (linear ? 1 : 0);
    return programs.customParticles.computeIfAbsent(defines, flags -> {
      try (var batch = new Batch(programs.sources)) {
        var shader = new PortalShader(batch, Program.PARTICLE, flags);
        try {
          batch.check();
          shader.check(Program.PARTICLE);
          return shader;
        } catch (RuntimeException | Error failure) {
          glDeleteProgram(shader.program);
          throw failure;
        }
      }
    });
  }

  private PortalShader(Batch batch, Program key, String defines) {
    program = glCreateProgram();
    try {
      String vertexDefines = defines;
      if ((key == Program.TINTED_RIM && batch.sources.portalParticles)
          || ((key == Program.IRIS_HAND || key == Program.IRIS_VIEW) && batch.sources.portals))
        vertexDefines = "";
      glAttachShader(program, batch.stage(key.vertex, vertexDefines));
      glAttachShader(program, batch.stage(key.fragment, defines));
      if (key.format != null) {
        var attributes = key.format.getElementAttributeNames();
        for (int i = 0; i < attributes.size(); i++) glBindAttribLocation(program, i, attributes.get(i));
      }
      glLinkProgram(program);
    } catch (RuntimeException | Error failure) {
      glDeleteProgram(program);
      throw failure;
    }
  }

  private void check(Program key) {
    if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
      throw new IllegalStateException("Cannot link " + key + ": " + glGetProgramInfoLog(program));
    if (key.format != null) clipBlock = PortalClipping.configure(program);
  }

  private static final class Batch implements AutoCloseable {
    private record Stage(String file, String defines) {}

    private final Sources sources;
    private final Map<Stage, Integer> stages = new HashMap<>();

    Batch(Sources sources) {
      this.sources = sources;
    }

    int stage(String file, String defines) {
      var key = new Stage(file, defines);
      var previous = stages.get(key);
      if (previous != null) return previous;
      String body = sources.files.get(file);
      if (body == null) throw new IllegalArgumentException("Unprepared portal shader " + file);
      String source = GL.getCapabilities().OpenGL33
          ? "#version 330\n" + defines + "\n" + body
          : "#version 150\n#extension GL_ARB_shader_bit_encoding : enable\n" + defines
              + "\n" + body.replace("layout(location = 0) out", "out");
      int shader = glCreateShader(file.endsWith(".vsh") ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER);
      stages.put(key, shader);
      glShaderSource(shader, source);
      glCompileShader(shader);
      return shader;
    }

    void check() {
      stages.forEach((stage, shader) -> {
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE)
          throw new IllegalStateException("Cannot compile " + stage + ": " + glGetShaderInfoLog(shader));
      });
    }

    @Override
    public void close() {
      for (int shader : stages.values()) glDeleteShader(shader);
    }
  }

  private static String source(Function<ResourceLocation, byte[]> resources, ResourceLocation id,
      Set<ResourceLocation> included) {
    if (!included.add(id)) return "";
    var text = VERSION.matcher(new String(resources.apply(id), StandardCharsets.UTF_8)).replaceAll("");
    return IMPORT.matcher(text).replaceAll(match -> {
      String body = switch (match.group(1)) {
        case "minecraft:dynamictransforms.glsl" ->
            "uniform mat4 ModelViewMat, TextureMat; uniform vec4 ColorModulator; uniform vec3 ModelOffset;";
        case "minecraft:projection.glsl" -> "uniform mat4 ProjMat;";
        default -> source(resources, ResourceLocation.parse(match.group(1)).withPrefix("shaders/include/"), included);
      };
      return java.util.regex.Matcher.quoteReplacement("\n" + body + "\n");
    });
  }

  public static void clear() {
    var previous = current;
    current = EMPTY;
    previous.delete();
  }

  public void use() {
    glUseProgram(program);
    if (clipBlock) PortalClipping.bind();
  }

  public void transforms(Matrix4fc projection, Matrix4fc modelView, Matrix4fc texture,
      Vector4fc tint, Vector3fc offset) {
    use();
    matrix("ProjMat", projection);
    matrix("ModelViewMat", modelView);
    matrix("TextureMat", texture);
    glUniform4f(uniform("ColorModulator"), tint.x(), tint.y(), tint.z(), tint.w());
    vector("ModelOffset", offset);
  }

  public void matrix(String name, Matrix4fc matrix) {
    int location = uniform(name);
    if (location < 0) return;
    try (var stack = MemoryStack.stackPush()) {
      glUniformMatrix4fv(location, false, matrix.get(stack.mallocFloat(16)));
    }
  }

  public void vector(String name, Vector3fc value) {
    glUniform3f(uniform(name), value.x(), value.y(), value.z());
  }

  public int uniform(String name) {
    var cached = uniforms.get(name);
    if (cached != null) return cached;
    int location = glGetUniformLocation(program, name);
    uniforms.put(name, location);
    return location;
  }
}
