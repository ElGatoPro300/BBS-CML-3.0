package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.interaction.InstancePickState;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/**
 * A row of the target list of a Color Mask. Hovering it washes the row with the colour of its modifier and highlights
 * the tracks of that modifier on the timeline, through the pick state.
 */
public class UIColorTargetToggle extends UIToggle
{
    private final String instanceId;
    private final int color;
    private final InstancePickState pick;

    public UIColorTargetToggle(IKey label, boolean value, String instanceId, int color, InstancePickState pick, Consumer<UIToggle> callback)
    {
        super(label, value, callback);

        this.instanceId = instanceId;
        this.color = color;
        this.pick = pick;
    }

    @Override
    public void render(UIContext context)
    {
        boolean hover = this.area.isInside(context);

        if (hover)
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.setA(this.color, 0.3F));
        }

        if (this.pick != null)
        {
            if (hover)
            {
                this.pick.hover(this.instanceId);
            }
            else
            {
                this.pick.clearHover(this.instanceId);
            }
        }

        super.render(context);
    }

    @Override
    public void removeFromParent()
    {
        if (this.pick != null)
        {
            this.pick.clearHover(this.instanceId);
        }

        super.removeFromParent();
    }
}
