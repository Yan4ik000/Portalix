package dev.portalix.client;

import static dev.portalix.client.PortalixUpdateChecker.latestCompatibleUpdate;
import static org.junit.jupiter.api.Assertions.*;

import dev.portalix.client.PortalixUpdateChecker.Version;
import dev.portalix.client.compat.minecraft.ChatLinks;
import java.net.URI;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class PortalixUpdateCheckerTest {
  private static final String PREFIX = "Portalix-fabric-26.3-";
  private static final Version CURRENT = new Version(1, 4, 0);

  @BeforeAll static void bootstrap() {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
  }

  @Test void downloadUsesTheExactTagAndCompatibleJarAcrossPages() {
    var first = latestCompatibleUpdate("""
        [{"tag_name":"v1.4.1","assets":[{"name":"Portalix-fabric-26.3-1.4.1.jar","state":"uploaded"}]}]
        """, PREFIX, CURRENT, null);
    var latest = latestCompatibleUpdate("""
        [{"tag_name":"v.1.5.0","assets":[
          {"name":"Portalix-neoforge-26.3-1.5.0.jar","state":"uploaded"},
          {"name":"Portalix-fabric-26.3-1.5.0.jar","state":"uploaded"}]},
         {"tag_name":"1.6.0","assets":[{"name":"Portalix-fabric-26.2-1.6.0.jar","state":"uploaded"}]}]
        """, PREFIX, CURRENT, first);
    assertNotNull(latest);
    assertEquals(new Version(1, 5, 0), latest.version());
    assertSame(latest, latestCompatibleUpdate("[]", PREFIX, CURRENT, latest));
    var url = URI.create("https://github.com/Yan4ik000/Portalix/releases/download/v.1.5.0/Portalix-fabric-26.3-1.5.0.jar");
    var link = ChatLinks.openUrl(url, Component.literal("Portalix-fabric-26.3-1.5.0.jar"));
    var message = latest.message(CURRENT);
    var links = message.getSiblings().stream().map(Component::getStyle)
        .filter(style -> style.getClickEvent() != null).toList();
    assertEquals(1, links.size());
    assertEquals(link.getClickEvent(), links.getFirst().getClickEvent());
    assertEquals(link.getHoverEvent(), links.getFirst().getHoverEvent());
  }

  @Test void noDownloadForCurrentOrUnpublishedBuilds() {
    assertNull(latestCompatibleUpdate("""
        [{"tag_name":"1.4.0","assets":[{"name":"Portalix-fabric-26.3-1.4.0.jar","state":"uploaded"}]},
         {"tag_name":"1.4.1","assets":[{"name":"Portalix-fabric-26.3-1.4.1.jar","state":"new"}]},
         {"tag_name":"1.4.2","prerelease":true,"assets":[{"name":"Portalix-fabric-26.3-1.4.2.jar","state":"uploaded"}]},
         {"tag_name":"1.4.3","draft":true,"assets":[{"name":"Portalix-fabric-26.3-1.4.3.jar","state":"uploaded"}]}]
        """, PREFIX, CURRENT, null));
  }
}
