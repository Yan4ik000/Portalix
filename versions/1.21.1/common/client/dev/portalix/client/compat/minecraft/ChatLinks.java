package dev.portalix.client.compat.minecraft;

import java.net.URI;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

public final class ChatLinks {
  private ChatLinks() {}

  public static Style openUrl(URI url, Component tooltip) {
    return Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url.toString()))
        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, tooltip));
  }
}
