package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.input.GamepadTargets.Target;
import mchorse.bbs_mod.ui.input.FocusFinder;
import mchorse.bbs_mod.ui.input.FocusFinder.Box;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * Goes from control to control with the directional pad. The pointer sits in the control, which is
 * outlined instead of showing the cursor, so everything else works as if it was pointed at.
 */
final class GamepadNavigator
{
    /** How long to follow a control after going to it, as the list it is in may still be scrolling. */
    private static final long FOLLOW_MS = 500L;

    private Target target;
    private long followUntil;

    boolean isActive()
    {
        return this.target != null;
    }

    void clear()
    {
        this.target = null;
    }

    void move(UIBaseMenu menu, GamepadPointer pointer, int dx, int dy, long now)
    {
        List<Target> targets = GamepadTargets.collect(menu);
        Target current = this.target == null ? null : this.find(targets, this.target);

        if (current == null)
        {
            int index = FocusFinder.findAt(this.getBoxes(targets), pointer.getX(), pointer.getY());

            current = index < 0 ? null : targets.get(index);
        }

        Box from = current == null ? new Box(pointer.getX(), pointer.getY(), 1, 1) : current.box();
        List<Target> reachable = new ArrayList<>();

        for (Target target : targets)
        {
            /* What is scrolled out of sight can only be reached from the same list */
            if (target.visible() || (current != null && target.container() == current.container()))
            {
                reachable.add(target);
            }
        }

        int next = FocusFinder.find(from, this.getBoxes(reachable), dx, dy);

        if (next < 0)
        {
            return;
        }

        this.target = reachable.get(next);
        this.followUntil = now + FOLLOW_MS;

        if (!this.target.visible() && this.target.reveal() != null)
        {
            this.target.reveal().run();
        }

        this.point(pointer);
    }

    void update(UIBaseMenu menu, GamepadPointer pointer, long now)
    {
        if (this.target == null || now > this.followUntil)
        {
            return;
        }

        this.target = this.find(GamepadTargets.collect(menu), this.target);

        if (this.target != null)
        {
            this.point(pointer);
        }
    }

    void render(UIBaseMenu menu)
    {
        Box box = this.target.box();
        int color = BBSSettings.primaryColor(Colors.A100);

        menu.context.batcher.outline(box.x() - 1, box.y() - 1, box.x() + box.w() + 1, box.y() + box.h() + 1, Colors.WHITE);
        menu.context.batcher.outline(box.x() - 2, box.y() - 2, box.x() + box.w() + 2, box.y() + box.h() + 2, color);
    }

    private void point(GamepadPointer pointer)
    {
        pointer.set(this.target.box().centerX(), this.target.box().centerY());
    }

    private Target find(List<Target> targets, Target same)
    {
        for (Target target : targets)
        {
            if (target.isSame(same))
            {
                return target;
            }
        }

        return null;
    }

    private List<Box> getBoxes(List<Target> targets)
    {
        List<Box> boxes = new ArrayList<>();

        for (Target target : targets)
        {
            boxes.add(target.box());
        }

        return boxes;
    }
}
