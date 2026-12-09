package dev.portalix.test.client;

import java.util.LinkedHashMap;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;

public final class IrisRegressionEnvironment implements ClientRegressionRunner.ShaderEnvironment {
  @Override
  public void prepareFirstShaderEnable() {
    toggleShaders(false);
    // The suite starts with shaders on. Recreate the material state of a game started with shaders off.
    WorldRenderingSettings.INSTANCE.setBlockStateIds(null);
  }

  @Override
  public void enableShaders() {
    toggleShaders(true);
  }

  private static void toggleShaders(boolean enabled) {
    try {
      net.irisshaders.iris.Iris.toggleShaders(net.minecraft.client.Minecraft.getInstance(), enabled);
    } catch (java.io.IOException failure) {
      throw new java.io.UncheckedIOException("Cannot toggle shaders", failure);
    }
  }

  @Override
  public ClientRegressionRunner.ShaderConfiguration verify() {
    var settings = new LinkedHashMap<String, String>();
    ClientAssertions.check(net.irisshaders.iris.Iris.getIrisConfig().areShadersEnabled(),
        "Iris shader configuration is disabled");
    String shader = net.irisshaders.iris.Iris.getCurrentPackName();
    String expected = System.getProperty("portalix.test.shaderPack");
    ClientAssertions.check(expected != null && expected.equals(shader),
        "Expected shader pack " + expected + "; actual pack " + shader);
    var pack = net.irisshaders.iris.Iris.getCurrentPack().orElseThrow(() -> new AssertionError("Active shader pack missing"));
    String shaderProfile = pack.getProfileInfo();
    ClientAssertions.check(shaderProfile.equals("Profile: HIGH (+0 options changed by user)"),
        "The shader pack must use its unmodified default settings: " + shaderProfile);
    var shaderOptions = pack.getShaderPackOptions();
    var values = shaderOptions.getOptionValues();
    shaderOptions.getOptionSet().getBooleanOptions().keySet().stream().sorted().forEach(
        name -> settings.put(name, Boolean.toString(values.getBooleanValueOrDefault(name))));
    shaderOptions.getOptionSet().getStringOptions().keySet().stream().sorted().forEach(
        name -> settings.put(name, values.getStringValueOrDefault(name)));
    return new ClientRegressionRunner.ShaderConfiguration(shader, shaderProfile, settings);
  }
}
