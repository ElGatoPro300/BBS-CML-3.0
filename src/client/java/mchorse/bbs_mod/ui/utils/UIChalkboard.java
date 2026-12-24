package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.chalkboard.ChalkboardDocument;
import mchorse.bbs_mod.ui.chalkboard.ChalkboardTool;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.textures.TextureEditorStyle;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.renderpearl.api.textures.FilterMode;

/**
 * Screen annotation chalkboard toggled with F10.
 * Stores strokes in {@link ChalkboardDocument} for full undo/redo and resize preservation,
 * and supports pinning annotations visible while editing underneath.
 */
public class UIChalkboard extends UIElement
{
    private static final int BAR_H = 28;
    private static final int[] QUICK_COLORS = {
        0xFFFF3B30,
        0xFFFFD60A,
        0xFF34C759,
        0xFF32ADE6,
        0xFFFFFFFF,
        0xFF141414
    };

    private final ChalkboardDocument document = new ChalkboardDocument();
    private final UIElement toolbar;
    private final UIColor picker;
    private final UITrackpad sizeTrackpad;
    private final UIIcon undoIcon;
    private final UIIcon redoIcon;
    private final UIIcon pinIcon;

    private Pixels pixels;
    private Texture texture;
    private boolean dirty = true;

    private ChalkboardTool tool = ChalkboardTool.BRUSH;
    private int color = QUICK_COLORS[0];
    private int brushRadius = 3;
    private boolean drawing;
    private boolean isChalkEnabled;
    private boolean keepVisible;

    public UIChalkboard()
    {
        super();

        this.texture = new Texture();
        this.texture.setFilter(FilterMode.NEAREST);

        this.toolbar = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int solidBg = Colors.A100 | BBSSettings.surfaceDark();

                context.batcher.dropShadow(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 6, Colors.A50, 0);
                this.area.render(context.batcher, solidBg);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), TextureEditorStyle.outline());
                TextureEditorStyle.divider(context.batcher, this.area.x + 130, this.area.y + 5, 18);
                TextureEditorStyle.divider(context.batcher, this.area.x + 178, this.area.y + 5, 18);
                TextureEditorStyle.divider(context.batcher, this.area.x + 348, this.area.y + 5, 18);
                super.render(context);
            }
        };
        this.toolbar.relative(this).x(0.5F).y(1F, -10).wh(460, BAR_H).anchor(0.5F, 1F);
        this.toolbar.setVisible(false);

        UIElement toolRow = new UIElement();
        toolRow.relative(this.toolbar).xy(4, 4).wh(124, 20).row(1).resize().height(20);
        toolRow.add(
            this.toolButton(Icons.BRUSH, UIKeys.TEX_BRUSH, ChalkboardTool.BRUSH),
            this.toolButton(Icons.ERASER, UIKeys.TEX_ERASER, ChalkboardTool.ERASER),
            this.toolButton(Icons.LINE, UIKeys.TEX_LINE, ChalkboardTool.LINE),
            this.toolButton(Icons.ARROW_RIGHT, UIKeys.TEXTURES_BROWSER_FORWARD, ChalkboardTool.ARROW),
            this.toolButton(Icons.OUTLINE, UIKeys.TEX_RECTANGLE, ChalkboardTool.RECTANGLE),
            this.toolButton(Icons.CIRCLE, UIKeys.TEX_ELLIPSE, ChalkboardTool.ELLIPSE)
        );

        this.sizeTrackpad = TextureEditorStyle.number((v) -> this.setBrushRadius(v.intValue()));
        this.sizeTrackpad.integer().limit(1, 48, true).setValue(this.brushRadius);
        this.sizeTrackpad.tooltip(UIKeys.TEXTURES_BRUSH_SIZE, Direction.TOP);
        this.sizeTrackpad.relative(this.toolbar).xy(135, 4).wh(38, 20);

        this.picker = new UIColor((c) -> this.color = c).withAlpha();
        this.picker.direction(Direction.TOP).withTarget(this).setColor(this.color);
        this.picker.relative(this.toolbar).xy(184, 4).wh(68, 20);

        UIElement swatches = new UIElement();
        swatches.relative(this.toolbar).xy(256, 6).wh(88, 16).row(2).resize().height(14);

        for (int swatchColor : QUICK_COLORS)
        {
            swatches.add(this.swatchButton(swatchColor));
        }

        this.undoIcon = TextureEditorStyle.icon(Icons.UNDO, UIKeys.TEXTURES_KEYS_UNDO, (b) -> this.undo());
        this.undoIcon.tooltip(UIKeys.TEXTURES_KEYS_UNDO, Direction.TOP);
        this.redoIcon = TextureEditorStyle.icon(Icons.REDO, UIKeys.TEXTURES_KEYS_REDO, (b) -> this.redo());
        this.redoIcon.tooltip(UIKeys.TEXTURES_KEYS_REDO, Direction.TOP);

        UIIcon clearIcon = TextureEditorStyle.icon(Icons.REMOVE, UIKeys.GENERAL_REMOVE, (b) -> this.clearBoard());
        clearIcon.tooltip(UIKeys.GENERAL_REMOVE, Direction.TOP);

        this.pinIcon = TextureEditorStyle.icon(() -> this.keepVisible ? Icons.VISIBLE : Icons.INVISIBLE,
            UIKeys.FORMS_EDITORS_GENERAL_VISIBLE, (b) -> this.keepVisible = !this.keepVisible);
        this.pinIcon.highlight(() -> this.keepVisible, Direction.BOTTOM);
        this.pinIcon.tooltip(UIKeys.FORMS_EDITORS_GENERAL_VISIBLE, Direction.TOP);

        UIIcon closeIcon = TextureEditorStyle.icon(Icons.CLOSE, UIKeys.GENERAL_CLOSE, (b) -> this.setChalkEnabled(false));
        closeIcon.tooltip(UIKeys.GENERAL_CLOSE, Direction.TOP);

        UIElement actionsRow = new UIElement();
        actionsRow.relative(this.toolbar).xy(354, 4).wh(102, 20).row(1).resize().height(20);
        actionsRow.add(this.undoIcon, this.redoIcon, clearIcon, this.pinIcon, closeIcon);

        this.toolbar.add(toolRow, this.sizeTrackpad, this.picker, swatches, actionsRow);
        this.add(this.toolbar);

        this.keys().register(Keys.DELETE, this::clearBoard).active(() -> this.isChalkEnabled);
        this.keys().register(Keys.UNDO, this::undo).active(() -> this.isChalkEnabled);
        this.keys().register(Keys.REDO, this::redo).active(() -> this.isChalkEnabled);
        this.keys().register(new KeyCombo("", UIKeys.PANELS_KEYS_TOGGLE_CHALKBOARD, InputCodes.KEY_F10), this::toggleChalk);
    }

    private UIIcon toolButton(Icon icon, IKey label, ChalkboardTool target)
    {
        UIIcon button = TextureEditorStyle.icon(icon, label, (b) -> this.tool = target);

        button.highlight(() -> this.tool == target, Direction.BOTTOM);
        button.tooltip(label, Direction.TOP);

        return button;
    }

    private UIElement swatchButton(int swatchColor)
    {
        UIElement swatch = new UIElement()
        {
            @Override
            public boolean subMouseClicked(UIContext context)
            {
                if (this.area.isInside(context) && context.mouseButton == 0)
                {
                    UIChalkboard.this.color = swatchColor;
                    UIChalkboard.this.picker.setColor(swatchColor);

                    return true;
                }

                return super.subMouseClicked(context);
            }

            @Override
            public void render(UIContext context)
            {
                boolean active = (UIChalkboard.this.color & Colors.RGB) == (swatchColor & Colors.RGB);
                int border = active ? TextureEditorStyle.accent() : (this.area.isInside(context) ? Colors.WHITE : TextureEditorStyle.outline());

                this.area.render(context.batcher, swatchColor);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            }
        };

        swatch.wh(13, 14);

        return swatch;
    }

    private void toggleChalk()
    {
        this.setChalkEnabled(!this.isChalkEnabled);
    }

    private void setChalkEnabled(boolean enabled)
    {
        this.isChalkEnabled = enabled;
        this.toolbar.setVisible(enabled);

        if (!enabled && this.drawing)
        {
            this.document.commit();
            this.drawing = false;
            this.dirty = true;
        }
    }

    public boolean isChalkDisabled()
    {
        return !this.isChalkEnabled;
    }

    private void setBrushRadius(int radius)
    {
        this.brushRadius = MathUtils.clamp(radius, 1, 48);
        this.sizeTrackpad.setValue(this.brushRadius);
    }

    private void undo()
    {
        if (this.document.undo())
        {
            this.dirty = true;
        }
    }

    private void redo()
    {
        if (this.document.redo())
        {
            this.dirty = true;
        }
    }

    private void clearBoard()
    {
        if (this.document.clear())
        {
            this.drawing = false;
            this.dirty = true;
        }
    }

    /* Input handling */

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.isChalkDisabled())
        {
            return false;
        }

        if (this.toolbar.area.isInside(context))
        {
            return true;
        }

        if (context.mouseButton == 0)
        {
            this.drawing = true;
            this.document.begin(this.tool, this.color, this.brushRadius, context.mouseX - this.area.x, context.mouseY - this.area.y);
            this.dirty = true;

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.isChalkDisabled())
        {
            return false;
        }

        if (!this.toolbar.area.isInside(context))
        {
            this.setBrushRadius(this.brushRadius + (context.mouseWheel > 0D ? 1 : -1));

            return true;
        }

        return super.subMouseScrolled(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.isChalkDisabled())
        {
            return false;
        }

        if (context.mouseButton == 0 && this.drawing)
        {
            this.drawing = false;
            this.document.drag(context.mouseX - this.area.x, context.mouseY - this.area.y);
            this.document.commit();
            this.dirty = true;

            return true;
        }

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.isChalkDisabled() || context.isFocused())
        {
            return super.subKeyPressed(context);
        }

        if (context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.setChalkEnabled(false);

            return true;
        }

        ChalkboardTool[] tools = ChalkboardTool.values();

        for (int i = 0; i < tools.length; i++)
        {
            if (context.isPressed(InputCodes.KEY_1 + i))
            {
                this.tool = tools[i];

                return true;
            }
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void resize()
    {
        super.resize();

        if (this.pixels != null)
        {
            this.pixels.delete();
        }

        float scale = BBSModClient.getGUIScale();

        this.pixels = Pixels.fromSize(Math.max(1, Math.round(this.area.w * scale)), Math.max(1, Math.round(this.area.h * scale)));
        this.dirty = true;
    }

    @Override
    protected void onRemove(UIElement parent)
    {
        super.onRemove(parent);

        if (this.pixels != null)
        {
            this.pixels.delete();
            this.pixels = null;
        }

        if (this.texture != null)
        {
            this.texture.delete();
            this.texture = null;
        }
    }

    private void rebuildTexture(float scale)
    {
        if (this.pixels == null || this.texture == null)
        {
            return;
        }

        this.pixels.drawRect(0, 0, this.pixels.width, this.pixels.height, 0);
        this.document.rasterizeAll(scale, (px, py, argb, erase) ->
        {
            if (px >= 0 && py >= 0 && px < this.pixels.width && py < this.pixels.height)
            {
                this.pixels.drawRect(px, py, 1, 1, erase ? 0 : argb);
            }
        });
        this.pixels.rewindBuffer();
        this.texture.bind();
        this.texture.updateTexture(this.pixels);
        this.dirty = false;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.isChalkDisabled() && (!this.keepVisible || this.document.isEmpty()))
        {
            return;
        }

        float scale = BBSModClient.getGUIScale();
        int x = context.mouseX;
        int y = context.mouseY;

        if (this.isChalkEnabled && this.drawing)
        {
            this.document.drag(x - this.area.x, y - this.area.y);
            this.dirty = true;
        }

        if (this.dirty)
        {
            this.rebuildTexture(scale);
        }

        if (this.texture != null)
        {
            context.batcher.fullTexturedBox(this.texture, this.area.x, this.area.y, this.area.w, this.area.h);
        }

        if (this.isChalkDisabled())
        {
            return;
        }

        this.undoIcon.setEnabled(this.document.canUndo());
        this.redoIcon.setEnabled(this.document.canRedo());

        if (!this.toolbar.area.isInside(context))
        {
            int r = Math.max(2, this.brushRadius);
            int cursorColor = this.tool == ChalkboardTool.ERASER ? Colors.WHITE : this.color;

            context.batcher.outline(x - r, y - r, x + r, y + r, cursorColor);
        }

        super.render(context);
    }
}
