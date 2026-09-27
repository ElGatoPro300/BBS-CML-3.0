package mchorse.bbs_mod.ui.utils.bones;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Control with a button that shows the current bone and opens the bone picker popup,
 * with optional eyedropper icon for viewport picking.
 */
public class UIBonePicker extends UIElement
{
    public final UIButton button;
    public final UIIcon eyedropper;

    private Consumer<String> callback;
    private Consumer<UIBonePickerContextMenu> menu;
    private Viewport viewport;
    private boolean picking;

    private Supplier<String> bound;
    private IKey emptyLabel;

    public UIBonePicker()
    {
        this((Consumer<String>) null);
    }

    public UIBonePicker(Consumer<String> callback)
    {
        this.callback = callback;

        this.button = new UIButton(IKey.EMPTY, (b) -> this.openMenu());

        this.eyedropper = new UIIcon(Icons.EYEDROPPER, (b) -> this.togglePicking())
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                if (UIBonePicker.this.picking)
                {
                    context.batcher.highlight(this.area, Direction.BOTTOM);
                }

                super.renderSkin(context);
            }
        };
        this.eyedropper.wh(16, 16);

        this.h(UIConstants.CONTROL_HEIGHT);
        this.row(UIConstants.MARGIN).preferred(0);
        this.add(this.button);
    }

    public UIBonePicker menu(Consumer<UIBonePickerContextMenu> configurator)
    {
        this.menu = configurator;

        return this;
    }

    public UIBonePicker viewport(Viewport viewport)
    {
        this.viewport = viewport;

        boolean shown = this.eyedropper.getParent() != null;

        if (viewport != null && !shown)
        {
            this.add(this.eyedropper);
        }
        else if (viewport == null && shown)
        {
            this.eyedropper.removeFromParent();
        }

        return this;
    }

    public UIBonePicker bind(Supplier<String> get, Consumer<String> set, IKey empty)
    {
        this.bound = get;
        this.emptyLabel = empty;
        this.callback = (bone) ->
        {
            set.accept(bone);
            this.refresh();
        };

        this.refresh();

        return this;
    }

    public void refresh()
    {
        if (this.bound != null)
        {
            String bone = this.bound.get();

            this.setLabel(bone == null || bone.isEmpty() ? this.emptyLabel : IKey.raw(bone));
        }
    }

    public void setLabel(IKey label)
    {
        this.button.label = label;
    }

    @Override
    public UIElement tooltip(IKey tooltip)
    {
        this.button.tooltip(tooltip);

        return this;
    }

    @Override
    public void setEnabled(boolean enabled)
    {
        super.setEnabled(enabled);

        this.button.setEnabled(enabled);
        this.eyedropper.setEnabled(enabled);
    }

    private void openMenu()
    {
        if (this.picking && this.viewport != null)
        {
            this.viewport.stopPicking();
        }

        if (this.menu == null)
        {
            return;
        }

        UIBonePickerContextMenu popup = new UIBonePickerContextMenu(this.callback);
        this.menu.accept(popup);

        if (!popup.isEmpty())
        {
            this.getContext().replaceContextMenu(popup);
        }
    }

    private void togglePicking()
    {
        if (this.viewport == null)
        {
            return;
        }

        if (this.picking)
        {
            this.viewport.stopPicking();
            return;
        }

        this.picking = true;
        this.viewport.startPicking((bone) ->
        {
            this.picking = false;

            if (bone != null && !bone.isEmpty() && this.callback != null)
            {
                this.callback.accept(bone);
            }
        });
    }

    public interface Viewport
    {
        void startPicking(Consumer<String> callback);

        void stopPicking();
    }
}
