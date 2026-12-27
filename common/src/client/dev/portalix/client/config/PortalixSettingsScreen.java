package dev.portalix.client.config;

import static dev.portalix.portal.PortalViewLimits.MAX_OTHER_RADIUS;
import static dev.portalix.portal.PortalViewLimits.MAX_OWN_RADIUS;
import static dev.portalix.portal.PortalViewLimits.MIN_OTHER_RADIUS;
import static dev.portalix.portal.PortalViewLimits.MIN_OWN_RADIUS;

import dev.portalix.client.PortalixClient;
import dev.portalix.client.compat.minecraft.GuiAccess;
import dev.portalix.client.compat.minecraft.SteppedSlider;
import dev.portalix.portal.PortalViewLimits;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;

public final class PortalixSettingsScreen extends Screen {
  private final Screen parent;
  private HeaderAndFooterLayout layout;
  private IntegerSlider ownSlider;
  private IntegerSlider otherSlider;
  private IntegerSlider recursionSlider;
  private MultiLineTextWidget limitLabel;
  private PortalViewLimits limits;
  private int renderDistance;
  private boolean showCrosshair;
  private int ownDistance;
  private int otherDistance;
  private int recursionDepth;
  private boolean ambientSound;

  public PortalixSettingsScreen(Screen parent) {
    super(Component.translatable("options.portalix.title"));
    this.parent = parent;
    var settings = PortalixClientSettings.get();
    showCrosshair = settings.showPortalCrosshair();
    ownDistance = settings.ownPortalRenderDistance();
    otherDistance = settings.otherPortalRenderDistance();
    recursionDepth = settings.portalRecursionDepth();
    ambientSound = settings.portalAmbientSound();
  }

  @Override
  protected void init() {
    layout = new HeaderAndFooterLayout(this);
    layout.addTitleHeader(title, font);
    int controlWidth = Math.min(310, width - 24);
    var options = layout.addToContents(LinearLayout.vertical().spacing(4));
    options.defaultCellSetting().alignHorizontallyCenter();
    options.addChild(CycleButton.onOffBuilder(showCrosshair).create(
        0, 0, controlWidth, 20, Component.translatable("options.portalix.crosshair"),
        (button, enabled) -> showCrosshair = enabled));
    options.addChild(CycleButton.onOffBuilder(ambientSound).create(
        0, 0, controlWidth, 20, Component.translatable("options.portalix.portal_ambient_sound"),
        (button, enabled) -> ambientSound = enabled));
    ownSlider = options.addChild(new IntegerSlider(controlWidth, "options.portalix.own_portal_distance",
        MIN_OWN_RADIUS, distance -> ownDistance = distance));
    otherSlider = options.addChild(new IntegerSlider(controlWidth, "options.portalix.other_portal_distance",
        MIN_OTHER_RADIUS, distance -> otherDistance = distance));
    recursionSlider = options.addChild(new IntegerSlider(controlWidth, "options.portalix.recursion_depth",
        0, depth -> recursionDepth = depth));
    limitLabel = options.addChild(new MultiLineTextWidget(CommonComponents.EMPTY, font)
        .setMaxWidth(controlWidth).setCentered(true));
    layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, button -> save()).width(200).build());
    layout.visitWidgets(this::addRenderableWidget);
    updateLimits();
  }

  @Override
  public void tick() {
    if (!PortalixClient.viewLimits().equals(limits) || minecraft.options.getEffectiveRenderDistance() != renderDistance)
      updateLimits();
  }

  private void updateLimits() {
    limits = PortalixClient.viewLimits();
    renderDistance = minecraft.options.getEffectiveRenderDistance();
    ownSlider.setRange(ownDistance, limits.maxOwnRadius());
    otherSlider.setRange(otherDistance, limits.maxOtherRadius());
    recursionSlider.setRange(recursionDepth, limits.maxRecursionDepth());
    var message = limits.equals(PortalViewLimits.UNRESTRICTED)
        ? Component.translatable("options.portalix.preview_limit",
            Math.min(renderDistance, MAX_OWN_RADIUS), Math.min(renderDistance, MAX_OTHER_RADIUS))
        : Component.translatable("options.portalix.server_limits",
            limits.maxOwnRadius(), limits.maxOtherRadius(), limits.maxRecursionDepth());
    limitLabel.setMessage(message.withColor(CommonColors.LIGHT_GRAY));
    repositionElements();
  }

  @Override
  protected void repositionElements() {
    layout.arrangeElements();
  }

  @Override
  public void onClose() {
    GuiAccess.setScreen(minecraft, parent);
  }

  private void save() {
    var settings = new PortalixClientSettings(showCrosshair, ownDistance, otherDistance, recursionDepth, ambientSound);
    if (!PortalixClientSettings.save(settings)) {
      GuiAccess.setScreen(minecraft, new AlertScreen(() -> GuiAccess.setScreen(minecraft, this),
          title, Component.translatable("options.portalix.save_error"), CommonComponents.GUI_BACK, false));
      return;
    }
    if (!ambientSound) PortalixClient.portals().stopAmbient();
    onClose();
  }

  private static final class IntegerSlider extends SteppedSlider {
    private final int min;
    private final Component label;
    private final IntConsumer change;
    private int range;
    private int displayed;

    IntegerSlider(int width, String label, int min, IntConsumer change) {
      super(width);
      this.min = min;
      this.label = Component.translatable(label);
      this.change = change;
    }

    void setRange(int preferred, int max) {
      range = max - min;
      active = range > 0;
      displayed = Math.min(preferred, max);
      // A server update changes the handle position without editing the saved preference.
      value = position(displayed);
      updateMessage();
    }

    private double position(int number) {
      return range > 0 ? (double) (number - min) / range : 0;
    }

    @Override
    protected void step(int direction) {
      if (active) setValue(position(displayed + direction));
    }

    @Override
    protected void updateMessage() {
      setMessage(CommonComponents.optionNameValue(label, Component.literal(Integer.toString(displayed))));
    }

    @Override
    protected void applyValue() {
      int next = min + (int) Math.round(value * range);
      value = position(next);
      if (displayed == next) return;
      displayed = next;
      change.accept(next);
    }
  }
}
