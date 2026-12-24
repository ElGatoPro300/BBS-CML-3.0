package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.textures.TextureBrush;
import mchorse.bbs_mod.textures.TextureClipboard;
import mchorse.bbs_mod.textures.TextureLayerOperations;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UIAdjustColorsOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Paint toolbar, shortcuts and color controls for the active document. */
public final class UITextureEditorTools extends UIElement
{
    private final UITextureBrowser browser;
    private final TextureBrush brush = new TextureBrush();
    private UITextureToolOptions options;
    private final TextureClipboard clipboard = new TextureClipboard();
    public final UIElement canvasHost = new UIElement();
    private final UIElement canvasPanel = new UIElement();
    private final UITextureLayersPanel layers;
    private final TexturePainterLayout layout;
    private final UITextureFramesPanel frames;
    private final UITextureModelPreview preview;
    private boolean animationVisible;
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
        this.frames = new UITextureFramesPanel(browser::getCurrentEditor);
        this.preview = new UITextureModelPreview(browser::getCurrentEditor);
        this.layers = new UITextureLayersPanel(browser::getCurrentEditor);
        this.savebar = new UIElement();
        this.savebar.relative(this).x(1F, -188).y(5).w(184).h(20).row(3).resize().height(20);

        this.primary = new UIColor((c) -> {}).noLabel();
        this.primary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.primary.setColor(0xff000000);
        this.secondary = new UIColor((c) -> {}).noLabel();
        this.secondary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.secondary.setColor(Colors.WHITE);

        this.resizeIcon = TextureEditorStyle.icon(Icons.FULLSCREEN, UIKeys.TEXTURES_RESIZE, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.openResizeOverlay();
            }
        });
        this.resizeIcon.tooltip(UIKeys.TEXTURES_RESIZE, Direction.BOTTOM);
        this.extractIcon = TextureEditorStyle.icon(Icons.UPLOAD, UIKeys.TEXTURES_EXTRACT_FRAMES_TITLE, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.openExtractOverlay();
            }
        });
        this.extractIcon.tooltip(UIKeys.TEXTURES_EXTRACT_FRAMES_TITLE, Direction.BOTTOM);

        this.undoIcon = TextureEditorStyle.icon(Icons.UNDO, UIKeys.TEXTURES_KEYS_UNDO, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.undo();
            }
        });
        this.undoIcon.tooltip(UIKeys.TEXTURES_KEYS_UNDO, Direction.BOTTOM);
        this.redoIcon = TextureEditorStyle.icon(Icons.REDO, UIKeys.TEXTURES_KEYS_REDO, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.redo();
            }
        });
        this.redoIcon.tooltip(UIKeys.TEXTURES_KEYS_REDO, Direction.BOTTOM);

        this.saveIcon = TextureEditorStyle.icon(() ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            return ed != null && ed.isDirty() ? Icons.SAVE : Icons.SAVED;
        }, UIKeys.GENERAL_SAVE, (b) ->
        {
            UITextureEditor ed = this.browser.getCurrentEditor();
            if (ed != null)
            {
                ed.saveCurrentTexture();
            }
        });

        this.savebar.add(this.undoIcon, this.redoIcon, this.saveIcon, this.resizeIcon, this.extractIcon);

        this.brightness = new UITrackpad();
        this.brightness.limit(0, 1).setValue(0.08D);
        this.brightness.tooltip(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, Direction.TOP);

        this.brushSize = TextureEditorStyle.number((v) -> this.setBrushSize(v.intValue()));
        this.brushSize.integer().limit(1, 256, true).setValue(1);
        this.brushSize.tooltip(UIKeys.TEXTURES_BRUSH_SIZE, Direction.TOP);
        this.brushSize.relative(this).x(1F, -10).y(1F, -40).w(130).anchor(1F, 1F);

        this.saveIcon.tooltip(UIKeys.GENERAL_SAVE);
        this.saveIcon.context((menu) -> menu.action(Icons.SAVE, UIKeys.TEX_SAVE_AS, () -> this.withEditor(UITextureEditor::openSaveOverlay)));
        this.layout = new TexturePainterLayout(this, this.canvasPanel,
            new UITextureColorPanel(this.primary, this.secondary),
            new UITexturePalette(browser::getCurrentEditor, this.primary::setColor, () -> this.primary.picker.color), this.layers, this.preview);
        this.buildWorkspace();
        this.add(this.savebar);

        Supplier<Boolean> active = this.browser::isCurrentTabEditor;
        IKey category = UIKeys.TEXTURES_KEYS_CATEGORY;
        this.keys().register(Keys.SAVE, () ->
        {
            UITextureEditor editor = this.browser.getCurrentEditor();

            if (editor != null)
            {
                editor.saveCurrentTexture();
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
        int n = MathUtils.clamp((int) this.brushSize.getValue() + delta, 1, 256);

        if (n == (int) this.brushSize.getValue())
        {
            return;
        }

        this.brushSize.setValue(n);
        this.setBrushSize(n);
    }

    private void setBrushSize(int size)
    {
        this.brush.size = size;
    }

    private void withEditor(Consumer<UITextureEditor> action)
    {
        UITextureEditor editor = this.browser.getCurrentEditor();
        if (editor != null)
        {
            action.accept(editor);
        }
    }

    public void bind(UITextureEditor editor)
    {
        editor.configure(this.brush, this.clipboard, this.primary::setColor);
        editor.secondaryColorSupplier(() -> this.secondary.picker.color);
    }

    public void showEditor(UITextureEditor editor)
    {
        this.preview.release();
        this.layers.release();
        this.canvasHost.removeAll();
        if (editor != null)
        {
            editor.removeFromParent();
            editor.full(this.canvasHost);
            this.canvasHost.add(editor);
            this.frames.sync(editor);
        }
        this.resize();
    }

    private void buildWorkspace()
    {
        UIElement tools = new UIElement();
        tools.relative(this).xy(4, 5).w(276).h(20).row(3).resize().height(20);
        Icon[] icons = {Icons.BRUSH, Icons.ERASER, Icons.EYEDROPPER, Icons.BUCKET,
            Icons.OUTLINE, Icons.ALL_DIRECTIONS, Icons.LINE, Icons.OUTLINE, Icons.CIRCLE, Icons.GRAPH, Icons.SUN, Icons.SPRAY};
        IKey[] labels = {UIKeys.TEX_BRUSH, UIKeys.TEX_ERASER, UIKeys.TEX_PICK, UIKeys.TEX_FILL, UIKeys.TEX_SELECT,
            UIKeys.TEX_MOVE, UIKeys.TEX_LINE, UIKeys.TEX_RECTANGLE, UIKeys.TEX_ELLIPSE, UIKeys.TEX_GRADIENT,
            UIKeys.TEXTURE_PAINTER_TOOL_SHADING, UIKeys.TEXTURE_PAINTER_TOOL_NOISE};
        for (TextureBrush.Tool tool : TextureBrush.Tool.values())
        {
            UIIcon icon = TextureEditorStyle.icon(icons[tool.ordinal()], labels[tool.ordinal()], (button) ->
            {
                this.withEditor(UITextureEditor::finishStroke);
                this.brush.tool = tool;
            });
            icon.highlight(() -> this.brush.tool == tool, Direction.BOTTOM);
            tools.add(icon);
        }
        this.options = new UITextureToolOptions(this.brush, this.brushSize);
        UIIcon animation = TextureEditorStyle.icon(Icons.PLAY, UIKeys.TEX_ANIMATION, (button) -> this.openAnimationOptions());
        UIIcon model = TextureEditorStyle.icon(Icons.PLAYER, UIKeys.TEX_MODEL_PREVIEW, (button) -> this.layout.activatePreview());
        UIIcon more = TextureEditorStyle.icon(Icons.MORE, UIKeys.GENERAL_EDIT,
            (button) -> this.getContext().replaceContextMenu(button.createContextMenu(this.getContext())));
        this.configureMenu(more);
        this.savebar.add(animation, model, more);
        this.canvasPanel.add(this.canvasHost, this.frames);
        UITextureEditorStatus status = new UITextureEditorStatus(this.browser::getCurrentEditor);
        status.relative(this).y(1F, -18).w(1F).h(18);
        this.add(tools, this.options, status);
    }

    private void openAnimationOptions()
    {
        UIMessageOverlayPanel panel =
            new UIMessageOverlayPanel(UIKeys.TEX_ANIMATION, IKey.EMPTY);
        UIElement controls = new UIElement();
        controls.full(panel.content).column(6).vertical().stretch().padding(10);
        controls.add(UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_WIDTH, this.frames.frameWidth),
            UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_HEIGHT, this.frames.frameHeight),
            TextureEditorStyle.button(UIKeys.TEX_ANIMATION, (button) ->
            {
                this.frames.toggle();
                this.resize();
                panel.close();
            }));
        panel.content.add(controls);
        UIOverlay.addOverlay(this.getContext(), panel, 340, 155);
    }

    private void openBackgroundOptions()
    {
        UIMessageOverlayPanel panel =
            new UIMessageOverlayPanel(UIKeys.TEX_CANVAS_BACKGROUND, IKey.EMPTY);
        UITrackpad slider = new UITrackpad((value) -> this.brightness.setValue(value));
        slider.limit(0, 1).setValue(this.brightness.getValue());
        slider.tooltip(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, Direction.TOP);

        UIElement controls = new UIElement();
        controls.full(panel.content).column(6).vertical().stretch().padding(10);
        UITrackpad reference = new UITrackpad((value) -> this.brush.referenceOpacity = value.floatValue() / 100F);

        reference.integer().limit(0, 100, true).setValue(Math.round(this.brush.referenceOpacity * 100F));
        reference.tooltip(UIKeys.CAMERA_PANELS_IMAGE_OPACITY, Direction.TOP);
        controls.add(UI.label(UIKeys.TEXTURES_VIEWER_BRIGHTNESS), slider.h(20), UI.label(UIKeys.TEXTURE_PAINTER_REFERENCE_OPACITY), reference.h(20));
        panel.content.add(controls);
        UIOverlay.addOverlay(this.getContext(), panel, 340, 155);
    }

    private void configureMenu(UIIcon more)
    {
        more.context((menu) ->
        {
            menu.action(Icons.CHECKBOARD, UIKeys.TEX_CANVAS_BACKGROUND, this::openBackgroundOptions);
            menu.action(Icons.FULLSCREEN, UIKeys.TEX_FIT_VIEW, () -> this.withEditor(UITextureEditor::fitCanvas));
            menu.action(Icons.OUTLINE, UIKeys.KEYFRAMES_CONTEXT_SELECT_ALL, () -> this.withEditor(UITextureEditor::selectAll));
            menu.action(Icons.REMOVE, UIKeys.CAMERA_EDITOR_KEYS_CLIPS_DESELECT, () -> this.withEditor(UITextureEditor::deselect));
            menu.action(Icons.COPY, UIKeys.GENERAL_COPY, () -> this.withEditor(UITextureEditor::copySelection));
            menu.action(Icons.CUT, UIKeys.GENERAL_CUT, () -> this.withEditor((editor) ->
            {
                editor.copySelection();
                editor.clearSelectionPixels();
            }));
            menu.action(Icons.PASTE, UIKeys.GENERAL_PASTE, () -> this.withEditor(UITextureEditor::pasteSelection));
            menu.action(Icons.ARROW_LEFT, UIKeys.TEX_FLIP_H, () -> this.withEditor((editor) -> editor.transform(0)));
            menu.action(Icons.ARROW_UP, UIKeys.TEX_FLIP_V, () -> this.withEditor((editor) -> editor.transform(1)));
            menu.action(Icons.REFRESH, UIKeys.TRANSFORMS_ROTATE, () -> this.withEditor((editor) -> editor.rotate(1)));
            menu.action(Icons.REFRESH, UIKeys.TEXTURE_PAINTER_ROTATE_CCW, () -> this.withEditor((editor) -> editor.rotate(3)));
            menu.action(Icons.REFRESH, UIKeys.TEXTURE_PAINTER_ROTATE_180, () -> this.withEditor((editor) -> editor.rotate(2)));
            menu.action(Icons.COLOR, UIKeys.TEXTURE_PAINTER_ADJUST_COLORS, () -> this.withEditor((editor) -> UIOverlay.addOverlay(this.getContext(),
                new UIAdjustColorsOverlayPanel(editor::adjustColors), 260, 130)));
            menu.action(Icons.COPY, UIKeys.TEXTURES_VIEWER_CONTEXT_COPY_HEX, () -> this.withEditor(UITextureEditor::copyHoveredHex));
            menu.action(Icons.IMAGE, UIKeys.TEXTURE_PAINTER_ADD_REFERENCE, () -> UITexturePicker.open(this.getContext(), this.brush.reference, (link) ->
            {
                this.brush.reference = link;
                this.brush.referenceVisible = link != null;
            }));

            if (this.brush.reference != null)
            {
                menu.action(Icons.REMOVE, UIKeys.TEXTURE_PAINTER_REMOVE_REFERENCE, () -> this.brush.reference = null);
            }
            menu.action(Icons.IMAGE, UIKeys.TEX_INVERT, () -> this.withEditor((editor) -> editor.transform(2)));
            menu.action(Icons.IMAGE, UIKeys.TEX_GRAYSCALE, () -> this.withEditor((editor) -> editor.transform(3)));
            menu.action(Icons.OUTLINE, UIKeys.TEX_CROP, () -> this.withEditor((editor) ->
            {
                editor.finishStroke();
                editor.session().edit(() -> TextureLayerOperations.crop(editor.session().project,
                    editor.session().selection == null ? editor.visibleRegion() : editor.session().selection));
                editor.deselect();
            }));
        });
    }

    @Override
    public void resize()
    {
        super.resize();
        UITextureEditor editor = this.browser.getCurrentEditor();
        boolean animated = editor != null && editor.session().project.animated.get();
        this.canvasHost.full(this.canvasPanel).h(1F, animated ? -78 : 0);
        this.frames.relative(this.canvasPanel).y(1F, -76).w(1F).h(76);
        this.animationVisible = animated;
        this.frames.setVisible(animated);
        boolean narrow = this.area.w < 720;
        this.options.relative(this).xy(narrow ? 4 : 284, narrow ? 30 : 5).w(1F, narrow ? -8 : -476).h(22);
        this.layout.apply(narrow ? 54 : 30);
        super.resize();
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);
        if (!visible)
        {
            this.withEditor(UITextureEditor::finishStroke);
            this.preview.release();
            this.layers.release();
        }
    }

    @Override
    public void render(UIContext context)
    {
        boolean narrow = this.area.w < 720;
        int barH = narrow ? 54 : 30;

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + barH, TextureEditorStyle.bar());
        context.batcher.box(this.area.x, this.area.y + barH - 1, this.area.ex(), this.area.y + barH, TextureEditorStyle.outline());

        if (!narrow)
        {
            TextureEditorStyle.divider(context.batcher, this.area.x + 280, this.area.y + 6, 18);
            TextureEditorStyle.divider(context.batcher, this.area.ex() - 193, this.area.y + 6, 18);
        }

        UITextureEditor editor = this.browser.getCurrentEditor();
        if (editor != null && editor.session().project.animated.get() != this.animationVisible)
        {
            this.resize();
        }
        this.undoIcon.setEnabled(editor != null && editor.canUndo());
        this.redoIcon.setEnabled(editor != null && editor.canRedo());
        super.render(context);
    }

}
