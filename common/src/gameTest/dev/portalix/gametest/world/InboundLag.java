package dev.portalix.gametest.world;

import dev.portalix.gametest.Course;
import dev.portalix.gametest.world.mixin.ChannelAccess;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.local.LocalChannel;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

/** Only the integrated client's inbound queue. Keep packet order and read boundaries intact. */
public final class InboundLag extends ChannelInboundHandlerAdapter implements AutoCloseable {
  private record Delivery(Object message, long ready) {}

  private final Channel channel;
  private final ArrayDeque<Delivery> deliveries = new ArrayDeque<>();
  private final long nanos;
  private final long installedAt;
  private volatile int delivered;
  private boolean paused;
  private boolean scheduled;

  public InboundLag(Course course, int millis) {
    channel = course.readClient(mc ->
        ((ChannelAccess) (Object) mc.getConnection().getConnection()).portalix$channel());
    if (!(channel instanceof LocalChannel))
      throw new IllegalStateException("Delay simulation only supports an integrated server");
    nanos = TimeUnit.MILLISECONDS.toNanos(millis);
    installedAt = System.nanoTime();
    channel.eventLoop().submit(() -> {
      var pipeline = channel.pipeline();
      pipeline.addBefore("packet_handler", "portalix-gametest-lag", this);
    }).syncUninterruptibly();
  }

  int delivered() {
    return delivered;
  }

  public void pause(boolean stop) {
    channel.eventLoop().submit(() -> {
      paused = stop;
      if (!paused) drain(channel.pipeline().context(this));
    }).syncUninterruptibly();
  }

  @Override public void channelRead(ChannelHandlerContext context, Object message) {
    deliveries.addLast(new Delivery(message, System.nanoTime() - installedAt + nanos));
    drain(context);
  }

  @Override public void channelReadComplete(ChannelHandlerContext context) {
    deliveries.addLast(new Delivery(null, System.nanoTime() - installedAt + nanos));
    drain(context);
  }

  private void drain(ChannelHandlerContext context) {
    if (scheduled || paused) return;
    while (!deliveries.isEmpty()) {
      long delay = deliveries.getFirst().ready - (System.nanoTime() - installedAt);
      if (delay > 0) {
        scheduled = true;
        context.executor().schedule(() -> {
          scheduled = false;
          drain(context);
        }, delay, TimeUnit.NANOSECONDS);
        return;
      }
      deliverNext(context);
    }
  }

  private void deliverNext(ChannelHandlerContext context) {
    var item = deliveries.removeFirst();
    if (item.message == null) context.fireChannelReadComplete();
    else {
      delivered++;
      context.fireChannelRead(item.message);
    }
  }

  @Override public void handlerRemoved(ChannelHandlerContext context) {
    while (!deliveries.isEmpty()) deliverNext(context);
  }

  @Override public void close() {
    channel.eventLoop().submit(() -> {
      if (channel.pipeline().context(this) != null) channel.pipeline().remove(this);
    }).syncUninterruptibly();
  }
}
