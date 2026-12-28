package dev.portalix.client.portal.scene;

import dev.portalix.client.ClientNetworking;
import dev.portalix.client.portal.camera.PortalCameraController;
import dev.portalix.network.portal.PortalCameraViewDemandPayload;
import dev.portalix.network.portal.PortalRecursiveViewDemandPayload;
import dev.portalix.network.portal.PortalViewBatchPayload;
import dev.portalix.network.portal.PortalViewDemandPayload;
import dev.portalix.portal.PortalLink;
import dev.portalix.portal.PortalLinkId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

record PortalViewDemand(List<PortalLink> frame, Set<List<PortalLink>> routes,
    int detachedDistance, List<PortalLink> waitingPath) {
  private static PortalViewDemand sent;

  static void invalidate() {
    sent = null;
  }

  static void request(List<PortalScenePlanner.View> plannedViews, List<PortalLink> cameraFrame) {
    boolean batches = ClientNetworking.canServerReceive(PortalViewBatchPayload.TYPE);
    boolean recursiveDemand = batches || ClientNetworking.canServerReceive(PortalRecursiveViewDemandPayload.TYPE);
    boolean cameraDemand = recursiveDemand || ClientNetworking.canServerReceive(PortalCameraViewDemandPayload.TYPE);
    if (!cameraDemand && !ClientNetworking.canServerReceive(PortalViewDemandPayload.TYPE)) return;
    var routes = new LinkedHashSet<List<PortalLink>>();
    for (int i = plannedViews.size() - 1; i >= 0; i--) {
      var view = plannedViews.get(i);
      if (view.bounds() == null) continue;
      if (!recursiveDemand && view.path().size() > PortalViewDemandPayload.LEGACY_MAX_VIEW_PATH) continue;
      routes.add(view.path());
      if (!batches && routes.size() == PortalViewDemandPayload.LEGACY_MAX_ROUTES) break;
    }
    var requested = new PortalViewDemand(cameraFrame, routes,
        cameraDemand ? PortalCameraController.requestedBoom() : 0,
        cameraDemand ? PortalCameraController.waitingPath() : List.of());
    // Send with the movement that produced this rendered frame, before another client tick advances it.
    if (requested.equals(sent)) return;
    if (batches) PortalViewBatchPayload.send(requested.cameraPayload(), ClientNetworking::sendToServer);
    else if (recursiveDemand)
      ClientNetworking.sendToServer(new PortalRecursiveViewDemandPayload(requested.cameraPayload()));
    else ClientNetworking.sendToServer(cameraDemand ? requested.cameraPayload() : requested.payload());
    sent = requested;
  }

  private static List<PortalLinkId> ids(List<PortalLink> path) {
    return path.stream().map(PortalLinkId::fromLink).toList();
  }

  private PortalViewDemandPayload payload() {
    return new PortalViewDemandPayload(ids(frame), routes.stream().map(PortalViewDemand::ids).toList());
  }

  private PortalCameraViewDemandPayload cameraPayload() {
    return new PortalCameraViewDemandPayload(payload(), detachedDistance, ids(waitingPath));
  }
}
