package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.textures.TextureBrush;
import mchorse.bbs_mod.textures.TextureClipboard;
import mchorse.bbs_mod.textures.TextureLayerOperations;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.dock.EditorLayoutApplier;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Paint toolbar, shortcuts and color controls for the active document. */
public final class UITextureEditorTools extends UIElement
{
    private final UITextureBrowser browser;
    private final TextureBrush brush = new TextureBrush();
    private final TextureClipboard clipboard = new TextureClipboard();
    public final UIElement canvasHost = new UIElement();
    private final UIElement workspace = new UIElement();
    private final UIElement canvasPanel = new UIElement();
    private final UIScrollView inspector = UI.scrollView(6, 6);
    private final UITextureFramesPanel frames;
    private final UITextureModelPreview preview;
    private boolean previewVisible;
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
        this.savebar = new UIElement();
        this.savebar.relative(this).x(0).y(0).w(1F).h(UIConstants.CONTROL_HEIGHT + UIConstants.MARGIN * 2).row(UIConstants.MARGIN).resize().height(UIConstants.CONTROL_HEIGHT).padding(UIConstants.MARGIN);

        this.primary = new UIColor((c) -> {}).noLabel();
        this.primary.direction(Direction.RIGHT).w((int) (UIConstants.CONTROL_HEIGHT * 1.5F)).h(UIConstants.CONTROL_HEIGHT);
        this.primary.setColor(0xff000000);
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
                ed.saveCurrentTexture();
            }
        });

        this.savebar.add(this.primary, this.secondary, this.undoIcon, this.redoIcon, this.saveIcon, this.resizeIcon, this.extractIcon);

        this.brightness = new UITrackpad();
        this.brightness.limit(0, 1).setValue(0.7);
        this.brightness.tooltip(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, Direction.TOP);
        this.brightness.relative(this).x(1F, -10).y(1F, -10).w(130).anchor(1F, 1F);

        this.brushSize = new UITrackpad((v) -> this.setBrushSize(v.intValue()));
        this.brushSize.integer().limit(1, 256, true).setValue(1);
        this.brushSize.tooltip(UIKeys.TEXTURES_BRUSH_SIZE, Direction.TOP);
        this.brushSize.relative(this).x(1F, -10).y(1F, -40).w(130).anchor(1F, 1F);

        this.saveIcon.tooltip(UIKeys.GENERAL_SAVE);
        this.saveIcon.context((menu) -> menu.action(Icons.SAVE, UIKeys.TEX_SAVE_AS, () -> this.withEditor(UITextureEditor::openSaveOverlay)));
        this.buildWorkspace();
        this.add(this.savebar, this.workspace);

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
        tools.relative(this).xy(4, 30).w(22).h(1F, -34).column(3).vertical().stretch();
        Icon[] icons = {Icons.BRUSH, Icons.ERASER, Icons.EYEDROPPER, Icons.BUCKET,
            Icons.OUTLINE, Icons.ALL_DIRECTIONS, Icons.LINE, Icons.OUTLINE, Icons.CIRCLE, Icons.GRAPH};
        IKey[] labels = {UIKeys.TEX_BRUSH, UIKeys.TEX_ERASER, UIKeys.TEX_PICK, UIKeys.TEX_FILL, UIKeys.TEX_SELECT,
            UIKeys.TEX_MOVE, UIKeys.TEX_LINE, UIKeys.TEX_RECTANGLE, UIKeys.TEX_ELLIPSE, UIKeys.TEX_GRADIENT};
        for (TextureBrush.Tool tool : TextureBrush.Tool.values())
        {
            UIIcon icon = new UIIcon(icons[tool.ordinal()], (button) ->
            {
                this.withEditor(UITextureEditor::finishStroke);
                this.brush.tool = tool;
            });
            icon.tooltip(labels[tool.ordinal()], Direction.RIGHT);
            icon.highlight(() -> this.brush.tool == tool, Direction.RIGHT);
            tools.add(icon.h(20));
        }
        UIIcon animation = new UIIcon(Icons.PLAY, (button) ->
        {
            this.frames.toggle();
            this.resize();
        });
        animation.tooltip(UIKeys.TEX_ANIMATION);
        UIIcon model = new UIIcon(Icons.PLAYER, (button) ->
        {
            this.previewVisible = !this.previewVisible;
            this.resize();
        });
        model.tooltip(UIKeys.TEX_MODEL_PREVIEW);
        UIIcon more = new UIIcon(Icons.MORE, (button) -> this.getContext().replaceContextMenu(button.createContextMenu(this.getContext())));
        this.configureMenu(more);
        this.savebar.add(animation, model, more);
        UITrackpad opacity = new UITrackpad((value) -> this.brush.opacity = value.floatValue() / 100F);
        opacity.integer().limit(1, 100, true).setValue(100);
        UITrackpad softness = new UITrackpad((value) -> this.brush.softness = value.floatValue() / 100F);
        softness.integer().limit(0, 100, true);
        this.inspector.add(UI.labelRow(UIKeys.TEXTURES_BRUSH_SIZE, 65, this.brushSize),
            UI.labelRow(UIKeys.CAMERA_PANELS_IMAGE_OPACITY, 65, opacity),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_SOFTNESS, 65, softness),
            new UIToggle(UIKeys.KEYFRAMES_SHAPES_CIRCLE, false, (button) -> this.brush.circle = button.getValue()),
            new UIToggle(UIKeys.TEX_ALPHA_LOCK, false, (button) -> this.brush.alphaLock = button.getValue()),
            new UIToggle(UIKeys.TEX_MIRROR_X, false, (button) -> this.brush.mirrorX = button.getValue()),
            new UIToggle(UIKeys.TEX_MIRROR_Y, false, (button) -> this.brush.mirrorY = button.getValue()),
            new UIToggle(UIKeys.TEX_GRID, false, (button) -> this.brush.grid = button.getValue()),
            new UIToggle(UIKeys.TEX_ONION, false, (button) -> this.brush.onion = button.getValue()),
            UI.labelRow(UIKeys.TEXTURES_VIEWER_BRIGHTNESS, 65, this.brightness),
            new UITextureLayersPanel(this.browser::getCurrentEditor),
            new UITexturePalette(this.browser::getCurrentEditor, this.primary::setColor),
            UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_WIDTH, 65, this.frames.frameWidth),
            UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_HEIGHT, 65, this.frames.frameHeight), this.preview.h(180));
        this.workspace.relative(this).xy(30, 30).w(1F, -30).h(1F, -30);
        this.workspace.add(this.canvasPanel, this.inspector);
        this.canvasPanel.add(this.canvasHost, this.frames);
        this.add(tools);
    }

    private void configureMenu(UIIcon more)
    {
        more.context((menu) ->
        {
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
            menu.action(Icons.REFRESH, UIKeys.TRANSFORMS_ROTATE, () -> this.withEditor((editor) ->
            {
                editor.finishStroke();
                try
                {
                    editor.session().edit(() -> TextureLayerOperations.rotate(editor.session().project));
                    editor.deselect();
                }
                catch (RuntimeException e)
                {
                    this.getContext().notifyError(UIKeys.GENERAL_ERROR);
                }
            }));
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
        UITextureEditor editor = this.browser.getCurrentEditor();
        boolean animated = editor != null && editor.session().project.animated.get();
        EditorLayoutApplier.apply(new EditorLayoutNode.SplitterNode(false, 0.74F,
            new EditorLayoutNode.PanelNode("canvas"), new EditorLayoutNode.PanelNode("inspector")),
            this.workspace, Map.of("canvas", this.canvasPanel, "inspector", this.inspector));
        this.canvasHost.full(this.canvasPanel).h(1F, animated ? -78 : 0);
        this.frames.relative(this.canvasPanel).y(1F, -76).w(1F).h(76);
        this.animationVisible = animated;
        this.frames.setVisible(animated);
        this.preview.setVisible(this.previewVisible);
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
        }
    }

    @Override
    public void render(UIContext context)
    {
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
