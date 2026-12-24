package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadLayout;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Ring of actions that is open while its button is held: a stick points at one, and letting go of
 * the button does it.
 */
final class GamepadRadialMenu
{
    private static final int RADIUS_X = 110;
    private static final int RADIUS_Y = 70;
    private static final int MAX_LABEL = 100;

    private boolean open;
    private int slot = -1;

    boolean isOpen()
    {
        return this.open;
    }

    void open()
    {
        this.open = true;
        this.slot = -1;
    }

    void close()
    {
        this.open = false;
    }

    /** @return whether another action was just pointed at */
    boolean point(float x, float y)
    {
        int slot = GamepadInputMath.getSector(x, y, GamepadLayout.RADIAL_SLOTS);

        /* The stick going back to its center, as when letting go of everything at once, keeps the last one */
        if (slot < 0 || slot == this.slot)
        {
            return false;
        }

        this.slot = slot;

        return true;
    }

    /** @return what to do on closing, which is nothing when no action was pointed at */
    GamepadBinding pick()
    {
        this.open = false;

        return this.slot < 0 ? GamepadBinding.NONE : GamepadSettings.getRadialBinding(this.slot);
    }

    void render(UIBaseMenu menu)
    {
        Batcher2D batcher = menu.context.batcher;
        int cx = menu.width / 2;
        int cy = menu.height / 2;

        batcher.box(0, 0, menu.width, menu.height, Colors.A50);

        for (int i = 0; i < GamepadLayout.RADIAL_SLOTS; i++)
        {
            GamepadBinding binding = GamepadSettings.getRadialBinding(i);

            if (binding.is(GamepadAction.NONE))
            {
                continue;
            }

            double angle = Math.PI * 2D * i / GamepadLayout.RADIAL_SLOTS;
            String label = batcher.getFont().limitToWidth(GamepadBindings.getLabel(binding).get(), MAX_LABEL);
            int w = batcher.getFont().getWidth(label);
            int x = cx + (int) Math.round(Math.sin(angle) * RADIUS_X) - w / 2;
            int y = cy - (int) Math.round(Math.cos(angle) * RADIUS_Y) - batcher.getFont().getHeight() / 2;

            x = MathUtils.clamp(x, 8, Math.max(8, menu.width - w - 8));

            batcher.textCard(label, x, y, Colors.WHITE, i == this.slot ? BBSSettings.primaryColor(Colors.A100) : Colors.A75, 5);
        }
    }
}
