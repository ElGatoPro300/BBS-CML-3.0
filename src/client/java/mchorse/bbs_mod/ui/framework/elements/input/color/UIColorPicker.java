package mchorse.bbs_mod.ui.framework.elements.input.color;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.ui.ValueColors;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUITreeEventListener;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.ColorChannelMath;
import mchorse.bbs_mod.utils.colors.ColorPickerMode;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * BBS CML 3.0 color picker orchestrator: dark Aurora surface, SV/Hue/Alpha field,
 * RGB / HSV / HEX mode tabs with numeric trackpads, quick Copy/Paste/Favorite actions,
 * and favorite + recent color palettes. Supports compact {@link #embedded(int)} mode.
 */
public class UIColorPicker extends UIElement implements IUITreeEventListener
{
    private static final int DRAG_HSV_PICKER = 1;
    private static final int DRAG_HUE = 2;
    private static final int DRAG_HSV_ALPHA = 3;
    private static final int DRAG_RGB_RED = 1;
    private static final int DRAG_RGB_GREEN = 2;
    private static final int DRAG_RGB_BLUE = 3;
    private static final int DRAG_RGB_ALPHA = 4;

    private static final int POPUP_WIDTH = 216;
    private static final int POPUP_PADDING = 6;
    private static final int HEADER_HEIGHT = 20;
    private static final int DIVIDER_Y = 30;
    private static final int FIELD_TOP = 35;
    private static final int HSV_HEIGHT = 136;
    private static final int HSV_SLIDER_WIDTH = 14;
    private static final int HSV_SLIDER_GAP = 6;
    private static final int RGB_SLIDER_HEIGHT = 56;
    private static final int SECTION_GAP = 6;
    private static final int PALETTE_LABEL_HEIGHT = 12;
    private static final int PALETTE_GAP = 6;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;

    private static final ValueColors RECENT_COLORS_FALLBACK = new ValueColors("recent");

    public Color color = new Color();
    public Consumer<Integer> callback;

    public UITextbox input;
    public UIColorPalette recent;
    public UIColorPalette favorite;

    public boolean editAlpha;

    public Area picker = new Area();
    public Area hue = new Area();
    public Area red = new Area();
    public Area green = new Area();
    public Area blue = new Area();
    public Area alpha = new Area();
    public Area preview = new Area();

    private final UIColorPickerRenderer renderer = new UIColorPickerRenderer();
    private final Color hsv = new Color();
    private final UIColorChannelBar channelBar;
    private final UIIcon copyButton;
    private final UIIcon pasteButton;
    private final UIIcon favoriteButton;
    private final Area hexHeaderArea = new Area();

    private boolean embedded;
    private int embeddedHeaderInset;
    private int dragging = -1;
    private Runnable gestureStarted;
    private Runnable gestureEnded;

    public static void renderAlphaPreviewQuad(Batcher2D batcher, int x1, int y1, int x2, int y2, Color color)
    {
        UIColorPickerRenderer.renderAlphaPreviewQuad(batcher, x1, y1, x2, y2, color);
    }

    public UIColorPicker(Consumer<Integer> callback)
    {
        super();

        this.callback = callback;

        this.input = new UITextbox(7, this::applyColorFromHexInput)
        {
            @Override
            public void unfocus(UIContext context)
            {
                super.unfocus(context);

                UIColorPicker.this.syncHexInputAfterEdit();
            }
        };
        this.input.context((menu) -> menu.action(Icons.FAVORITE, UIKeys.COLOR_CONTEXT_FAVORITES_ADD, () -> this.addToFavorites(this.color)));

        this.copyButton = new UIIcon(Icons.COPY, (b) -> Window.setClipboard(this.color.stringify(this.editAlpha)));
        this.copyButton.tooltip(UIKeys.COLOR_COPY, Direction.TOP);

        this.pasteButton = new UIIcon(Icons.PASTE, (b) -> this.pasteColorFromClipboard());
        this.pasteButton.tooltip(UIKeys.COLOR_PASTE, Direction.TOP);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) -> this.toggleCurrentFavorite());

        this.channelBar = new UIColorChannelBar(
            this::setMode,
            this::applyChannelField,
            this::applyAlphaField
        );

        this.recent = new UIColorPalette((c) ->
        {
            this.setColor(c.getARGBColor());
            this.notifyColorChanged();
        }).colors(this.getRecentColors().getCurrentColors());
        this.recent.context((menu) ->
        {
            int index = this.recent.getIndex(this.getContext());

            if (this.recent.hasColor(index))
            {
                menu.action(Icons.FAVORITE, UIKeys.COLOR_CONTEXT_FAVORITES_ADD, () -> this.addToFavorites(this.recent.colors.get(index)));
            }
        });

        this.favorite = new UIColorPalette((c) ->
        {
            this.setColor(c.getARGBColor());
            this.notifyColorChanged();
        }).colors(BBSSettings.favoriteColors.getCurrentColors());
        this.favorite.context((menu) ->
        {
            int index = this.favorite.getIndex(this.getContext());

            if (this.favorite.hasColor(index))
            {
                menu.action(Icons.REMOVE, UIKeys.COLOR_CONTEXT_FAVORITES_REMOVE, () -> this.removeFromFavorites(index));
            }
        });

        this.eventPropagataion(EventPropagation.BLOCK_INSIDE).add(
            this.copyButton, this.pasteButton, this.favoriteButton,
            this.channelBar.modeStrip, this.channelBar.channelBlock, this.input,
            this.favorite, this.recent
        );

        this.setMode(ColorPickerMode.RGB);
        this.updateFavoriteButton();
    }

    /** Fits a permanent compact HSV field into its parent without popup chrome or palettes. */
    public UIColorPicker embedded()
    {
        return this.embedded(0);
    }

    public UIColorPicker embedded(int headerInset)
    {
        this.embedded = true;
        this.embeddedHeaderInset = Math.max(0, headerInset);
        this.copyButton.setVisible(false);
        this.pasteButton.setVisible(false);
        this.favoriteButton.setVisible(false);
        this.channelBar.setVisible(false, false);
        this.input.setVisible(true);
        this.favorite.setVisible(false);
        this.recent.setVisible(false);

        return this;
    }

    /**
     * Tells when a drag over the picker begins and when it is over, so edits collapse into one undo step.
     */
    public UIColorPicker gesture(Runnable started, Runnable ended)
    {
        this.gestureStarted = started;
        this.gestureEnded = ended;

        return this;
    }

    public UIColorPicker editAlpha()
    {
        this.editAlpha = true;
        this.input.textbox.setLength(9);
        this.channelBar.enableAlpha();
        this.channelBar.sync(this.color, this.hsv);

        return this;
    }

    public void setMode(ColorPickerMode mode)
    {
        this.channelBar.setMode(mode);

        if (!this.embedded)
        {
            boolean hexMode = this.channelBar.getMode() == ColorPickerMode.HEX;

            this.channelBar.setVisible(true, hexMode);
            this.input.setVisible(hexMode);
        }

        this.channelBar.sync(this.color, this.hsv);
        this.resize();
    }

    public void updateField()
    {
        this.channelBar.sync(this.color, this.hsv);

        if (!this.input.isFocused())
        {
            this.syncHexInputAfterEdit();
        }

        this.updateFavoriteButton();
    }

    public void setColor(int color)
    {
        this.setValue(color);
        this.updateField();
    }

    public void setValue(int color)
    {
        this.color.set(color, this.editAlpha);
        this.syncHsvFromColor();
    }

    public void setup(int x, int y)
    {
        this.xy(x, y);
    }

    public void renderRect(Batcher2D batcher, int x1, int y1, int x2, int y2)
    {
        UIColorPickerRenderer.renderRect(batcher, this.color, this.editAlpha, x1, y1, x2, y2);
    }

    protected void callback()
    {
        if (this.callback != null)
        {
            this.callback.accept(this.editAlpha ? this.color.getARGBColor() : this.color.getRGBColor());
        }
    }

    private void applyChannelField(int channel, float value)
    {
        ColorChannelMath.applyChannel(this.color, this.hsv, this.channelBar.getMode(), channel, value);
        this.notifyColorChanged();
    }

    private void applyAlphaField(float value)
    {
        ColorChannelMath.applyAlpha(this.color, this.hsv, this.channelBar.getMode(), value);
        this.notifyColorChanged();
    }

    private void syncHexInputAfterEdit()
    {
        this.input.setText(this.color.stringify(this.editAlpha));
    }

    private void applyColorFromHexInput(String string)
    {
        if (!ColorChannelMath.isCompleteHex(string))
        {
            return;
        }

        this.setValue(Colors.parse(string));
        this.notifyColorChanged();
    }

    private void pasteColorFromClipboard()
    {
        Integer parsed = ColorChannelMath.tryParseHex(Window.getClipboard());

        if (parsed != null)
        {
            this.setColor(parsed);
            this.notifyColorChanged();
        }
    }

    private void notifyColorChanged()
    {
        this.updateField();
        this.callback();
    }

    private void syncHsvFromColor()
    {
        Colors.RGBtoHSV(this.hsv, this.color.r, this.color.g, this.color.b);
        this.hsv.a = this.color.a;
    }

    private void syncColorFromHsv()
    {
        Colors.HSVtoRGB(this.color, this.hsv.r, this.hsv.g, this.hsv.b);
        this.color.a = this.hsv.a;
    }

    private ValueColors getRecentColors()
    {
        return BBSSettings.recentColors == null ? RECENT_COLORS_FALLBACK : BBSSettings.recentColors;
    }

    private int findFavoriteIndex(Color target)
    {
        List<Color> colors = BBSSettings.favoriteColors.getCurrentColors();
        int argb = target.getARGBColor();

        for (int i = 0; i < colors.size(); i++)
        {
            if (colors.get(i).getARGBColor() == argb)
            {
                return i;
            }
        }

        return -1;
    }

    private void toggleCurrentFavorite()
    {
        int existing = this.findFavoriteIndex(this.color);

        if (existing >= 0)
        {
            this.removeFromFavorites(existing);
        }
        else
        {
            this.addToFavorites(this.color);
        }
    }

    private void updateFavoriteButton()
    {
        boolean favored = this.findFavoriteIndex(this.color) >= 0;

        this.favoriteButton.iconColor(favored ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favored ? UIKeys.COLOR_CONTEXT_FAVORITES_REMOVE : UIKeys.COLOR_CONTEXT_FAVORITES_ADD,
            Direction.TOP
        );
    }

    private void addToRecent()
    {
        this.getRecentColors().addColor(this.color);
    }

    private void addToFavorites(Color color)
    {
        BBSSettings.favoriteColors.addColor(color);
        this.updateFavoriteButton();
        this.resize();
    }

    private void removeFromFavorites(int index)
    {
        BBSSettings.favoriteColors.remove(index);
        this.updateFavoriteButton();
        this.resize();
    }

    private void closePicker()
    {
        this.removeFromParent();
        this.addToRecent();
    }

    @Override
    public void resize()
    {
        if (this.embedded)
        {
            this.resizeEmbedded();

            return;
        }

        PickerLayout layout = this.createLayout();

        this.w(layout.width);
        this.h(layout.height);

        if (this.resizer != null)
        {
            this.resizer.apply(this.area);
        }

        this.afterResizeApplied();
        this.applyLayout(layout);

        this.copyButton.resize();
        this.pasteButton.resize();
        this.favoriteButton.resize();
        this.channelBar.resize();
        this.input.resize();
        this.favorite.resize();
        this.recent.resize();

        if (this.resizer != null)
        {
            this.resizer.postApply(this.area);
        }
    }

    private void resizeEmbedded()
    {
        if (this.resizer != null)
        {
            this.resizer.apply(this.area);
        }

        this.afterResizeApplied();

        int width = Math.max(1, this.area.w - 10);
        int height = Math.max(1, this.area.h - 35);
        int sliders = this.editAlpha ? 30 : 14;

        this.input.set(this.area.x + 5 + this.embeddedHeaderInset, this.area.y + 4, Math.max(1, width - 26 - this.embeddedHeaderInset), 20);
        this.preview.set(this.area.ex() - 25, this.area.y + 4, 20, 20);
        this.picker.set(this.area.x + 5, this.area.y + 30, Math.max(1, width - sliders), height);
        this.hue.set(this.picker.ex() + 4, this.picker.y, 10, height);
        this.alpha.set(this.editAlpha ? this.hue.ex() + 4 : 0, this.picker.y, this.editAlpha ? 10 : 0, height);
        this.input.resize();

        if (this.resizer != null)
        {
            this.resizer.postApply(this.area);
        }
    }

    private PickerLayout createLayout()
    {
        PickerLayout layout = new PickerLayout();

        layout.hsv = this.isHsvPicker();
        layout.width = POPUP_WIDTH;
        layout.innerWidth = layout.width - POPUP_PADDING * 2;
        layout.fieldY = FIELD_TOP;
        layout.fieldHeight = layout.hsv ? HSV_HEIGHT : RGB_SLIDER_HEIGHT;
        layout.modeY = layout.fieldY + layout.fieldHeight + SECTION_GAP;
        layout.controlsY = layout.modeY + UIColorChannelBar.MODE_BAR_HEIGHT + 4;
        layout.controlsHeight = this.channelBar.getControlsHeight();

        int cursorY = layout.controlsY + layout.controlsHeight + SECTION_GAP;

        layout.favoriteHeight = this.favorite.colors.isEmpty() ? 0 : this.favorite.getHeight(layout.innerWidth);
        layout.recentHeight = this.recent.colors.isEmpty() ? 0 : this.recent.getHeight(layout.innerWidth);

        if (layout.favoriteHeight > 0)
        {
            layout.favoriteY = cursorY + PALETTE_LABEL_HEIGHT;
            cursorY = layout.favoriteY + layout.favoriteHeight + PALETTE_GAP;
        }

        if (layout.recentHeight > 0)
        {
            layout.recentY = cursorY + PALETTE_LABEL_HEIGHT;
            cursorY = layout.recentY + layout.recentHeight + POPUP_PADDING;
        }
        else
        {
            cursorY = Math.max(cursorY, layout.controlsY + layout.controlsHeight + POPUP_PADDING);
        }

        layout.height = cursorY;

        return layout;
    }

    private void applyLayout(PickerLayout layout)
    {
        int x = this.area.x + POPUP_PADDING;
        int y = this.area.y + POPUP_PADDING;
        int right = this.area.ex() - POPUP_PADDING;

        this.preview.set(x, y, HEADER_HEIGHT, HEADER_HEIGHT);
        this.favoriteButton.set(right - 20, y, 20, HEADER_HEIGHT);
        this.pasteButton.set(right - 42, y, 20, HEADER_HEIGHT);
        this.copyButton.set(right - 64, y, 20, HEADER_HEIGHT);
        this.hexHeaderArea.set(this.preview.ex() + 6, y, Math.max(1, this.copyButton.area.x - this.preview.ex() - 10), HEADER_HEIGHT);

        if (layout.hsv)
        {
            int sliders = HSV_SLIDER_GAP + HSV_SLIDER_WIDTH + (this.editAlpha ? HSV_SLIDER_GAP + HSV_SLIDER_WIDTH : 0);
            int squareW = Math.max(40, layout.innerWidth - sliders);

            this.picker.set(x, this.area.y + layout.fieldY, squareW, layout.fieldHeight);
            this.hue.set(this.picker.ex() + HSV_SLIDER_GAP, this.picker.y, HSV_SLIDER_WIDTH, layout.fieldHeight);
            this.alpha.set(this.editAlpha ? this.hue.ex() + HSV_SLIDER_GAP : 0, this.picker.y, this.editAlpha ? HSV_SLIDER_WIDTH : 0, layout.fieldHeight);
            this.red.set(0, 0, 0, 0);
            this.green.set(0, 0, 0, 0);
            this.blue.set(0, 0, 0, 0);
        }
        else
        {
            this.layoutRgb(x, this.area.y + layout.fieldY, layout.innerWidth, layout.fieldHeight);
        }

        this.channelBar.layout(x, this.area.y + layout.modeY, this.area.y + layout.controlsY, layout.innerWidth);
        this.input.set(x, this.area.y + layout.controlsY, layout.innerWidth, UIColorChannelBar.INPUT_HEIGHT);
        this.favorite.set(x, this.area.y + layout.favoriteY, layout.innerWidth, layout.favoriteHeight);
        this.recent.set(x, this.area.y + layout.recentY, layout.innerWidth, layout.recentHeight);
    }

    private void layoutRgb(int x, int y, int width, int totalHeight)
    {
        int components = this.editAlpha ? 4 : 3;
        int sliderHeight = totalHeight / components;
        int remainder = totalHeight - sliderHeight * components;

        this.red.set(x, y, width, sliderHeight);

        if (this.editAlpha)
        {
            this.green.set(x, y + sliderHeight, width, sliderHeight);
            this.blue.set(x, y + sliderHeight * 2, width, sliderHeight + remainder);
            this.alpha.set(x, y + totalHeight - sliderHeight, width, sliderHeight);
        }
        else
        {
            this.green.set(x, y + sliderHeight, width, sliderHeight + remainder);
            this.blue.set(x, y + totalHeight - sliderHeight, width, sliderHeight);
            this.alpha.set(0, 0, 0, 0);
        }

        this.picker.set(0, 0, 0, 0);
        this.hue.set(0, 0, 0, 0);
    }

    private void stopDragging()
    {
        boolean dragged = this.dragging >= 0;

        this.dragging = -1;

        if (dragged && this.gestureEnded != null)
        {
            this.gestureEnded.run();
        }
    }

    @Override
    public void onAddedToTree(UIElement element)
    {}

    @Override
    public void onRemovedFromTree(UIElement element)
    {
        this.stopDragging();
    }

    @Override
    protected void onRemove(UIElement parent)
    {
        this.stopDragging();

        super.onRemove(parent);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (!this.embedded && context.mouseButton == 0 && this.hexHeaderArea.isInside(context))
        {
            this.setMode(ColorPickerMode.HEX);
            context.focus(this.input);

            return true;
        }

        if (this.beginDragging(context))
        {
            if (this.gestureStarted != null)
            {
                this.gestureStarted.run();
            }

            return true;
        }

        if (!this.embedded && !this.area.isInside(context))
        {
            this.closePicker();
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.stopDragging();

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (!this.embedded && context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.closePicker();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.handleDragging(context);

        if (!this.embedded)
        {
            UIColorPickerRenderer.renderPopupSurface(context, this.area);
            context.batcher.box(
                this.area.x + POPUP_PADDING,
                this.area.y + DIVIDER_Y,
                this.area.ex() - POPUP_PADDING,
                this.area.y + DIVIDER_Y + 1,
                0x26ffffff
            );

            String hex = this.color.stringify(this.editAlpha).toUpperCase();
            int textY = this.hexHeaderArea.my() - context.batcher.getFont().getHeight() / 2;
            int hexColor = this.hexHeaderArea.isInside(context) ? Colors.HIGHLIGHT : Colors.WHITE;

            context.batcher.textShadow(hex, this.hexHeaderArea.x, textY, hexColor);
        }

        this.renderRect(context.batcher, this.preview.x, this.preview.y, this.preview.ex(), this.preview.ey());
        context.batcher.outline(this.preview.x, this.preview.y, this.preview.ex(), this.preview.ey(), Colors.A25);

        if (this.isHsvPicker())
        {
            this.renderer.renderHsv(context.batcher, this.picker, this.hue, this.alpha, this.hsv, this.editAlpha);
        }
        else
        {
            this.renderer.renderRgb(context.batcher, this.red, this.green, this.blue, this.alpha, this.color, this.editAlpha);
        }

        if (!this.embedded)
        {
            this.renderPaletteLabels(context);
        }

        super.render(context);
    }

    private boolean beginDragging(UIContext context)
    {
        if (this.isHsvPicker())
        {
            if (this.picker.isInside(context))
            {
                this.dragging = DRAG_HSV_PICKER;

                return true;
            }

            if (this.hue.isInside(context))
            {
                this.dragging = DRAG_HUE;

                return true;
            }

            if (this.editAlpha && this.alpha.isInside(context))
            {
                this.dragging = DRAG_HSV_ALPHA;

                return true;
            }

            return false;
        }

        if (this.red.isInside(context))
        {
            this.dragging = DRAG_RGB_RED;

            return true;
        }

        if (this.green.isInside(context))
        {
            this.dragging = DRAG_RGB_GREEN;

            return true;
        }

        if (this.blue.isInside(context))
        {
            this.dragging = DRAG_RGB_BLUE;

            return true;
        }

        if (this.editAlpha && this.alpha.isInside(context))
        {
            this.dragging = DRAG_RGB_ALPHA;

            return true;
        }

        return false;
    }

    private void handleDragging(UIContext context)
    {
        if (this.dragging < 0)
        {
            return;
        }

        if (this.isHsvPicker())
        {
            if (this.dragging == DRAG_HSV_PICKER)
            {
                this.hsv.g = MathUtils.clamp((context.mouseX - this.picker.x) / (float) this.picker.w, 0F, 1F);
                this.hsv.b = 1F - MathUtils.clamp((context.mouseY - this.picker.y) / (float) this.picker.h, 0F, 1F);
            }
            else if (this.dragging == DRAG_HUE)
            {
                this.hsv.r = MathUtils.clamp((context.mouseY - this.hue.y) / (float) this.hue.h, 0F, 1F);
            }
            else if (this.dragging == DRAG_HSV_ALPHA && this.editAlpha)
            {
                this.hsv.a = 1F - MathUtils.clamp((context.mouseY - this.alpha.y) / (float) this.alpha.h, 0F, 1F);
            }

            this.syncColorFromHsv();
            this.notifyColorChanged();
        }
        else
        {
            float factor = (context.mouseX - (this.red.x + 7)) / (float) (this.red.w - 14);

            this.color.set(MathUtils.clamp(factor, 0F, 1F), this.dragging);
            this.syncHsvFromColor();
            this.notifyColorChanged();
        }
    }

    private boolean isHsvPicker()
    {
        return this.embedded || BBSSettings.hsvColorPicker.get();
    }

    private void renderPaletteLabels(UIContext context)
    {
        if (!this.favorite.colors.isEmpty())
        {
            context.batcher.text(UIKeys.COLOR_FAVORITE.get(), this.favorite.area.x, this.favorite.area.y - 10, Colors.LIGHTEST_GRAY);
        }

        if (!this.recent.colors.isEmpty())
        {
            context.batcher.text(UIKeys.COLOR_RECENT.get(), this.recent.area.x, this.recent.area.y - 10, Colors.LIGHTEST_GRAY);
        }
    }

    private static final class PickerLayout
    {
        public boolean hsv;
        public int width;
        public int height;
        public int innerWidth;
        public int fieldY;
        public int fieldHeight;
        public int modeY;
        public int controlsY;
        public int controlsHeight;
        public int favoriteY;
        public int favoriteHeight;
        public int recentY;
        public int recentHeight;
    }
}
