package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.textures.TextureBrush;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.BooleanSupplier;

/** The selected tool exposes only the controls it can use. */
public final class UITextureToolOptions extends UIScrollView
{
    private final TextureBrush brush;
    private final UITrackpad size;
    private final UITrackpad opacity;
    private final UITrackpad softness;
    private final UIIcon circle;
    private final UIIcon alpha;
    private final UIIcon mirrorX;
    private final UIIcon mirrorY;
    private final UIIcon grid;
    private final UIIcon onion;
    private final UIIcon pixelPerfect;
    private final UIIcon filled;
    private final UIIcon pressureSize;
    private final UIIcon pressureOpacity;
    private TextureBrush.Tool seen;
    private boolean seenPen;

    public UITextureToolOptions(TextureBrush brush, UITrackpad size)
    {
        super(ScrollDirection.HORIZONTAL);
        this.brush = brush;
        this.size = size;
        this.opacity = TextureEditorStyle.number((value) -> brush.opacity = value.floatValue() / 100F);
        this.opacity.integer().limit(1, 100, true).setValue(100);
        this.softness = TextureEditorStyle.number((value) -> brush.softness = value.floatValue() / 100F);
        this.softness.integer().limit(0, 100, true);
        this.size.tooltip(UIKeys.TEXTURES_BRUSH_SIZE);
        this.opacity.tooltip(UIKeys.CAMERA_PANELS_IMAGE_OPACITY);
        this.softness.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_SOFTNESS);
        this.circle = this.toggle(Icons.CIRCLE, UIKeys.KEYFRAMES_SHAPES_CIRCLE, () -> brush.circle, () -> brush.circle = !brush.circle);
        this.alpha = this.toggle(Icons.LOCKED, UIKeys.TEX_ALPHA_LOCK, () -> brush.alphaLock, () -> brush.alphaLock = !brush.alphaLock);
        this.mirrorX = this.toggle(Icons.HORIZONTAL, UIKeys.TEX_MIRROR_X, () -> brush.mirrorX, () -> brush.mirrorX = !brush.mirrorX);
        this.mirrorY = this.toggle(Icons.VERTICAL, UIKeys.TEX_MIRROR_Y, () -> brush.mirrorY, () -> brush.mirrorY = !brush.mirrorY);
        this.pixelPerfect = this.toggle(Icons.DIAMOND, UIKeys.TEXTURE_PAINTER_TOOL_PIXEL_PERFECT, () -> brush.pixelPerfect, () -> brush.pixelPerfect = !brush.pixelPerfect);
        this.filled = this.toggle(Icons.SQUARE, UIKeys.TEXTURE_PAINTER_SHAPE_FILLED, () -> brush.filled, () -> brush.filled = !brush.filled);
        this.pressureSize = this.toggle(Icons.SCALE, UIKeys.TEXTURE_PAINTER_PRESSURE_SIZE, () -> brush.pressureSize, () -> brush.pressureSize = !brush.pressureSize);
        this.pressureOpacity = this.toggle(Icons.DROP, UIKeys.TEXTURE_PAINTER_PRESSURE_OPACITY, () -> brush.pressureOpacity, () -> brush.pressureOpacity = !brush.pressureOpacity);
        this.grid = this.toggle(Icons.MATERIAL, UIKeys.TEX_GRID, () -> brush.grid, () -> brush.grid = !brush.grid);
        this.onion = this.toggle(Icons.VISIBLE, UIKeys.TEX_ONION, () -> brush.onion, () -> brush.onion = !brush.onion);
        this.size.wh(48, 20);
        this.opacity.wh(48, 20);
        this.softness.wh(48, 20);
        this.row(4).resize().scroll();
        this.sync();
    }

    private UIIcon toggle(Icon icon, IKey label, BooleanSupplier value, Runnable action)
    {
        UIIcon button = TextureEditorStyle.icon(icon, label, (element) -> action.run());
        button.highlight(value, Direction.BOTTOM);
        return button;
    }

    private void sync()
    {
        this.removeAll();
        TextureBrush.Tool tool = this.brush.tool;
        boolean paint = tool == TextureBrush.Tool.BRUSH || tool == TextureBrush.Tool.ERASER || tool == TextureBrush.Tool.SHADE || tool == TextureBrush.Tool.NOISE;
        boolean shape = tool == TextureBrush.Tool.LINE || tool == TextureBrush.Tool.RECTANGLE || tool == TextureBrush.Tool.ELLIPSE;
        if (paint || shape)
        {
            this.add(this.size);
        }
        if (paint || shape || tool == TextureBrush.Tool.FILL || tool == TextureBrush.Tool.GRADIENT)
        {
            this.add(this.opacity, this.alpha);
        }
        if (paint)
        {
            this.add(this.softness, this.circle);
        }
        if (paint || shape)
        {
            this.add(this.mirrorX, this.mirrorY);
        }

        if (tool == TextureBrush.Tool.BRUSH || tool == TextureBrush.Tool.ERASER)
        {
            this.add(this.pixelPerfect);
        }

        if (tool == TextureBrush.Tool.RECTANGLE || tool == TextureBrush.Tool.ELLIPSE)
        {
            this.add(this.filled);
        }
        /* They would do nothing without a pen */
        if (paint && BBSModClient.getPen().isSeen())
        {
            this.add(this.pressureSize, this.pressureOpacity);
        }

        this.add(this.grid, this.onion);
        this.seen = tool;
        this.seenPen = BBSModClient.getPen().isSeen();
        this.resize();
    }

    @Override
    public void render(UIContext context)
    {
        if (this.seen != this.brush.tool || this.seenPen != BBSModClient.getPen().isSeen())
        {
            this.sync();
        }
        super.render(context);
    }
}
