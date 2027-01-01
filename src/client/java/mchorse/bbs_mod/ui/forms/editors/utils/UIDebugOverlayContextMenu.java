package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueDebugElement;
import mchorse.bbs_mod.settings.values.ui.ValueIKDebug;
import mchorse.bbs_mod.settings.values.ui.ValueModelDebug;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact look editor for a model debug overlay (IK or physics).
 */
public class UIDebugOverlayContextMenu extends UIContextMenu
{
    public UIIcon enable;
    public UIIcon xray;
    public UIIcon dashed;
    public UIIcon outline;
    public UITrackpad opacity;
    public UITrackpad unselected;

    private ValueModelDebug config;
    private UIElement column;
    private final List<UIText> titles = new ArrayList<>();

    public UIDebugOverlayContextMenu(ValueModelDebug config)
    {
        this.config = config;

        this.enable = new UIIcon(() -> this.config.enabled.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.config.enabled.toggle());
        this.enable.tooltip(UIKeys.MODEL_DEBUG_ENABLED);
        this.xray = new UIIcon(Icons.FADING, (b) -> this.config.xray.toggle());
        this.xray.highlight(this.config.xray::get, Direction.BOTTOM);
        this.xray.tooltip(UIKeys.MODEL_DEBUG_XRAY);
        this.dashed = new UIIcon(Icons.LINE, (b) -> this.config.dashed.toggle());
        this.dashed.highlight(this.config.dashed::get, Direction.BOTTOM);
        this.dashed.tooltip(UIKeys.MODEL_DEBUG_DASHED);

        this.opacity = new UITrackpad((v) -> this.config.opacity.set(v.floatValue()));
        this.opacity.limit(this.config.opacity).setValue(this.config.opacity.get());

        List<UIElement> rows = new ArrayList<>();

        UIElement toggles = UI.row(this.enable, this.xray, this.dashed);

        if (this.config.outline != null)
        {
            this.outline = new UIIcon(Icons.OUTLINE_SPHERE, (b) -> this.config.outline.toggle());
            this.outline.highlight(this.config.outline::get, Direction.BOTTOM);
            this.outline.tooltip(UIKeys.MODEL_DEBUG_OUTLINE);
            toggles.add(this.outline);
        }

        rows.add(toggles);

        for (ValueDebugElement element : config.getElements())
        {
            rows.add(this.title(L10n.lang("bbs.ui.model_debug." + element.getId())));
            rows.add(this.row(element));
        }

        if (config instanceof ValueIKDebug ik)
        {
            UIIcon sides = new UIIcon(() -> ik.sides.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> ik.sides.toggle());

            sides.tooltip(UIKeys.MODEL_DEBUG_SIDES_TOOLTIP);
            rows.add(this.title(UIKeys.MODEL_DEBUG_SIDES));
            rows.add(UI.row(sides, this.color(ik.left, UIKeys.MODEL_DEBUG_SIDES_LEFT), this.color(ik.center, UIKeys.MODEL_DEBUG_SIDES_CENTER), this.color(ik.right, UIKeys.MODEL_DEBUG_SIDES_RIGHT)));

            UIToggle shapes = new UIToggle(UIKeys.MODEL_DEBUG_LIMB_SHAPES, ik.limbShapes.get(), (b) -> ik.limbShapes.set(b.getValue()));

            shapes.tooltip(UIKeys.MODEL_DEBUG_LIMB_SHAPES_TOOLTIP);
            rows.add(shapes);
        }

        rows.add(this.title(UIKeys.MODEL_DEBUG_OPACITY));
        rows.add(this.opacity);

        if (config instanceof ValueIKDebug ik)
        {
            this.unselected = new UITrackpad((v) -> ik.unselected.set(v.floatValue()));
            this.unselected.limit(ik.unselected).setValue(ik.unselected.get());

            rows.add(this.title(UIKeys.MODEL_DEBUG_UNSELECTED));
            rows.add(this.unselected);
        }

        this.column = UI.column(4, 8, rows.toArray(new UIElement[0]));
        this.column.relative(this).w(210);

        this.add(this.column);
        this.column.resize();

        /* The menu takes its height when it opens, before the texts are drawn: their lines are counted now that they have a width */
        this.titles.forEach(UIText::measure);
        this.column.resize();
    }

    /** A text that goes on in another line when it does not fit, as it does in some languages. */
    private UIText title(IKey text)
    {
        UIText title = new UIText(text);

        this.titles.add(title);

        return title;
    }

    private UIColor color(ValueInt value, IKey tooltip)
    {
        UIColor color = new UIColor((c) -> value.set(c));

        color.setColor(value.get());
        color.tooltip(tooltip);

        return color;
    }

    private UIElement row(ValueDebugElement element)
    {
        UIIcon visible = new UIIcon(() -> element.visible.get() ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> element.visible.toggle());
        UIColor color = new UIColor((c) -> element.color.set(c));
        UITrackpad size = new UITrackpad((v) -> element.size.set(v.floatValue()));

        color.setColor(element.color.get());
        size.limit(element.size).setValue(element.size.get());

        if (element.shape == null)
        {
            return UI.row(visible, color, size);
        }

        UIIcon shape = new UIIcon(() -> shapeIcon(element.shape.get()), (b) -> element.shape.set((element.shape.get() + 1) % ValueDebugElement.SHAPES));
        shape.tooltip(UIKeys.MODEL_DEBUG_SHAPE);

        return UI.row(shape, visible, color, size);
    }

    private static Icon shapeIcon(int shape)
    {
        if (shape == ValueDebugElement.SHAPE_CUBE)
        {
            return Icons.BLOCK;
        }
        else if (shape == ValueDebugElement.SHAPE_DIAMOND)
        {
            return Icons.DIAMOND;
        }
        else if (shape == ValueDebugElement.SHAPE_RING)
        {
            return Icons.CIRCLE;
        }
        else if (shape == ValueDebugElement.SHAPE_CROSS)
        {
            return Icons.ADD;
        }

        return Icons.SPHERE;
    }

    @Override
    public boolean isEmpty()
    {
        return false;
    }

    @Override
    public void setMouse(UIContext context)
    {
        this.xy(context.mouseX(), context.mouseY())
            .wh(this.column.area.w, this.column.area.h)
            .bounds(context.menu.overlay, 5);
    }
}
