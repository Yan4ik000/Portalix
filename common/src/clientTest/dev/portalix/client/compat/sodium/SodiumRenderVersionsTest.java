package dev.portalix.client.compat.sodium;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SodiumRenderVersionsTest {
  @Test
  void acceptsReleaseNumbersWithMinecraftBuildMetadata() {
    assertTrue(SodiumRenderVersions.isStable("0.8.12"));
    assertTrue(SodiumRenderVersions.isStable("0.9.4+mc26.3"));
    assertTrue(SodiumRenderVersions.isStable("0.10.0+mc26.1.2"));
  }

  @Test
  void rejectsPrereleasesRegardlessOfTheirVersionNumber() {
    assertFalse(SodiumRenderVersions.isStable("0.9.0-beta.1+mc26.1.2"));
    assertFalse(SodiumRenderVersions.isStable("0.10.0-alpha.2"));
    assertFalse(SodiumRenderVersions.isStable("1.0.0-rc.1+mc26.3"));
    assertFalse(SodiumRenderVersions.isStable("1.0.0-SNAPSHOT+mc26.3-build.2"));
    assertFalse(SodiumRenderVersions.isStable("1.0.0+mc26.3-local"));
  }
}
