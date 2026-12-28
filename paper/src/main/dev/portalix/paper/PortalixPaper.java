package dev.portalix.paper;

import dev.portalix.paper.network.PaperNetworking;
import io.canvasmc.horizon.service.entrypoint.ServerPostBootstrapEntrypoint;

public final class PortalixPaper implements ServerPostBootstrapEntrypoint {
  // Horizon 1.0.0 invokes this entry point under "server_bootstrap" despite the name in its Javadoc.
  @Override
  public void onInitialize() {
    PaperNetworking.register();
  }
}
