package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.ModifierBindingChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Minimal Block-K-ready interaction mode: pick a replay timeline sheet and
 * append a {@link ModifierReplayBinding}. Structural Value writes go through
 * {@link mchorse.bbs_mod.modifiers.model.ModifierReplayBindings#addBinding}
 * so film/form undo caches see one step.
 */
public final class ModifierTrackPickInteraction
{
    private Modifier modifier;
    private Consumer<ModifierReplayBinding> afterBound;
    private Runnable beforeBind;
    private Runnable onEnded;
    private String clipId;
    private boolean active;
    /* Form the picked sheet ids are relative to (set by the panel before the pick). */
    private Form form;
    /* Persistent-id path of the modifier's owner below {@link #form} ("" for the root). */
    private String ownerPath = "";

    public void bindForm(Form form)
    {
        this.bindForm(form, "");
    }

    /**
     * @param root      form the picked sheet ids are relative to
     * @param ownerPath persistent-id path from {@code root} to the form that owns
     *                  the modifier ({@code ""} when it owns it)
     */
    public void bindForm(Form root, String ownerPath)
    {
        this.form = root;
        this.ownerPath = ownerPath == null ? "" : ownerPath;
    }

    public boolean isActive()
    {
        return this.active;
    }

    public Modifier getModifier()
    {
        return this.modifier;
    }

    /**
     * Eligible overlayable sheets pulse while this mode is active.
     */
    public boolean shouldHighlight(UIKeyframeSheet sheet)
    {
        if (!this.active || this.modifier == null)
        {
            return false;
        }

        if (this.modifier.targetFilter.getScope() == ModifierScope.CLIP)
        {
            return ModifierClipBindingFromSheet.isEligible(sheet);
        }

        return ModifierReplayBindingFromSheet.isEligible(sheet);
    }

    /**
     * Enter pick mode for {@code modifier}. Replaces any prior session.
     *
     * @param beforeBind runs immediately before the structural Value write
     *                   (e.g. {@code markNextUndoUnmergeable})
     */
    public void begin(
        Modifier modifier,
        Consumer<ModifierReplayBinding> afterBound,
        Runnable beforeBind,
        Runnable onEnded
    )
    {
        this.cancelQuiet();
        this.modifier = Objects.requireNonNull(modifier, "modifier");
        this.afterBound = afterBound;
        this.beforeBind = beforeBind;
        this.onEnded = onEnded;
        this.clipId = null;
        this.active = true;
    }

    /**
     * Clip workspace track pick (phase 2). Binding writes {@code CLIP_NUMERIC_TRACK}
     * with {@code clipId}.
     */
    public void beginClip(
        Modifier modifier,
        String clipId,
        Consumer<ModifierReplayBinding> afterBound,
        Runnable beforeBind,
        Runnable onEnded
    )
    {
        this.begin(modifier, afterBound, beforeBind, onEnded);
        this.clipId = clipId == null ? "" : clipId;
    }

    public void cancel()
    {
        if (!this.active)
        {
            return;
        }

        this.cancelQuiet();
        this.fireEnded();
    }

    /**
     * @return {@code true} if the sheet was consumed (caller must not insert keys)
     */
    public boolean tryPick(UIKeyframeSheet sheet)
    {
        if (!this.active || this.modifier == null || sheet == null)
        {
            return false;
        }

        ModifierScope scope = this.modifier.targetFilter.getScope();
        ModifierReplayBinding binding;

        if (scope == ModifierScope.CLIP)
        {
            binding = ModifierClipBindingFromSheet.create(sheet, this.clipId);
        }
        else if (scope == ModifierScope.REPLAY || ModifierBindingChrome.shown(this.modifier))
        {
            /* A type that keeps its bindings in the Form or Limb scope (the Step) picks the track like a Replay one */
            binding = ModifierReplayBindingFromSheet.create(sheet, this.form, this.ownerPath);
        }
        else
        {
            this.cancel();

            return true;
        }

        if (binding == null)
        {
            return true;
        }

        Modifier target = this.modifier;
        Consumer<ModifierReplayBinding> after = this.afterBound;
        Runnable before = this.beforeBind;

        this.cancelQuiet();

        if (before != null)
        {
            before.run();
        }

        target.replayBindings.addBinding(binding);

        if (after != null)
        {
            after.accept(binding);
        }

        this.fireEnded();

        return true;
    }

    private void cancelQuiet()
    {
        this.active = false;
        this.modifier = null;
        this.afterBound = null;
        this.beforeBind = null;
        this.clipId = null;
    }

    private void fireEnded()
    {
        Runnable ended = this.onEnded;

        this.onEnded = null;

        if (ended != null)
        {
            ended.run();
        }
    }
}
