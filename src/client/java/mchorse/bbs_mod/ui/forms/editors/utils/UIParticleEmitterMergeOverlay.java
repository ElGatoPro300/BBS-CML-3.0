package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.capture.EmitterMerge;
import mchorse.bbs_mod.film.capture.ParticleEmitterMerge;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * The window that asks for the stretch of ticks of each of the two emitters to merge, and says at once whether they can be merged and, when
 * not, why (EM2). The stretches start as all that each emitter holds. Merge hands the plan and its verdict to the callback.
 */
public final class UIParticleEmitterMergeOverlay extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 5;
    private static final int LABEL_HEIGHT = 14;
    private static final int TITLE_HEIGHT = 20;
    private static final int VERDICT_HEIGHT = 30;

    private final ParticleEmitterMerge.Plan plan;
    private final Merged callback;
    private final UITrackpad aFrom = new UITrackpad((v) -> this.verdict());
    private final UITrackpad aTo = new UITrackpad((v) -> this.verdict());
    private final UITrackpad bFrom = new UITrackpad((v) -> this.verdict());
    private final UITrackpad bTo = new UITrackpad((v) -> this.verdict());
    private final UILabel verdict = UI.label(UIKeys.GENERAL_NONE, VERDICT_HEIGHT);
    private final UIButton merge;
    private EmitterMerge.Verdict last;

    /** What is done with a merge that can be made. */
    public interface Merged
    {
        /** @param close closes the window */
        void accept(ParticleEmitterMerge.Plan plan, EmitterMerge.Verdict verdict, Runnable close);
    }

    /**
     * @param firstName the name of the earlier emitter of the plan, as the list shows it
     * @param secondName the name of the later one
     */
    public static void open(UIContext context, ParticleEmitterMerge.Plan plan, IKey firstName, IKey secondName, Merged callback)
    {
        UIOverlay.addOverlay(context, new UIParticleEmitterMergeOverlay(plan, firstName, secondName, callback), 340, height());
    }

    private static int height()
    {
        return TITLE_HEIGHT + 2 * PADDING + 2 * (LABEL_HEIGHT + UIConstants.CONTROL_HEIGHT) + VERDICT_HEIGHT + UIConstants.CONTROL_HEIGHT + 6 * GAP;
    }

    private UIParticleEmitterMergeOverlay(ParticleEmitterMerge.Plan plan, IKey firstName, IKey secondName, Merged callback)
    {
        super(UIKeys.PARTICLE_MERGE_SUBMENU);

        this.plan = plan;
        this.callback = callback;

        float[] range = plan.range();

        this.aFrom.setValue(range[0]);
        this.aTo.setValue(range[1]);
        this.bFrom.setValue(range[2]);
        this.bTo.setValue(range[3]);

        this.verdict.labelAnchor(0F, 0.5F);
        this.merge = new UIButton(UIKeys.PARTICLE_MERGE_BUTTON, (b) -> this.callback.accept(this.plan, this.last, this::close));

        UIElement body = UI.column(GAP, PADDING,
            UI.label(UIKeys.PARTICLE_MERGE_STRETCH.format(firstName.get()), LABEL_HEIGHT),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.aFrom, this.aTo),
            UI.label(UIKeys.PARTICLE_MERGE_STRETCH.format(secondName.get()), LABEL_HEIGHT),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.bFrom, this.bTo),
            this.verdict,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.merge)
        );

        body.relative(this.content).w(1F).h(1F);
        this.content.add(body);
        this.verdict();
    }

    /** Asks again with the stretches as they are, and shows the answer. */
    private void verdict()
    {
        this.last = ParticleEmitterMerge.test(this.plan, (float) this.aFrom.getValue(), (float) this.aTo.getValue(), (float) this.bFrom.getValue(), (float) this.bTo.getValue());
        this.verdict.label = this.text(this.last);
        this.verdict.color = this.last.ok() ? Colors.mulRGB(Colors.GREEN, 0.75F) : Colors.RED;
        this.merge.setEnabled(this.last.ok());
    }

    private IKey text(EmitterMerge.Verdict answer)
    {
        String track = answer.track();
        String tick = String.valueOf(answer.tick());

        return switch (answer.reason())
        {
            case NONE -> UIKeys.PARTICLE_MERGE_OK.format(answer.equal());
            case OVERLAP -> UIKeys.PARTICLE_MERGE_OVERLAP;
            case BOTH_ON -> UIKeys.PARTICLE_MERGE_BOTH_ON;
            case INTERLEAVED -> UIKeys.PARTICLE_MERGE_INTERLEAVED.format(track, tick);
            case DIFFERENT_AT_JOINT -> UIKeys.PARTICLE_MERGE_DIFFERENT.format(track, tick);
            case TRIMMED_KEYS -> UIKeys.PARTICLE_MERGE_TRIMMED.format(track, tick);
            case BASE_DIFFERS -> UIKeys.PARTICLE_MERGE_BASE.format(track);
        };
    }
}
