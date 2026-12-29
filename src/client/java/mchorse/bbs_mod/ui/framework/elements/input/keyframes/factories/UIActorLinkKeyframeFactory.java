package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.LinkResolver;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import org.joml.Vector3f;

import java.util.List;
import java.util.function.Consumer;

/** Edits what an actor takes from another one: whom, how much, in which axes and with what difference. */
public class UIActorLinkKeyframeFactory extends UIKeyframeFactory<ActorLink>
{
    /** How often the target is checked again while nothing is edited, as its form can change, in UI ticks. */
    private static final int CHECK_INTERVAL = 10;

    private final UIButton actor;
    private final UIButton attachment;
    private final UIText problem;
    private final UITrackpad amount;
    private final UIToggle x;
    private final UIToggle y;
    private final UIToggle z;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;
    private final UIButton keep;
    private ActorLink checked;
    private long checkedTick;

    public UIActorLinkKeyframeFactory(Keyframe<ActorLink> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.actor = new UIButton(IKey.EMPTY, (button) -> this.pickActor());
        this.actor.tooltip(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ACTOR);
        this.attachment = new UIButton(IKey.EMPTY, (button) -> this.pickAttachment(this.keyframe.getValue().actor));
        this.attachment.tooltip(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT);
        this.problem = new UIText().color(Colors.NEGATIVE, true);
        this.problem.setVisible(false);
        this.amount = new UITrackpad((value) -> this.edit((link) -> link.amount = value.floatValue()));
        this.amount.limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.x = new UIToggle(UIKeys.GENERAL_X, (button) -> this.edit((link) -> link.x = button.getValue()));
        this.y = new UIToggle(UIKeys.GENERAL_Y, (button) -> this.edit((link) -> link.y = button.getValue()));
        this.z = new UIToggle(UIKeys.GENERAL_Z, (button) -> this.edit((link) -> link.z = button.getValue()));
        this.offsetX = this.createOffset(Colors.RED, (value) -> this.edit((link) -> link.offset.x = value.floatValue()));
        this.offsetY = this.createOffset(Colors.GREEN, (value) -> this.edit((link) -> link.offset.y = value.floatValue()));
        this.offsetZ = this.createOffset(Colors.BLUE, (value) -> this.edit((link) -> link.offset.z = value.floatValue()));
        this.keep = new UIButton(UIKeys.FILM_REPLAY_LINK_KEEP, (button) -> this.keep());
        this.keep.tooltip(UIKeys.FILM_REPLAY_LINK_KEEP_TOOLTIP);

        this.scroll.add(this.actor, this.attachment, this.problem);
        this.scroll.add(UI.label(UIKeys.FILM_REPLAY_LINK_AMOUNT), this.amount);
        this.scroll.add(UI.label(UIKeys.FILM_REPLAY_LINK_AXES), UI.row(this.x, this.y, this.z));
        this.scroll.add(UI.label(UIKeys.FILM_REPLAY_LINK_OFFSET), UI.row(this.offsetX, this.offsetY, this.offsetZ), this.keep);
        this.fill();
    }

    private UITrackpad createOffset(int color, Consumer<Double> callback)
    {
        UITrackpad trackpad = new UITrackpad(callback);
        ActorLinks.Kind kind = this.getKind();

        trackpad.textbox.setColor(color);

        return kind == ActorLinks.Kind.TURN || kind == ActorLinks.Kind.LOOK ? trackpad.degrees() : trackpad;
    }

    private ActorLinks.Kind getKind()
    {
        BaseValue channel = this.keyframe.getParent();

        return channel == null ? null : ActorLinks.Kind.of(channel.getId());
    }

    private void edit(Consumer<ActorLink> consumer)
    {
        ActorLink next = this.keyframe.getValue().copy();

        consumer.accept(next);
        this.keyframe.setValue(next, true);
    }

    /** An edit that is undone on its own, and not along with the ones before it. */
    private void step(Consumer<ActorLink> consumer)
    {
        BaseValue.edit(this.keyframe, IValueListener.FLAG_UNMERGEABLE, (keyframe) ->
        {
            ActorLink next = keyframe.getValue().copy();

            consumer.accept(next);
            keyframe.setValue(next);
        });
    }

    private AnchorKeyframeEdit.Context getTarget()
    {
        return AnchorKeyframeEdit.context(this.keyframe, this.getPanel());
    }

    private UIFilmPanel getPanel()
    {
        for (UIElement element = this; element != null; element = element.getParent())
        {
            if (element instanceof UIFilmPanel panel)
            {
                return panel;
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

        UIAnchorKeyframeFactory.displayActors(this.getContext(), target.entities(), target.film().replays.getList(), this.keyframe.getValue().actor, target.owner(), true, (index) ->
        {
            this.step((link) ->
            {
                link.actor = index;
                link.attachment = "";
            });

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
            UIAnchorKeyframeFactory.displayAttachments(this.getContext(), target.entities(), index, this.keyframe.getValue().attachment,
                (path) -> this.step((link) -> link.attachment = path));
        }
    }

    private void keep()
    {
        AnchorKeyframeEdit.Context target = this.getTarget();
        ActorLinks.Kind kind = this.getKind();
        Vector3f offset = null;

        if (target != null && kind != null)
        {
            AnchorResolver.Source source = target.sample(this.keyframe.getTick());
            AnchorResolver.Node node = source.node(target.owner());

            if (node != null && node.hold().links() != null)
            {
                ActorHold hold = new ActorHold(node.hold().anchor(), node.hold().progress(), node.hold().links().with(kind, this.keyframe.getValue()));

                offset = LinkResolver.keep(source, hold, node.matrix(), kind, target.owner());
            }
        }

        if (offset == null)
        {
            this.getContext().notifyError(UIKeys.FILM_REPLAY_LINK_INVALID);

            return;
        }

        Vector3f kept = offset;

        this.step((link) -> link.offset.set(kept));
        this.fill();
    }

    private void fill()
    {
        ActorLink value = this.keyframe.getValue();

        this.amount.setValue(value.amount);
        this.x.setValue(value.x);
        this.y.setValue(value.y);
        this.z.setValue(value.z);
        this.offsetX.setValue(value.offset.x);
        this.offsetY.setValue(value.offset.y);
        this.offsetZ.setValue(value.offset.z);
    }

    @Override
    public void update()
    {
        super.update();
        this.fill();
    }

    private void checkTarget(UIContext context, AnchorKeyframeEdit.Context target, ActorLink value)
    {
        long tick = context.getTick();

        if (value.equals(this.checked) && Math.abs(tick - this.checkedTick) < CHECK_INTERVAL)
        {
            return;
        }

        this.checked = value.copy();
        this.checkedTick = tick;

        IKey problem = target == null ? null : AnchorTargetCheck.problem(target, value, this.keyframe.getTick());

        if (problem == null ? !this.problem.isVisible() : this.problem.isVisible() && this.problem.getText() == problem)
        {
            return;
        }

        if (problem != null)
        {
            this.problem.text(problem);
        }

        this.problem.setVisible(problem != null);
        this.scroll.resize();
    }

    @Override
    public void render(UIContext context)
    {
        ActorLink value = this.keyframe.getValue();
        AnchorKeyframeEdit.Context target = this.getTarget();
        Film film = target == null ? null : target.film();
        List<Replay> replays = film == null ? List.of() : film.replays.getList();

        this.checkTarget(context, target, value);
        this.actor.label = value.actor == ActorLink.NO_ACTOR ? UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ACTOR
            : value.actor >= 0 && value.actor < replays.size() ? IKey.constant(value.actor + " - " + replays.get(value.actor).getName()) : UIKeys.FILM_REPLAY_LINK_INVALID;
        this.actor.setEnabled(target != null);
        this.attachment.label = value.attachment.isEmpty() ? UIKeys.ANCHOR_ROOT : IKey.constant(value.attachment);
        this.attachment.setEnabled(target != null && value.actor != ActorLink.NO_ACTOR);
        this.keep.setEnabled(target != null && value.actor != ActorLink.NO_ACTOR);

        super.render(context);
    }
}
