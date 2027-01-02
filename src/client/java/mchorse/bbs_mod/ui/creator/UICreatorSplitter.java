package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.function.Consumer;

/**
 * UICreatorSplitter — Draggable vertical divider resizing hierarchy vs properties.
 */
public class UICreatorSplitter extends UIElement
{
    private final Consumer<Float> onSplit;
    private boolean dragging;
    private float split = 0.40F;

    public UICreatorSplitter(Consumer<Float> onSplit)
    {
        super();

        this.onSplit = onSplit;
    }

    public float getSplit()
    {
        return this.split;
    }

    public void setSplit(float split)
    {
        this.split = MathUtils.clamp(split, 0.15F, 0.85F);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            this.dragging = true;

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.dragging)
        {
            this.dragging = false;

            return true;
        }

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.dragging)
        {
            if (Window.isMouseButtonPressed(InputCodes.MOUSE_BUTTON_LEFT))
            {
                UIElement parent = this.hasParent() ? this.getParent() : null;

                if (parent != null && parent.area.h > 0)
                {
                    int relY = context.mouseY - parent.area.y;

                    this.split = MathUtils.clamp((float) relY / parent.area.h, 0.15F, 0.85F);

                    if (this.onSplit != null)
                    {
                        this.onSplit.accept(this.split);
                    }
                }
            }
            else
            {
                this.dragging = false;
            }
        }

        Area a = this.area;
        boolean hover = a.isInside(context) || this.dragging;

        int color = hover ? (0x88000000 | BBSSettings.primaryColor.get()) : BBSSettings.surfaceOutline();
        context.batcher.box(a.x, a.my() - 1, a.ex(), a.my() + 1, color);

        /* Center handle pill */
        int pillW = 24;
        int pillColor = hover ? 0xFFFFFFFF : 0x88FFFFFF;
        context.batcher.box(a.mx() - pillW / 2, a.my() - 1, a.mx() + pillW / 2, a.my() + 1, pillColor);

        super.render(context);
    }
}
