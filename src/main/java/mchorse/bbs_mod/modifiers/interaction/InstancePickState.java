package mchorse.bbs_mod.modifiers.interaction;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The state of an interaction mode in which the user clicks the tracks of modifiers on the timeline to choose
 * modifier instances (a click on a child track chooses its parent, since both carry the instance id). While it is
 * active every click is consumed, so no key is inserted; the eligible instances pulse. Separately, one instance can be
 * hovered from outside (a list in an inspector), which highlights its tracks. Pure Java, no UI.
 */
public final class InstancePickState
{
    private Predicate<String> eligible;
    private Consumer<String> picked;
    private Runnable ended;
    private boolean active;
    private String hovered = "";

    public boolean isActive()
    {
        return this.active;
    }

    /**
     * Enters the mode, replacing any earlier one without telling it that it ended.
     *
     * @param eligible which instance ids can be chosen
     * @param picked   receives the id of a chosen instance; the mode stays active, so several can be chosen
     * @param ended    runs when the mode is left
     */
    public void begin(Predicate<String> eligible, Consumer<String> picked, Runnable ended)
    {
        this.eligible = eligible;
        this.picked = picked;
        this.ended = ended;
        this.active = true;
    }

    /** Leaves the mode and tells whoever started it. */
    public void cancel()
    {
        if (!this.active)
        {
            return;
        }

        Runnable callback = this.ended;

        this.active = false;
        this.eligible = null;
        this.picked = null;
        this.ended = null;

        if (callback != null)
        {
            callback.run();
        }
    }

    /**
     * @return whether the click was consumed: always while the mode is active, never otherwise
     */
    public boolean pick(String instanceId)
    {
        if (!this.active)
        {
            return false;
        }

        if (instanceId != null && !instanceId.isEmpty() && this.eligible != null && this.eligible.test(instanceId) && this.picked != null)
        {
            this.picked.accept(instanceId);
        }

        return true;
    }

    /** Whether the tracks of an instance are highlighted: it can be chosen now, or it is hovered from a list. */
    public boolean highlights(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return false;
        }

        return instanceId.equals(this.hovered) || (this.active && this.eligible != null && this.eligible.test(instanceId));
    }

    public void hover(String instanceId)
    {
        this.hovered = instanceId == null ? "" : instanceId;
    }

    /** Stops hovering {@code instanceId}, unless another one took over meanwhile. */
    public void clearHover(String instanceId)
    {
        if (this.hovered.equals(instanceId))
        {
            this.hovered = "";
        }
    }
}
