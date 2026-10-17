package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;

import java.util.function.Supplier;

/** Paint toolbar, shortcuts and color controls for the active document. */
public final class UITextureEditorTools extends UIElement
{
    private final UITextureBrowser browser;
    public final UIElement savebar;
    public final UIColor primary;
    public final UIColor secondary;
    public final UIIcon undoIcon;
    public final UIIcon redoIcon;
    public final UIIcon saveIcon;
    public final UIIcon resizeIcon;
    public final UIIcon extractIcon;
    public final UITrackpad brightness;
    public final UITrackpad brushSize;

    public UITextureEditorTools(UITextureBrowser browser)
    {
        this.browser = browser;
        this.savebar = new UIElement();
        this.savebar.relative(this).x(0).y(0).w(1F).h(UIConstants.CONTROL_HEIGHT + UIConstants.MARGIN * 2).row(UIConstants.MARGIN).resize().height(UIConstants.CONTROL_HEIGHT).padding(UIConstants.MARGIN);

        this.primary = new UIColor((c) -> {}).noLabel();
        this.primary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.primary.setColor(0);
        this.secondary = new UIColor((c) -> {}).noLabel();
        this.secondary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.secondary.setColor(Colors.WHITE);

        this.resizeIcon = new UIIcon(Icons.FULLSCREEN, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.openResizeOverlay();
            }
        });
        this.resizeIcon.tooltip(UIKeys.TEXTURES_RESIZE, Direction.BOTTOM);
        this.extractIcon = new UIIcon(Icons.UPLOAD, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.openExtractOverlay();
            }
        });
        this.extractIcon.tooltip(UIKeys.TEXTURES_EXTRACT_FRAMES_TITLE, Direction.BOTTOM);

        this.undoIcon = new UIIcon(Icons.UNDO, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.undo();
            }
        });
        this.undoIcon.tooltip(UIKeys.TEXTURES_KEYS_UNDO, Direction.BOTTOM);
        this.redoIcon = new UIIcon(Icons.REDO, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.redo();
            }
        });
        this.redoIcon.tooltip(UIKeys.TEXTURES_KEYS_REDO, Direction.BOTTOM);

        this.saveIcon = new UIIcon(() ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            return ed != null && ed.isDirty() ? Icons.SAVE : Icons.SAVED;
        }, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.openSaveOverlay();
            }
        });

        this.savebar.add(this.primary, this.secondary, this.undoIcon, this.redoIcon, this.saveIcon, this.resizeIcon, this.extractIcon);

        this.brightness = new UITrackpad();
        this.brightness.limit(0, 1).setValue(0.7);
        this.brightness.tooltip(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, Direction.TOP);
        this.brightness.relative(this).x(1F, -10).y(1F, -10).w(130).anchor(1F, 1F);

        this.brushSize = new UITrackpad((v) -> this.setBrushSize(v.intValue()));
        this.brushSize.integer().limit(1, 64, true).setValue(1);
        this.brushSize.tooltip(UIKeys.TEXTURES_BRUSH_SIZE, Direction.TOP);
        this.brushSize.relative(this).x(1F, -10).y(1F, -40).w(130).anchor(1F, 1F);

        this.add(this.savebar, this.brightness, this.brushSize);


        Supplier<Boolean> active = this.browser::isCurrentTabEditor;
        IKey category = UIKeys.TEXTURES_KEYS_CATEGORY;
        this.keys().register(Keys.SAVE, () ->
        {
            UITextureEditor editor = this.browser.getCurrentEditor();

            if (editor != null)
            {
                editor.openSaveOverlay();
            }
        }).inside().active(active).category(category);
        this.keys().register(Keys.PIXEL_SWAP, this::swapColors).inside().active(active).category(category);
        this.keys().register(Keys.PIXEL_PICK, this::pickColor).inside().active(active).category(category);
        this.keys().register(Keys.PIXEL_FILL, this::fillColor).inside().active(active).category(category);
        this.keys().register(Keys.PIXEL_BRUSH_DEC, () -> this.adjustBrushSize(-1)).inside().active(active).category(category);
        this.keys().register(Keys.PIXEL_BRUSH_INC, () -> this.adjustBrushSize(1)).inside().active(active).category(category);
    }

    private void swapColors()
    {
        int swap = this.primary.picker.color.getARGBColor();

        this.primary.setColor(this.secondary.picker.color.getARGBColor());
        this.secondary.setColor(swap);
    }

    private void pickColor()
    {
        UITextureEditor editor = this.browser.getCurrentEditor();

        if (editor == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (editor.area.isInside(context))
        {
            Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);
            Color color = editor.getPixels().getColor(pixel.x, pixel.y);

            if (color != null)
            {
                this.primary.setColor(color.getARGBColor());
            }
        }
    }

    private void fillColor()
    {
        UITextureEditor editor = this.browser.getCurrentEditor();

        if (editor == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (editor.area.isInside(context))
        {
            Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);

            editor.fillColor(pixel, this.primary.picker.color, Window.isShiftPressed());
        }
    }

    private void adjustBrushSize(int delta)
    {
        int n = MathUtils.clamp((int) this.brushSize.getValue() + delta, 1, 64);

        if (n == (int) this.brushSize.getValue())
        {
            return;
        }

        this.brushSize.setValue(n);
        this.setBrushSize(n);
    }

    private void setBrushSize(int size)
    {
        UITextureEditor editor = this.browser.getCurrentEditor();

        if (editor != null)
        {
            editor.setBrushSize(size);
        }
    }

}
