package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.collab.values.ValueKeyframeInterpolation;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationTabbedContextMenu;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Dropdown control populated with interpolations that opens a categorized
 * {@link UIInterpolationTabbedContextMenu} instead of a long flat list.
 */
public class UIInterpolationDropdown extends UIDropdown
{
    private final List<IInterp> interpolations;

    public UIInterpolationDropdown(Consumer<UICirculate> callback)
    {
        this(ValueKeyframeInterpolation.interpolations(), callback);
    }

    public UIInterpolationDropdown(List<IInterp> interpolations, Consumer<UICirculate> callback)
    {
        super(callback);

        this.interpolations = new ArrayList<>(interpolations);

        for (IInterp interp : this.interpolations)
        {
            this.addLabel(UIKeys.C_INTERPOLATION.get(interp.getKey()));
        }
    }

    public IInterp getSelectedInterpolation()
    {
        int index = this.getValue();

        if (index >= 0 && index < this.interpolations.size())
        {
            return this.interpolations.get(index);
        }

        return this.interpolations.isEmpty() ? null : this.interpolations.get(0);
    }

    @Override
    protected UISimpleContextMenu createMenu(UIContext context)
    {
        return new UIInterpolationTabbedContextMenu(this.area, this.interpolations, this.getSelectedInterpolation(), this::pick);
    }
}
