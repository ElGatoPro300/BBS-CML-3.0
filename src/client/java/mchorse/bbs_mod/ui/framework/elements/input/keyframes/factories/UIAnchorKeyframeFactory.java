package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.PathFollowers;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.path.ReplayPathActions;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.bones.UIBonePickerContextMenu;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import org.joml.Matrix4f;

import io.netty.util.collection.IntObjectMap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Anchor inspector using the shared searchable picker and transactional destination edits. */
public class UIAnchorKeyframeFactory extends UIKeyframeFactory<Anchor>
{
    /** How often the target is checked again while nothing is edited, as its form can change, in UI ticks. */
    private static final int CHECK_INTERVAL = 10;

    private final UILabel actor;
    private final UIText problem;
    private final UIButton attachment;
    private final UIToggle translate;
    private final UIToggle scale;
    private final UIToggle keepWorld;
    private final UIToggle instant;
    private final UIButton snap;
    private final UIButton release;
    private final UIButton follow;
    private final UIButton path;
    private final Supplier<AnchorKeyframeEdit.Context> target;
    private Anchor checked;
    private long checkedTick;

    public static void displayActors(UIContext context, IntObjectMap<IEntity> entities, int value, Consumer<Integer> callback)
    {
        List<UIFilmPanel> panels = context.menu.main.getChildren(UIFilmPanel.class);
        UIFilmPanel panel = panels.isEmpty() ? null : panels.get(0);
        List<Replay> replays = panel == null || panel.getData() == null ? List.of() : panel.getData().replays.getList();
        displayActors(context, entities, replays, value, Anchor.NO_ATTACHMENT, true, callback);
    }

    private static void displayActors(UIContext context, IntObjectMap<IEntity> entities, List<Replay> replays,
        int value, int owner, boolean allowNone, Consumer<Integer> callback)
    {
        Map<String, Integer> choices = new LinkedHashMap<>();
        List<Integer> indices = new ArrayList<>(entities.keySet());
        indices.sort(Comparator.naturalOrder());
        String current = "";
        for (int index : indices)
        {
            IEntity entity = entities.get(index);
            if (entity == null)
            {
                continue;
            }
            Form form = entity.getForm();
            String name = index < replays.size() && index >= 0 ? replays.get(index).getName()
                : form == null ? "" : form.getFormIdOrName();
            String label = index + " - " + name;
            choices.put(label, index);
            if (index == value)
            {
                current = label;
            }
        }
        UIBonePickerContextMenu picker = new UIBonePickerContextMenu(id ->
            callback.accept(choices.getOrDefault(id, Anchor.NO_ATTACHMENT)));
        picker.list(choices.keySet()).disabled(id -> owner >= 0 && choices.getOrDefault(id, -1) == owner).set(current);
        if (allowNone)
        {
            picker.none();
        }
        context.setContextMenu(picker);
    }

    public static void displayAttachments(UIFilmPanel panel, int index, String value, Consumer<String> consumer)
    {
        if (panel == null)
        {
            return;
        }
        displayAttachments(panel.getContext(), panel.getController().getEntities(), index, value, consumer);
    }

    private static void displayAttachments(UIContext context, IntObjectMap<IEntity> entities, int index,
        String value, Consumer<String> consumer)
    {
        IEntity entity = entities.get(index);
        if (entity == null || entity.getForm() == null)
        {
            return;
        }
        Form form = entity.getForm();
        List<String> attachments = new ArrayList<>(FormUtilsClient.collectMatrices(form, entity, 0F).keySet());
        attachments.sort(String::compareToIgnoreCase);
        UIBonePickerContextMenu picker = new UIBonePickerContextMenu(consumer);
        picker.attachments(form, attachments).set(value);
        context.replaceContextMenu(picker);
    }

    public UIAnchorKeyframeFactory(Keyframe<Anchor> keyframe, UIKeyframes editor)
    {
        this(keyframe, editor, null);
    }

    public UIAnchorKeyframeFactory(Keyframe<Anchor> keyframe, UIKeyframes editor, Supplier<AnchorKeyframeEdit.Context> target)
    {
        super(keyframe, editor);
        this.target = target == null ? () -> AnchorKeyframeEdit.context(this.keyframe, this.getPanel()) : target;
        this.actor = new UILabel(IKey.EMPTY);
        this.actor.h(20);
        this.problem = new UIText().color(Colors.NEGATIVE, true);
        this.problem.setVisible(false);
        this.attachment = new UIButton(IKey.EMPTY, button -> this.displayAttachments());
        this.attachment.tooltip(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT);
        this.translate = new UIToggle(UIKeys.ANCHOR_POSITION_ONLY, button ->
        {
            Anchor next = this.keyframe.getValue().copy();
            next.translate = button.getValue();
            this.change(next);
        });
        this.scale = new UIToggle(UIKeys.ANCHOR_IGNORE_SCALE, button ->
        {
            Anchor next = this.keyframe.getValue().copy();
            next.scale = button.getValue();
            this.change(next);
        });
        this.keepWorld = new UIToggle(UIKeys.ANCHOR_KEEP_WORLD, editor == null || editor.anchorKeepWorld, button ->
        {
            if (this.editor != null)
            {
                this.editor.anchorKeepWorld = button.getValue();
            }
        });
        this.instant = new UIToggle(UIKeys.ANCHOR_INSTANT, button ->
        {
            Anchor next = this.keyframe.getValue().copy();
            next.instant = button.getValue();
            this.keyframe.setValue(next, true);
        });
        this.snap = new UIButton(UIKeys.ANCHOR_SNAP, button ->
        {
            if (!AnchorKeyframeEdit.change(this.keyframe, this.target.get(), this.keyframe.getValue().copy(), false))
            {
                this.getContext().notifyError(UIKeys.ANCHOR_INVALID);
            }
        });
        UIButton grab = new UIButton(UIKeys.ANCHOR_GRAB, button -> this.bind(false));
        UIButton transfer = new UIButton(UIKeys.ANCHOR_TRANSFER, button -> this.bind(true));
        this.release = new UIButton(UIKeys.ANCHOR_RELEASE, button ->
        {
            if (!AnchorKeyframeEdit.release(this.keyframe, this.target.get()))
            {
                this.getContext().notifyError(UIKeys.ANCHOR_INVALID);
            }
        });
        this.follow = new UIButton(UIKeys.ANCHOR_FOLLOW_TRACK, button ->
        {
            Anchor next = new Anchor();
            next.instant = true;
            if (!AnchorKeyframeEdit.change(this.keyframe, this.target.get(), next, false))
            {
                this.getContext().notifyError(UIKeys.ANCHOR_INVALID);
            }
        });
        this.path = new UIButton(UIKeys.ANCHOR_PATH_GO, button ->
        {
            Replay replay = this.getOwner(this.target.get());

            if (replay != null)
            {
                ReplayPathActions.go(replay, this.keyframe.getTick());
                this.updateTracks();
            }
        });
        this.path.tooltip(UIKeys.ANCHOR_PATH_GO_TOOLTIP);
        this.path.setVisible(false);
        this.scroll.add(this.actor, this.problem, this.attachment, this.path, grab, transfer, this.release, this.follow, this.keepWorld,
            this.instant, this.translate, this.scale, this.snap);
    }

    private void bind(boolean keepWorld)
    {
        AnchorKeyframeEdit.Context target = this.target.get();
        if (target == null)
        {
            this.getContext().notifyError(UIKeys.ANCHOR_INVALID);
            return;
        }
        displayActors(this.getContext(), target.entities(), target.film().replays.getList(),
            this.keyframe.getValue().replay, target.owner(), false, index ->
        {
            if (index == Anchor.NO_ATTACHMENT)
            {
                return;
            }
            displayAttachments(this.getContext(), target.entities(), index, "", attachment ->
            {
                Anchor next = new Anchor(index, attachment, false, false);
                next.instant = true;
                if (!AnchorKeyframeEdit.change(this.keyframe, target, next, keepWorld))
                {
                    this.getContext().notifyError(UIKeys.ANCHOR_INVALID);
                }
                else if (PathFollowers.getPath(target.film().replays.getList(), next) != null)
                {
                    this.updateTracks();
                }
            });
        });
    }

    private Replay getOwner(AnchorKeyframeEdit.Context target)
    {
        List<Replay> replays = target == null ? List.of() : target.film().replays.getList();

        return target != null && target.owner() >= 0 && target.owner() < replays.size() ? replays.get(target.owner()) : null;
    }

    /** The track of the progress is there only when a path is followed. */
    private void updateTracks()
    {
        UIFilmPanel panel = this.getPanel();

        if (panel != null)
        {
            panel.replayEditor.updateChannelsList();
        }
    }

    private void displayAttachments()
    {
        AnchorKeyframeEdit.Context target = this.target.get();
        if (target != null)
        {
            displayAttachments(this.getContext(), target.entities(), this.keyframe.getValue().replay,
                this.keyframe.getValue().attachment, this::setAttachment);
        }
    }

    private void setAttachment(String attachment)
    {
        Anchor next = this.keyframe.getValue().copy();
        next.attachment = attachment;
        this.change(next);
    }

    private void change(Anchor next)
    {
        if (!AnchorKeyframeEdit.change(this.keyframe, this.target.get(), next, this.keepWorld.getValue()))
        {
            this.getContext().notifyError(UIKeys.ANCHOR_INVALID);
        }
    }

    private void checkTarget(UIContext context, AnchorKeyframeEdit.Context target, Anchor value)
    {
        long tick = context.getTick();

        if (value.equals(this.checked) && Math.abs(tick - this.checkedTick) < CHECK_INTERVAL)
        {
            return;
        }

        this.checked = value.copy();
        this.checkedTick = tick;

        IKey problem = target == null || value.world || value.replay == Anchor.NO_ATTACHMENT ? null
            : AnchorTargetCheck.problem(target, value, this.keyframe.getTick());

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

    @Override
    public void render(UIContext context)
    {
        Anchor value = this.keyframe.getValue();
        AnchorKeyframeEdit.Context target = this.target.get();
        List<Replay> replays = target == null ? List.of() : target.film().replays.getList();
        boolean attached = !value.world && value.replay != Anchor.NO_ATTACHMENT;
        this.actor.label = value.world ? UIKeys.ANCHOR_WORLD_FIXED : value.replay == Anchor.NO_ATTACHMENT ? UIKeys.GENERAL_NONE
            : value.replay >= 0 && value.replay < replays.size()
                ? IKey.constant(value.replay + " - " + replays.get(value.replay).getName()) : UIKeys.ANCHOR_INVALID;
        this.checkTarget(context, target, value);
        this.attachment.label = value.attachment.isEmpty() ? UIKeys.ANCHOR_ROOT : IKey.constant(value.attachment);
        this.attachment.setEnabled(attached && target != null);
        boolean go = attached && this.getPanel() != null && PathFollowers.getPath(replays, value) != null && this.getOwner(target) != null
            && !ReplayPathActions.hasProgress(this.getOwner(target));

        if (go != this.path.isVisible())
        {
            this.path.setVisible(go);
            this.scroll.resize();
        }

        this.translate.setValue(value.translate);
        this.translate.setEnabled(attached);
        this.instant.setValue(value.instant);
        this.scale.setValue(value.scale);
        this.scale.setEnabled(!value.translate && attached);
        this.snap.setEnabled(attached);
        this.release.setEnabled(!value.world && target != null);
        this.follow.setEnabled((value.world || attached || !value.offset.equals(new Matrix4f())) && target != null);
        super.render(context);
    }
}
