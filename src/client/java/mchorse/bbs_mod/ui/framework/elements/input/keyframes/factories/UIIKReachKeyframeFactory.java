package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.ik.IKReach;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

/** Edits what each chain of a model reaches for in another actor. */
public class UIIKReachKeyframeFactory extends UIChainKeyframeFactory<IKReach, IKReaches>
{
    private final UIButton actor;
    private final UIButton attachment;
    private final UITrackpad amount;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;
    private ActorLink shown = new ActorLink();

    public UIIKReachKeyframeFactory(Keyframe<IKReaches> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.actor = this.input(new UIButton(IKey.EMPTY, (button) -> this.pickActor()));
        this.actor.tooltip(UIKeys.FILM_REPLAY_LINK_REACH_TOOLTIP);
        this.attachment = this.input(new UIButton(IKey.EMPTY, (button) -> this.pickAttachment(this.shown.actor)));
        this.attachment.tooltip(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT);
        this.amount = this.input(new UITrackpad((value) -> this.edit((reach) -> reach.link.amount = value.floatValue())));
        this.amount.limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.offsetX = this.input(new UITrackpad((value) -> this.edit((reach) -> reach.link.offset.x = value.floatValue())));
        this.offsetX.textbox.setColor(Colors.RED);
        this.offsetY = this.input(new UITrackpad((value) -> this.edit((reach) -> reach.link.offset.y = value.floatValue())));
        this.offsetY.textbox.setColor(Colors.GREEN);
        this.offsetZ = this.input(new UITrackpad((value) -> this.edit((reach) -> reach.link.offset.z = value.floatValue())));
        this.offsetZ.textbox.setColor(Colors.BLUE);

        this.setup(
            this.actor.marginTop(UIConstants.SECTION_GAP),
            this.attachment,
            UI.label(UIKeys.FILM_REPLAY_LINK_AMOUNT),
            this.amount,
            UI.label(UIKeys.FILM_REPLAY_LINK_OFFSET),
            UI.row(this.offsetX, this.offsetY, this.offsetZ)
        );
    }

    private AnchorKeyframeEdit.Context getTarget()
    {
        for (UIElement element = this; element != null; element = element.getParent())
        {
            if (element instanceof UIFilmPanel panel)
            {
                return AnchorKeyframeEdit.context(this.keyframe, panel);
            }
        }

        return null;
    }

    private void pickActor()
    {
        AnchorKeyframeEdit.Context target = this.getTarget();

        if (target == null)
        {
            return;
        }

        UIAnchorKeyframeFactory.displayActors(this.getContext(), target.entities(), target.film().replays.getList(), this.shown.actor, target.owner(), true, (index) ->
        {
            this.step((reach) ->
            {
                reach.link.actor = index;
                reach.link.attachment = "";
            });
            this.update();

            if (index != ActorLink.NO_ACTOR)
            {
                this.pickAttachment(index);
            }
        });
    }

    private void pickAttachment(int index)
    {
        AnchorKeyframeEdit.Context target = this.getTarget();

        if (target != null && index != ActorLink.NO_ACTOR)
        {
            UIAnchorKeyframeFactory.displayAttachments(this.getContext(), target.entities(), index, this.shown.attachment, (path) ->
            {
                this.step((reach) -> reach.link.attachment = path);
                this.update();
            });
        }
    }

    @Override
    protected boolean hasChain(FormBone bone)
    {
        return bone.hasChain();
    }

    @Override
    protected IKReach configControl(String bone)
    {
        return new IKReach();
    }

    @Override
    protected void sync(IKReach control)
    {
        this.shown = control.link;
        this.amount.setValue(this.shown.amount);
        this.offsetX.setValue(this.shown.offset.x);
        this.offsetY.setValue(this.shown.offset.y);
        this.offsetZ.setValue(this.shown.offset.z);
    }

    @Override
    public void render(UIContext context)
    {
        AnchorKeyframeEdit.Context target = this.getTarget();
        List<Replay> replays = target == null ? List.of() : target.film().replays.getList();
        int index = this.shown.actor;

        this.actor.label = index == ActorLink.NO_ACTOR ? UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ACTOR
            : index >= 0 && index < replays.size() ? IKey.constant(index + " - " + replays.get(index).getName()) : UIKeys.FILM_REPLAY_LINK_INVALID;
        this.attachment.label = this.shown.attachment.isEmpty() ? UIKeys.ANCHOR_ROOT : IKey.constant(this.shown.attachment);
        this.attachment.setEnabled(target != null && index != ActorLink.NO_ACTOR);

        super.render(context);
    }
}
