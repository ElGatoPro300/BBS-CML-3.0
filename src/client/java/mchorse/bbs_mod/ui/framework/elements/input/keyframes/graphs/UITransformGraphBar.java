package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UISurfaceControl;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.curves.TransformCurveComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * Bar under the graph of a track of transforms or poses: the bone, what of it is shown, the axis, and the number of the
 * picked keyframe. It looks like the toolbar of the timeline, and what is less needed gives way when it is narrow.
 */
public final class UITransformGraphBar extends UIElement
{
    public static final int HEIGHT = 20;

    private static final int BUTTON = 20;
    private static final int PADDING = 4;
    private static final int GAP = 9;
    private static final int BONE_WIDTH = 90;

    /* How much the bar gives way, each step on top of the ones before */
    private static final int NO_LABEL = 1;
    private static final int NO_VALUE = 2;
    private static final int NO_BONE_NAME = 3;
    private static final int GROUPS_IN_MENU = 4;

    private final UIKeyframes keyframes;
    private final TransformGraphChannels channels;
    private final List<Button> buttons = new ArrayList<>();
    private final List<Integer> separators = new ArrayList<>();
    private int x;

    public UITransformGraphBar(UIKeyframes keyframes, TransformGraphChannels channels)
    {
        this.keyframes = keyframes;
        this.channels = channels;

        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
        this.tooltip(new ButtonTooltip());
    }

    /* Layout */

    private void layout(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        int value = this.valueWidth(font);

        for (int step = 0; step <= GROUPS_IN_MENU; step++)
        {
            this.fill(context, step);

            if (this.x + (step < NO_VALUE ? value : 0) <= this.area.ex() - PADDING)
            {
                return;
            }
        }
    }

    private int valueWidth(FontRenderer font)
    {
        String value = this.getValue();

        return value.isEmpty() ? 0 : font.getWidth(value) + PADDING * 2;
    }

    private String getValue()
    {
        return this.keyframes.getGraph() instanceof UITransformValueGraph graph ? graph.getValueLabel() : "";
    }

    private void fill(UIContext context, int step)
    {
        UIKeyframeSheet sheet = this.keyframes.getGraph().getLastSheet();
        FontRenderer font = context.batcher.getFont();
        TransformGraphChannels.Group active = this.channels.getGroup();

        this.x = this.area.x + PADDING;
        this.buttons.clear();
        this.separators.clear();

        if (!this.channels.getBone().isEmpty())
        {
            String name = step < NO_BONE_NAME ? font.limitToWidth(this.channels.getBone(), BONE_WIDTH) : null;

            this.button(font, Icons.LIMB, name, IKey.constant(this.channels.getBone()), Colors.WHITE, false, () -> this.openBones(context, sheet));
            this.separate();
        }

        this.button(font, Icons.CURVES, active == null && step < NO_LABEL ? UIKeys.CAMERA_PANELS_INTERPOLATION.get() : null, UIKeys.CAMERA_PANELS_INTERPOLATION,
            Colors.WHITE, active == null, () -> this.channels.showProgress(sheet));

        if (!this.channels.hasTransform(sheet))
        {
            return;
        }

        if (step < GROUPS_IN_MENU)
        {
            for (TransformGraphChannels.Group group : this.channels.getGroups(sheet))
            {
                boolean selected = group == active;

                this.button(font, group.icon, selected && step < NO_LABEL ? group.title.get() : null, group.title, Colors.WHITE, selected, () -> this.channels.show(sheet, group));
            }
        }
        else
        {
            this.button(font, active == null ? Icons.MORE : active.icon, null, active == null ? UIKeys.TIMELINE_TOOLBAR_TRANSFORM : active.title, Colors.WHITE, active != null, () -> this.openGroups(context, sheet));
        }

        if (active == null)
        {
            return;
        }

        this.separate();

        for (TransformCurveComponent component : this.channels.getComponents(sheet, active))
        {
            this.button(font, null, TransformGraphChannels.letter(component), TransformGraphChannels.title(component), TransformGraphChannels.color(component),
                component == this.channels.getComponent(), () -> this.channels.show(sheet, component));
        }
    }

    private void button(FontRenderer font, Icon icon, String text, IKey title, int color, boolean active, Runnable action)
    {
        int width = BUTTON;

        if (icon != null && text != null)
        {
            width += font.getWidth(text) + PADDING;
        }

        this.buttons.add(new Button(new Area(this.x, this.area.y + 1, width, this.area.h - 1), icon, text, title, color, active, action));
        this.x += width;
    }

    private void separate()
    {
        this.separators.add(this.x + GAP / 2);
        this.x += GAP;
    }

    private Button getButton(UIContext context)
    {
        for (Button button : this.buttons)
        {
            if (button.area.isInside(context))
            {
                return button;
            }
        }

        return null;
    }

    /* Input */

    private void openBones(UIContext context, UIKeyframeSheet sheet)
    {
        context.replaceContextMenu((menu) ->
        {
            for (String name : this.channels.getBones(sheet))
            {
                menu.action(Icons.LIMB, IKey.constant(name), name.equals(this.channels.getBone()), () -> this.channels.showBone(sheet, name));
            }
        });
    }

    private void openGroups(UIContext context, UIKeyframeSheet sheet)
    {
        context.replaceContextMenu((menu) ->
        {
            for (TransformGraphChannels.Group group : this.channels.getGroups(sheet))
            {
                menu.action(group.icon, group.title, group == this.channels.getGroup(), () -> this.channels.show(sheet, group));
            }
        });
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context) || context.mouseButton != 0)
        {
            return false;
        }

        Button button = this.getButton(context);

        if (button != null)
        {
            UIUtils.playClick();
            button.action.run();
        }

        return true;
    }

    /* A drag that began on the graph can end over the bar */
    @Override
    protected boolean blocksMouseRelease(UIContext context)
    {
        return false;
    }

    /* Rendering */

    /** Drawn apart from the other elements, over the line of the playhead. */
    public void renderBar(UIContext context)
    {
        if (!this.isVisible())
        {
            return;
        }

        Area a = this.area;
        FontRenderer font = context.batcher.getFont();

        this.layout(context);

        /* The surface can let the graph through, so the bar is backed first */
        a.render(context.batcher, Colors.A100);
        a.render(context.batcher, BBSSettings.surfaceDark());
        context.batcher.box(a.x, a.y, a.ex(), a.y + 1, BBSSettings.surfaceOutline());

        context.batcher.clip(a, context);

        for (int separator : this.separators)
        {
            context.batcher.box(separator, a.y + 5, separator + 1, a.ey() - 4, BBSSettings.surfaceOutline());
        }

        Button hovered = this.getButton(context);

        for (Button button : this.buttons)
        {
            this.renderButton(context, button, button == hovered);
        }

        int width = this.valueWidth(font);

        if (width > 0 && this.x + width <= a.ex() - PADDING)
        {
            context.batcher.text(this.getValue(), a.ex() - width, a.y + 1 + (a.h - 1 - font.getHeight()) / 2 + 1, Colors.A100 | TransformGraphChannels.color(this.channels.getComponent()), false);
        }

        context.batcher.unclip(context);
    }

    private void renderButton(UIContext context, Button button, boolean hovered)
    {
        Area a = button.area;
        FontRenderer font = context.batcher.getFont();

        if (button.active)
        {
            UISurfaceControl.renderActiveIconBackground(context, a, hovered ? 1F : 0F);
        }
        else if (hovered)
        {
            a.render(context.batcher, BBSSettings.primaryColor(Colors.A50));
        }

        if (button.icon != null)
        {
            context.batcher.icon(button.icon, Colors.WHITE, a.x + BUTTON / 2, a.my(), 0.5F, 0.5F);
        }

        if (button.text != null)
        {
            int x = button.icon != null ? a.x + BUTTON : a.mx() - font.getWidth(button.text) / 2;

            context.batcher.text(button.text, x, a.y + (a.h - font.getHeight()) / 2 + 1, Colors.A100 | button.color, false);
        }

        if (button.icon == null && button.active)
        {
            context.batcher.box(a.x, a.ey() - 2, a.ex(), a.ey(), Colors.A100 | button.color);
        }
    }

    private record Button(Area area, Icon icon, String text, IKey title, int color, boolean active, Runnable action)
    {}

    /** Names the button under the pointer. */
    private final class ButtonTooltip implements ITooltip
    {
        @Override
        public IKey getLabel()
        {
            return IKey.EMPTY;
        }

        @Override
        public void renderTooltip(UIContext context)
        {
            Button button = UITransformGraphBar.this.getButton(context);

            if (button != null)
            {
                context.tooltip.area.copy(button.area);
                new LabelTooltip(button.title, Direction.TOP).renderTooltip(context);
            }
        }
    }
}
