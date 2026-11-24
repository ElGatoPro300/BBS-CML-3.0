package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipIdentity;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Clip workspace Add-binding: select eligible camera clip → embed keyframes →
 * click numeric track → append {@code CLIP_NUMERIC_TRACK} binding → restore.
 */
public final class ModifierClipBindingPickSession implements ModifierReplayBindingPickLauncher
{
    private final ModifierClipBindingPickHost host;

    private Modifier modifier;
    private Consumer<ModifierReplayBinding> afterBound;
    private Runnable beforeBind;
    private Phase phase = Phase.IDLE;
    private String pendingClipId = "";

    public ModifierClipBindingPickSession(ModifierClipBindingPickHost host)
    {
        this.host = Objects.requireNonNull(host, "host");
    }

    public boolean isActive()
    {
        return this.phase != Phase.IDLE;
    }

    public boolean isSelectingClip()
    {
        return this.phase == Phase.SELECT_CLIP;
    }

    @Override
    public void launch(
        Modifier modifier,
        Consumer<ModifierReplayBinding> afterBound,
        Runnable beforeBind
    )
    {
        if (modifier == null || modifier.targetFilter.getScope() != ModifierScope.CLIP)
        {
            return;
        }

        if (this.isActive())
        {
            this.cancel();
        }

        ModifierTrackPickInteraction pick = this.host.getTrackPickInteraction();

        if (pick != null && pick.isActive())
        {
            pick.cancel();
        }

        this.cancelQuiet();
        this.modifier = modifier;
        this.afterBound = afterBound;
        this.beforeBind = beforeBind;
        this.phase = Phase.SELECT_CLIP;
        this.pendingClipId = "";
        this.host.focusCameraTimeline();
        this.host.clearEmbedView();
    }

    /**
     * Phase 1: user clicked a clip on the camera timeline.
     *
     * @return {@code true} when the click was consumed by this session
     */
    public boolean trySelectClip(Clip clip)
    {
        if (!this.isSelectingClip() || this.modifier == null)
        {
            return false;
        }

        UIContext context = this.host.uiContext();

        if (clip == null)
        {
            return true;
        }

        if (!ModifierClipBindingEligibility.hasNumericOverlayTrack(clip))
        {
            if (context != null)
            {
                context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_CLIP_PICK_INELIGIBLE);
            }

            return true;
        }

        this.host.pickCameraClip(clip);

        UIClipsPanel camera = this.host.getCameraEditor();
        UIClip panel = camera == null ? null : camera.getPanel();

        if (panel == null || !panel.openKeyframeEmbed())
        {
            if (context != null)
            {
                context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_CLIP_PICK_INELIGIBLE);
            }

            return true;
        }

        UIKeyframeEditor editor = panel.getKeyframeEmbedEditor();
        String clipId = ClipIdentity.ensure(clip);

        this.pendingClipId = clipId;
        this.phase = Phase.PICK_TRACK;
        this.host.wireEmbedTrackPick(editor, true);

        ModifierTrackPickInteraction pick = this.host.getTrackPickInteraction();

        if (pick == null)
        {
            this.cancel();

            return true;
        }

        pick.beginClip(
            this.modifier,
            clipId,
            this.afterBound,
            this.beforeBind,
            this::restore
        );

        return true;
    }

    public void cancel()
    {
        if (!this.isActive())
        {
            return;
        }

        ModifierTrackPickInteraction pick = this.host.getTrackPickInteraction();

        if (pick != null && pick.isActive())
        {
            /* cancelQuiet via cancel → fires restore once through onEnded. */
            pick.cancel();

            return;
        }

        this.restore();
    }

    private void restore()
    {
        UIClipsPanel camera = this.host.getCameraEditor();
        UIClip panel = camera == null ? null : camera.getPanel();
        UIKeyframeEditor editor = panel == null ? null : panel.getKeyframeEmbedEditor();

        this.host.wireEmbedTrackPick(editor, false);
        this.host.clearEmbedView();
        this.cancelQuiet();
        this.host.focusModifiersTimeline();
    }

    private void cancelQuiet()
    {
        this.phase = Phase.IDLE;
        this.modifier = null;
        this.afterBound = null;
        this.beforeBind = null;
        this.pendingClipId = "";
    }

    private enum Phase
    {
        IDLE,
        SELECT_CLIP,
        PICK_TRACK
    }
}
