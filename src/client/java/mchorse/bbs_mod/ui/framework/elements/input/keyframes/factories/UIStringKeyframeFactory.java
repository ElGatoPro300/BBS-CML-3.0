package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.modifiers.types.constraint.PathChoice;
import mchorse.bbs_mod.modifiers.types.constraint.TargetChoice;
import mchorse.bbs_mod.modifiers.ui.limb.UIMemberSelector;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayPicker;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

public class UIStringKeyframeFactory extends UIKeyframeFactory<String>
{
    protected UITextbox string;
    private UIButton replay;
    private UIMemberSelector selector;
    private UIReplayPicker picker;

    private void chooseReplay(String uid)
    {
        this.setValue(uid);
        this.showReplay();
    }

    /** Shows the replay of the key in the picker; it cannot be the replay that holds the modifier. */
    private void showReplay()
    {
        UIFilmPanel panel = ReplayChoice.panelOf(this.picker.getContext());

        this.picker.set(panel == null ? null : panel.getData(), this.keyframe.getValue(), panel == null ? null : panel.replayEditor.getReplay());
    }
    private Form memberForm;

    /** The path typed: the key follows it, and so does the row chosen in the tree. */
    private void typeMember(String path)
    {
        this.setValue(path);
        this.selector.set(this.memberForm, path);
    }

    private void chooseMember(String path)
    {
        this.setValue(path);
        this.string.setText(path);
    }

    /** Shows the tree of the form of the replay an Array or a rope points to at this key (the key of the replay track, or the stored one). */
    private void showMember()
    {
        this.memberForm = this.findForm(this.selector.getContext());
        this.selector.set(this.memberForm, this.keyframe.getValue());
    }

    /** Whether the constraint of a track has to have a path as its target. */
    private static boolean needsPath(Keyframe<String> keyframe, UIKeyframes editor)
    {
        UIFilmPanel panel = editor.getParent(UIFilmPanel.class);
        ConstraintModifier constraint = panel == null || !(keyframe.getParent() instanceof KeyframeChannel<?> channel)
            ? null
            : TargetChoice.findConstraint(panel.replayEditor.getReplay(), channel.getId().split("/")[1]);

        return constraint == null || constraint.needsPath();
    }

    private void showTarget(UIContext context)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(context);
        boolean own = this.findReplay(panel).isEmpty();

        this.selector.set(own ? ConstraintMember.getRoot(this.findOwner(panel)) : this.findForm(context), this.findTarget(context).member());
    }

    private void chooseTarget(String path)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());
        Form owner = this.findOwner(panel);

        this.setValue(path.isEmpty() || owner == null || !this.findReplay(panel).isEmpty() ? path : TargetChoice.keep(owner, path));
    }

    /** The target of the constraint of the track at this key. */
    private TargetChoice findTarget(UIContext context)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(context);

        return TargetChoice.of(panel == null ? null : panel.getData(), this.findOwner(panel), this.findReplay(panel), this.keyframe.getValue());
    }

    /** The form whose stack has the constraint of the track. */
    private Form findOwner(UIFilmPanel panel)
    {
        Replay carrier = panel == null ? null : panel.replayEditor.getReplay();

        return carrier == null || !(this.keyframe.getParent() instanceof KeyframeChannel<?> channel)
            ? null
            : TargetChoice.findOwner(carrier.form.get(), channel.getId().split("/")[1]);
    }

    /** Without a replay the paths are the ones of the same form. */
    private void choosePath(UIContext context)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(context);
        Form owner = this.findOwner(panel);
        boolean own = this.findReplay(panel).isEmpty();

        if (owner != null)
        {
            PathChoice.open(
                context, own ? ConstraintMember.getRoot(owner) : this.findForm(context), this.findTarget(context).member(), false,
                (path) -> this.setValue(own ? TargetChoice.keep(owner, path) : path)
            );
        }
    }

    /** The form of the replay that the modifier of the track points to at this key, or {@code null}. */
    private Form findForm(UIContext context)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(context);
        Replay target = panel == null ? null : ReplayChoice.find(panel.getData(), this.findReplay(panel));

        return target == null ? null : target.form.get();
    }

    /** The uid of the replay that the modifier of the track points to at this key, or an empty text. */
    private String findReplay(UIFilmPanel panel)
    {
        if (panel != null && this.keyframe.getParent() instanceof KeyframeChannel<?> channel)
        {
            Replay carrier = panel.replayEditor.getReplay();
            String id = channel.getId();
            String[] segments = id.split("/");
            String stored = "";
            String replayParam = id.substring(id.lastIndexOf('/') + 1).replace("_member", "_replay");

            if (carrier != null && carrier.form.get() != null && segments.length > 1)
            {
                /* A constraint can be in the list of a body part too */
                ConstraintModifier constraint = TargetChoice.findConstraint(carrier, segments[1]);

                if (constraint != null)
                {
                    stored = constraint.targetReplay.get();
                }

                for (Modifier modifier : ModifierEvaluationOrder.merge(carrier.form.get().modifiers, carrier.contextModifiers))
                {
                    /* The stored replay of the modifier that owns the track, read by the id of its parameter */
                    if (modifier.instanceId.get().equals(segments[1]) && modifier.get(replayParam) instanceof ValueString value)
                    {
                        stored = value.get();
                    }
                }
            }

            return channel.getParent() instanceof ModifierKeyframeMaps maps
                ? ModifierKeyframeResolver.resolveString(
                    ModifierKeyframeContext.FILM_REPLAY, maps, id.substring(0, id.lastIndexOf('/')) + "/" + replayParam, this.keyframe.getTick(), stored
                )
                : stored;
        }

        return "";
    }

    private static boolean isTrack(Keyframe<String> keyframe, String param)
    {
        return keyframe.getParent() instanceof KeyframeChannel<?> channel && channel.getId().endsWith("/" + param);
    }

    public UIStringKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        /* The track of the replay a colour mask follows, or a transition starts from, holds a uid: it is chosen from the replays of the film, not typed */
        if (keyframe.getParent() instanceof KeyframeChannel<?> channel && (channel.getId().endsWith("/" + ColorMaskModifier.REPLAY) || channel.getId().endsWith("/origin_replay")))
        {
            this.replay = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NONE, (b) ->
                ReplayChoice.open(b.getContext(), ReplayChoice.filmOf(b.getContext()), (uid) ->
                {
                    this.setValue(uid);
                    b.label = ReplayChoice.label(ReplayChoice.filmOf(b.getContext()), uid);
                }));

            this.scroll.add(this.replay);

            return;
        }

        /* The track of the replay an Array takes as its offset object holds a uid too: the same picker as the panel, so a uid cannot be mistyped.
         * The editor is not in the tree yet while this is built, so the film is found the first time the picker is drawn. */
        if (keyframe.getParent() instanceof KeyframeChannel<?> channel && (channel.getId().endsWith("/object_replay") || channel.getId().endsWith("/destination_replay") || isTrack(keyframe, ConstraintModifier.TARGET_REPLAY)))
        {
            this.picker = new UIReplayPicker(this::chooseReplay, this.scroll::resize)
            {
                private boolean ready;

                @Override
                public void render(UIContext context)
                {
                    if (!this.ready)
                    {
                        this.ready = true;
                        UIStringKeyframeFactory.this.showReplay();
                    }

                    super.render(context);
                }
            };

            if (isTrack(keyframe, ConstraintModifier.TARGET_REPLAY) && needsPath(keyframe, editor))
            {
                this.picker.filter(PathChoice::hasPath);
            }

            this.scroll.add(this.picker);

            return;
        }

        /* Which path of that replay, when it has several */
        if (isTrack(keyframe, ConstraintModifier.TARGET_MEMBER) && needsPath(keyframe, editor))
        {
            this.scroll.add(new UIButton(UIKeys.FORMS_PATH_TITLE, (b) -> this.choosePath(b.getContext()))
            {
                @Override
                public void render(UIContext context)
                {
                    TargetChoice target = UIStringKeyframeFactory.this.findTarget(context);

                    this.label = PathChoice.getLabel(target.form(), target.member());

                    super.render(context);
                }
            });

            return;
        }

        /* Any part of the target, which can be one of the same form */
        if (isTrack(keyframe, ConstraintModifier.TARGET_MEMBER))
        {
            this.selector = new UIMemberSelector(UIKeys.FORMS_EDITORS_CONSTRAINTS_TARGET_MEMBER, this::chooseTarget)
            {
                @Override
                public void render(UIContext context)
                {
                    UIStringKeyframeFactory.this.showTarget(context);

                    super.render(context);
                }
            };

            this.scroll.add(this.selector);

            return;
        }

        /* The track of the limb an Array takes as its offset object: the tree of forms and bones of the replay it points to, as in the panel,
         * and under it the path as text, which keeps telling which limb was chosen when the form it belongs to is not the one shown */
        if (keyframe.getParent() instanceof KeyframeChannel<?> channel && (channel.getId().endsWith("/object_member") || channel.getId().endsWith("/destination_member")))
        {
            this.selector = new UIMemberSelector(UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MEMBER, this::chooseMember)
            {
                private boolean ready;

                @Override
                public void render(UIContext context)
                {
                    if (!this.ready)
                    {
                        this.ready = true;
                        UIStringKeyframeFactory.this.showMember();
                    }

                    super.render(context);
                }
            };

            this.scroll.add(this.selector);
        }

        this.string = new UITextbox(1000, this.selector == null ? this::setValue : this::typeMember);
        this.string.setText(keyframe.getValue());

        this.scroll.add(this.string);
    }
}
