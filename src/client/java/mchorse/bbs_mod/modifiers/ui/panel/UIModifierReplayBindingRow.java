package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskGroup;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.ui.ModifierReplayBindingLabels;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierFormPropertyCandidates;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipIdentity;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * One foldable Replay binding as {@link UISection}: header actions + numeric/pose body.
 */
public class UIModifierReplayBindingRow extends UISection
{
    private static final int BONE_ROWS = 6;
    private static final int AXIS_TOGGLE_WIDTH = 30;
    private static final int GROUP_LABEL_MIN = 40;
    private static final int ACTION_W = UIConstants.CONTROL_HEIGHT;
    private static final int ACTIONS_W = ACTION_W * 3 + 4;

    private final ModifierReplayBinding binding;
    private final Form form;
    private final Supplier<Clips> cameraClips;
    private final String instanceId;
    private final ModifierAnimatableSink sink;
    private final Runnable markUndo;
    private final Runnable onRemove;
    private final Runnable onMoveUp;
    private final Runnable onMoveDown;

    private final UIIcon moveUp;
    private final UIIcon moveDown;
    private final UIIcon remove;
    private final UIIcon relink;
    private boolean orphan;
    private boolean suppressBoneSync;
    private boolean suppressWeightSync;
    /**
     * Expanded weight-track inspector: show the 0…1 weight row inside this
     * section even when the bank is expanded (compact chrome is normally hidden).
     */
    private boolean forceWeightChrome;
    /** Relative param {@code replay/&lt;id&gt;/channels|mask|bones/…} for the focused track. */
    private String focusedWeightParam = "";

    public UIModifierReplayBindingRow(
        ModifierReplayBinding binding,
        Form form,
        String instanceId,
        ModifierAnimatableSink sink,
        Runnable markUndo,
        Runnable onRemove,
        Runnable onMoveUp,
        Runnable onMoveDown
    )
    {
        this(binding, form, null, instanceId, sink, markUndo, onRemove, onMoveUp, onMoveDown);
    }

    public UIModifierReplayBindingRow(
        ModifierReplayBinding binding,
        Form form,
        Supplier<Clips> cameraClips,
        String instanceId,
        ModifierAnimatableSink sink,
        Runnable markUndo,
        Runnable onRemove,
        Runnable onMoveUp,
        Runnable onMoveDown
    )
    {
        super(IKey.EMPTY);

        this.binding = binding;
        this.form = form;
        this.cameraClips = cameraClips;
        this.instanceId = instanceId == null ? "" : instanceId;
        this.sink = sink;
        this.markUndo = markUndo;
        this.onRemove = onRemove;
        this.onMoveUp = onMoveUp;
        this.onMoveDown = onMoveDown;

        this.moveUp = new UIIcon(Icons.MOVE_UP, (b) ->
        {
            if (this.onMoveUp != null)
            {
                this.onMoveUp.run();
            }
        });
        this.moveDown = new UIIcon(Icons.MOVE_DOWN, (b) ->
        {
            if (this.onMoveDown != null)
            {
                this.onMoveDown.run();
            }
        });
        this.remove = new UIIcon(Icons.REMOVE, (b) ->
        {
            if (this.onRemove != null)
            {
                this.onRemove.run();
            }
        });
        this.relink = new UIIcon(Icons.REFRESH, (b) -> this.chooseAgain());
        this.relink.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RELINK_BINDING);
        this.relink.wh(ACTION_W, ACTION_W);
        this.moveUp.wh(ACTION_W, ACTION_W);
        this.moveDown.wh(ACTION_W, ACTION_W);
        this.remove.wh(ACTION_W, ACTION_W);
        this.remove.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_REMOVE);

        this.title.relative(this).x(2).y(2).w(1F, -4 - ACTIONS_W - ACTION_W - 2).h(16);
        this.relink.relative(this).x(1F, -ACTIONS_W - ACTION_W - 2).y(2);
        this.moveUp.relative(this).x(1F, -ACTIONS_W).y(2);
        this.moveDown.relative(this).x(1F, -ACTIONS_W + ACTION_W + 2).y(2);
        this.remove.relative(this).x(1F, -ACTION_W - 2).y(2);
        this.add(this.relink, this.moveUp, this.moveDown, this.remove);

        String bindingId = this.binding.bindingId.get();

        this.stateId("modifier.replay.binding." + (bindingId == null || bindingId.isEmpty()
            ? Integer.toHexString(System.identityHashCode(this.binding))
            : bindingId));
        this.onToggle((expanded) -> this.resizeClipPanels());
        this.refreshTitle();
        this.rebuildBody();
    }

    public void setMoveEnabled(boolean up, boolean down)
    {
        this.moveUp.setEnabled(up);
        this.moveDown.setEnabled(down);
    }

    /**
     * Hide ↑↓ / delete (display/edit only). Retained for a possible future
     * weight-track inspector; package chrome owns structural actions today.
     */
    public void setStructuralActionsVisible(boolean visible)
    {
        this.moveUp.setVisible(visible);
        this.moveDown.setVisible(visible);
        this.remove.setVisible(visible);
        this.title.relative(this).x(2).y(2).w(1F, visible ? -4 - ACTIONS_W : -4).h(16);
        this.resize();
    }

    /**
     * Mount an in-section 0…1 weight for {@code relativeParam} even in the
     * expanded bank. Retained for possible future reuse; binding weight dope
     * keys currently use factory-only chrome instead.
     */
    public void setFocusedCompanionWeight(String relativeParam)
    {
        this.forceWeightChrome = relativeParam != null && !relativeParam.isEmpty();
        this.focusedWeightParam = this.forceWeightChrome ? relativeParam : "";
        this.rebuildBody();
    }

    private void refreshTitle()
    {
        String path = this.binding.targetPath.get();
        String family = this.binding.timelineFamily.get();

        this.orphan = this.isOrphan(path);

        if (this.binding.isClipNumericTrack())
        {
            this.title.label = this.clipBindingTitle(path);
            this.title.tooltip(
                this.orphan
                    ? UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CLIP_ORPHAN
                    : IKey.EMPTY
            );

            return;
        }

        IKey label = path == null || path.isEmpty()
            ? UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_MISSING
            : IKey.constant(path);

        if (family != null && !family.isEmpty())
        {
            this.title.label = UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_FAMILY.format(label, IKey.constant(family));
        }
        else
        {
            this.title.label = label;
        }

        this.title.tooltip(this.orphan ? UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND : IKey.EMPTY);
        this.relink.setVisible(this.orphan && this.isRelinkable());
    }

    /** Only property bindings can be re-linked (pose and clip bindings do not orphan this way). */
    private boolean isRelinkable()
    {
        ModifierReplayBindingKind kind = this.binding.getKind();

        return this.form != null
            && (kind == ModifierReplayBindingKind.FORM_VALUE || kind == ModifierReplayBindingKind.NUMERIC_TRACK);
    }

    /**
     * Lists the properties with the same name as the missing one (any body part)
     * and rebinds to the chosen one; a differently named property is not offered.
     */
    private void chooseAgain()
    {
        UIContext context = this.getContext();
        String old = this.binding.targetPath.get();

        if (context == null || old == null || old.isEmpty() || this.form == null)
        {
            return;
        }

        String leaf = old.substring(old.lastIndexOf('/') + 1);
        List<String> paths = new ArrayList<>();

        for (String path : ModifierFormPropertyCandidates.collect(this.form))
        {
            if (path.substring(path.lastIndexOf('/') + 1).equals(leaf))
            {
                paths.add(path);
            }
        }

        if (paths.isEmpty())
        {
            context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK_EMPTY);

            return;
        }

        UIListOverlayPanel panel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK_TITLE, (picked) ->
        {
            if (this.markUndo != null)
            {
                this.markUndo.run();
            }

            this.binding.targetPath.set(FormPropertyPaths.toStable(this.form, picked));
            this.refreshTitle();
            this.rebuildBody();
        });

        panel.addValues(paths);
        UIOverlay.addOverlay(context, panel, 240, 0.5F);
    }

    private IKey clipBindingTitle(String path)
    {
        Clip clip = this.resolveClip();
        IKey track = path == null || path.isEmpty()
            ? UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_MISSING
            : IKey.constant(path);

        if (clip == null)
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CLIP.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CLIP_MISSING, track
            );
        }

        String name = clip.title.get();

        if (name == null || name.isEmpty())
        {
            name = clip.getClass().getSimpleName();
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CLIP.format(IKey.constant(name), track);
    }

    private boolean isOrphan(String path)
    {
        if (path == null || path.isEmpty())
        {
            return true;
        }

        ModifierReplayBindingKind kind = this.binding.getKind();

        if (kind == ModifierReplayBindingKind.CLIP_NUMERIC_TRACK)
        {
            Clip clip = this.resolveClip();

            return clip == null || !ModifierClipBindingEligibility.hasTrack(clip, path);
        }

        /* Pose tracks bind by sheet id / bones — not form Values. */
        if (kind == ModifierReplayBindingKind.POSE_TRACK)
        {
            return false;
        }

        /*
         * Film dope channels (x, bodyYaw, headYaw, …) are NUMERIC_TRACK with
         * family player/actions/model — they are not FormUtils paths. Only
         * FORM_VALUE (Properties picker) and props-family numeric paths that
         * point at a form Value can be true orphans when the Value is gone.
         */
        if (kind == ModifierReplayBindingKind.NUMERIC_TRACK)
        {
            String family = this.binding.timelineFamily.get();

            if (!"props".equals(family) && !"properties".equals(family))
            {
                return false;
            }
        }

        return this.resolveProperty() == null;
    }

    private Clip resolveClip()
    {
        if (this.cameraClips == null)
        {
            return null;
        }

        Clips clips = this.cameraClips.get();

        return ClipIdentity.find(clips, this.binding.clipId.get());
    }

    private BaseValueBasic resolveProperty()
    {
        if (this.form == null)
        {
            return null;
        }

        String path = this.binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return null;
        }

        return FormPropertyPaths.getProperty(this.form, path);
    }

    private void rebuildBody()
    {
        this.fields.removeAll();

        if (this.binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
        {
            this.mountPoseBody();
            this.mountFocusedPoseCompanionWeight();
        }
        else
        {
            this.mountNumericBody();
        }

        this.h(this.getTargetHeight());
        this.resizeClipPanels();
    }

    private void mountNumericBody()
    {
        this.mountBindingPhaseRow();
        this.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNELS));

        List<String> options = this.numericChannelOptions();
        Set<String> selected = new HashSet<>(this.binding.channels.get());

        for (String channelId : options)
        {
            boolean on = selected.contains(channelId) || selected.contains(KeyframeOverlayChannels.SCALAR);
            String id = channelId;
            UIToggle toggle = new UIToggle(
                ModifierReplayBindingLabels.channelDisplayLabel(channelId, options),
                on,
                (b) -> this.writeChannel(id, b.getValue(), options)
            );

            toggle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_TOGGLE_TOOLTIP, Direction.BOTTOM);
            this.fields.add(toggle);
        }

        this.mountCompactChannelWeight(options, selected);
    }

    /**
     * Always-visible binding Phase (not gated by companion-tracks setting).
     */
    private void mountBindingPhaseRow()
    {
        if (this.sink == null)
        {
            return;
        }

        String param = ModifierKeyframePaths.phaseBindingParam(this.binding.bindingId.get());

        if (param.isEmpty())
        {
            return;
        }

        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.sink != null)
            {
                this.sink.writeFloat(param, v.floatValue());
            }
        });

        trackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE_TOOLTIP, Direction.BOTTOM);
        this.wireSinkTrackpad(trackpad, param);
        trackpad.setValue(this.sink.readFloat(param, 0F));
        this.fields.add(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE, trackpad));
    }

    private void mountCompactChannelWeight(List<String> options, Set<String> selected)
    {
        if (!this.shouldOfferCompactWeight() || options.isEmpty())
        {
            return;
        }

        /* Always show compact / focused weight — do not hide when channel toggles
         * are off (toggle only gates overlay apply; weight chrome stays editable). */
        String primary = this.resolveWeightChannel(options, selected);
        String param = ModifierKeyframePaths.replayChannelParam(this.binding.bindingId.get(), primary);

        this.mountWeightTrackpad(param, this.weightSubjectForChannel(primary));
    }

    /**
     * Pose bone / mask weight when the side panel was opened from that companion track.
     */
    private void mountFocusedPoseCompanionWeight()
    {
        if (!this.forceWeightChrome || this.focusedWeightParam.isEmpty() || this.sink == null)
        {
            return;
        }

        if (!this.focusedWeightParam.contains("/bones/")
            && !this.focusedWeightParam.contains("/mask/"))
        {
            return;
        }

        int slash = this.focusedWeightParam.lastIndexOf('/');
        String leafId = slash == -1
            ? this.focusedWeightParam
            : this.focusedWeightParam.substring(slash + 1);

        this.mountWeightTrackpad(this.focusedWeightParam, IKey.constant(leafId));
    }

    private void mountWeightTrackpad(String param, IKey subject)
    {
        if (this.sink == null || param == null || param.isEmpty())
        {
            return;
        }

        float weight = this.sink.readFloat(param, 1F);
        UITrackpad trackpad = new UITrackpad((v) -> this.writeCompactWeight(param, v.floatValue()));

        trackpad.limit(0D, 1D);
        this.wireSinkTrackpad(trackpad, param);
        this.suppressWeightSync = true;

        try
        {
            trackpad.setValue(weight);
        }
        finally
        {
            this.suppressWeightSync = false;
        }

        this.fields.add(UI.labelRow(
            UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(
                subject,
                UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_WEIGHT
            ),
            trackpad
        ));
    }

    private IKey weightSubjectForChannel(String primary)
    {
        if (KeyframeOverlayChannels.SCALAR.equals(primary))
        {
            String path = this.binding.targetPath.get();

            if (path == null || path.isEmpty())
            {
                return IKey.EMPTY;
            }

            int slash = path.lastIndexOf('/');

            return IKey.constant(slash == -1 ? path : path.substring(slash + 1));
        }

        return IKey.constant(primary == null ? "" : primary);
    }

    /**
     * Channel id for the weight companion. Focused track leaf wins; else prefers
     * an enabled channel, then {@code *} / first option.
     */
    private String resolveWeightChannel(List<String> options, Set<String> selected)
    {
        if (this.forceWeightChrome && this.focusedWeightParam.contains("/channels/"))
        {
            int slash = this.focusedWeightParam.lastIndexOf('/');

            if (slash != -1 && slash + 1 < this.focusedWeightParam.length())
            {
                return this.focusedWeightParam.substring(slash + 1);
            }
        }

        return resolveCompactWeightChannel(options, selected);
    }

    private static String resolveCompactWeightChannel(List<String> options, Set<String> selected)
    {
        if (selected != null && selected.contains(KeyframeOverlayChannels.SCALAR))
        {
            return KeyframeOverlayChannels.SCALAR;
        }

        if (selected != null && options != null)
        {
            for (String option : options)
            {
                if (option != null && selected.contains(option))
                {
                    return option;
                }
            }
        }

        if (options != null && !options.isEmpty())
        {
            if (options.contains(KeyframeOverlayChannels.SCALAR))
            {
                return KeyframeOverlayChannels.SCALAR;
            }

            String first = options.get(0);

            if (first != null && !first.isEmpty())
            {
                return first;
            }
        }

        return KeyframeOverlayChannels.SCALAR;
    }

    private boolean shouldOfferCompactWeight()
    {
        if (this.sink == null)
        {
            return false;
        }

        /* Weight-track side panel (expanded bank): force the in-section slider. */
        if (this.forceWeightChrome && this.focusedWeightParam.contains("/channels/"))
        {
            return true;
        }

        if (BBSSettings.modifiersShowCompanionTracks == null
            || !BBSSettings.modifiersShowCompanionTracks.get())
        {
            return false;
        }

        if (this.sink.getMaps() == null || this.instanceId.isEmpty())
        {
            return false;
        }

        /* Folded package: in-section weight chrome; unfolded uses companion tracks. */
        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(this.instanceId), true
        );
    }

    private List<String> numericChannelOptions()
    {
        LinkedHashSet<String> options = new LinkedHashSet<>();
        BaseValueBasic property = this.resolveProperty();
        IOverlayChannelProvider provider = property == null
            ? null
            : KeyframeFactories.resolveOverlayProvider(property);
        Object runtime = property == null ? null : property.get();

        if (provider != null)
        {
            options.addAll(provider.listOverlayChannels(runtime));
        }

        for (String channel : this.binding.channels.get())
        {
            if (channel != null && !channel.isEmpty())
            {
                options.add(channel);
            }
        }

        if (options.isEmpty())
        {
            options.add(KeyframeOverlayChannels.SCALAR);
        }

        return new ArrayList<>(options);
    }

    private void writeChannel(String channelId, boolean on, List<String> options)
    {
        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> next = new HashSet<>(this.binding.channels.get());

        if (KeyframeOverlayChannels.SCALAR.equals(channelId)
            || options.size() == 1 && options.contains(KeyframeOverlayChannels.SCALAR))
        {
            next.clear();

            if (on)
            {
                next.add(KeyframeOverlayChannels.SCALAR);
            }
        }
        else
        {
            next.remove(KeyframeOverlayChannels.SCALAR);

            if (on)
            {
                next.add(channelId);
            }
            else
            {
                next.remove(channelId);
            }
        }

        this.binding.channels.set(next);
        this.syncKeyedChannel(channelId, on, options);
    }

    private void syncKeyedChannel(String channelId, boolean on, List<String> options)
    {
        if (this.sink == null)
        {
            return;
        }

        String id = KeyframeOverlayChannels.SCALAR.equals(channelId)
            || options.size() == 1 && options.contains(KeyframeOverlayChannels.SCALAR)
            ? KeyframeOverlayChannels.SCALAR
            : channelId;
        String param = ModifierKeyframePaths.replayChannelParam(this.binding.bindingId.get(), id);

        if (param.isEmpty())
        {
            return;
        }

        if (on)
        {
            this.sink.writeFloat(param, 1F);
        }
        else
        {
            this.sink.clearFloatChannel(param);
        }
    }

    private void writeCompactWeight(String param, float value)
    {
        if (this.suppressWeightSync || this.sink == null || param == null || param.isEmpty())
        {
            return;
        }

        this.sink.writeFloat(param, value);
    }

    private void wireSinkTrackpad(UITrackpad trackpad, String param)
    {
        trackpad.expression(
            () -> this.sink != null && this.sink.supportsExpressions() ? this.sink.readExpression(param) : null,
            (text) ->
            {
                if (this.sink != null)
                {
                    this.sink.writeExpression(param, text);
                }
            }
        );
        trackpad.expressionIssue(() -> this.sink != null && !this.sink.unknownVariables(this.sink.readExpression(param)).isEmpty());

        trackpad.getEvents().register(UITrackpadDragStartEvent.class, (e) ->
        {
            if (this.sink != null)
            {
                this.sink.beginEdit();
            }
        });
        trackpad.getEvents().register(UITrackpadDragEndEvent.class, (e) ->
        {
            if (this.sink != null)
            {
                this.sink.endEdit();
            }
        });
    }

    private void mountPoseBody()
    {
        this.mountBindingPhaseRow();
        this.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_MASKS));
        this.mountPoseMaskToggles();
        this.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_BONES));

        UIBoneTreeList bones = new UIBoneTreeList((selected) -> this.writeBones(selected));

        bones.checks();
        bones.background();
        bones.h(UIStringList.DEFAULT_HEIGHT * BONE_ROWS);
        this.fillPoseBones(bones);
        this.fields.add(bones);
        this.mountPoseBonePhaseRows(bones);
    }

    /**
     * Per-bone Phase for selected pose bones (always visible with sink; not companion-gated).
     */
    private void mountPoseBonePhaseRows(UIBoneTreeList bones)
    {
        if (this.sink == null || bones == null)
        {
            return;
        }

        String bindingId = this.binding.bindingId.get();
        Set<String> selected = this.binding.bones.get();

        if (selected == null || selected.isEmpty())
        {
            return;
        }

        List<String> sorted = new ArrayList<>(selected);

        sorted.sort(String::compareTo);

        for (String bone : sorted)
        {
            if (bone == null || bone.isEmpty())
            {
                continue;
            }

            String param = ModifierKeyframePaths.phaseBindingBoneParam(bindingId, bone);

            if (param.isEmpty())
            {
                continue;
            }

            UITrackpad trackpad = new UITrackpad((v) ->
            {
                if (this.sink != null)
                {
                    this.sink.writeFloat(param, v.floatValue());
                }
            });

            trackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE_TOOLTIP, Direction.BOTTOM);
            this.wireSinkTrackpad(trackpad, param);
            trackpad.setValue(this.sink.readFloat(param, 0F));
            this.fields.add(UI.labelRow(
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_PHASE,
                    IKey.constant(bone)
                ),
                trackpad
            ));
        }
    }

    /**
     * Same T/R/S/P grouped chrome as Form/Limb {@link UIModifierComponentMaskSection}.
     * Channel ids come from {@link KeyframeFactories#POSE} overlay contract.
     */
    private void mountPoseMaskToggles()
    {
        Set<String> selected = this.binding.channels.get();
        LinkedHashSet<String> options = new LinkedHashSet<>(
            KeyframeFactories.POSE.listOverlayChannels(null)
        );

        for (String id : selected)
        {
            if (id != null && !id.isEmpty())
            {
                options.add(id);
            }
        }

        for (ModifierComponentMaskGroup group : ModifierComponentMaskLayout.fromOptions(options))
        {
            this.addPoseMaskGroupRow(group, selected);
        }
    }

    private void addPoseMaskGroupRow(ModifierComponentMaskGroup group, Set<String> selected)
    {
        if (group.componentIds.isEmpty())
        {
            return;
        }

        UIIcon icon = new UIIcon(this.iconForMaskGroup(group.groupId), null);

        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.setEnabled(false);
        icon.disabledColor = Colors.WHITE;
        icon.hoverColor = Colors.WHITE;

        UILabel label = UI.label(this.labelForMaskGroup(group.groupId), UIConstants.CONTROL_HEIGHT)
            .labelAnchor(0F, 0.5F);

        label.minW(GROUP_LABEL_MIN);

        List<UIElement> cells = new ArrayList<>();

        cells.add(icon);
        cells.add(label);

        for (String componentId : group.componentIds)
        {
            ModifierTransformComponent known = ModifierTransformComponent.fromId(componentId);
            IKey axisLabel = known == null ? IKey.constant(componentId) : this.axisLabel(known.axis);
            int color = known == null ? Colors.WHITE : this.axisColor(known.axis);
            boolean on = selected.contains(componentId);
            String id = componentId;
            UIToggle toggle = new UIToggle(axisLabel, on, (b) -> this.writePoseMask(id, b.getValue()));

            toggle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_TOGGLE_TOOLTIP, Direction.BOTTOM);
            toggle.color(color, true);
            toggle.w(AXIS_TOGGLE_WIDTH);
            toggle.h(UIConstants.CONTROL_HEIGHT);
            cells.add(toggle);
        }

        UIElement row = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, cells.toArray(new UIElement[0]));

        row.row(2).preferred(1);
        this.fields.add(row);
    }

    private Icon iconForMaskGroup(String groupId)
    {
        if (ModifierTransformComponent.GROUP_TRANSLATE.equals(groupId))
        {
            return Icons.ALL_DIRECTIONS;
        }

        if (ModifierTransformComponent.GROUP_ROTATE.equals(groupId))
        {
            return Icons.REFRESH;
        }

        if (ModifierTransformComponent.GROUP_SCALE.equals(groupId))
        {
            return Icons.SCALE;
        }

        if (ModifierTransformComponent.GROUP_PIVOT.equals(groupId))
        {
            return Icons.SPHERE;
        }

        return Icons.GEAR;
    }

    private IKey labelForMaskGroup(String groupId)
    {
        if (ModifierTransformComponent.GROUP_TRANSLATE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_TRANSLATE;
        }

        if (ModifierTransformComponent.GROUP_ROTATE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_ROTATE;
        }

        if (ModifierTransformComponent.GROUP_SCALE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_SCALE;
        }

        if (ModifierTransformComponent.GROUP_PIVOT.equals(groupId))
        {
            return UIKeys.TRANSFORMS_PIVOT;
        }

        return IKey.constant(groupId);
    }

    private IKey axisLabel(Axis axis)
    {
        switch (axis)
        {
            case X:
                return UIKeys.GENERAL_X;
            case Y:
                return UIKeys.GENERAL_Y;
            default:
                return UIKeys.GENERAL_Z;
        }
    }

    private int axisColor(Axis axis)
    {
        switch (axis)
        {
            case X:
                return Colors.RED;
            case Y:
                return Colors.GREEN;
            default:
                return Colors.BLUE;
        }
    }

    private void writePoseMask(String componentId, boolean on)
    {
        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> next = new HashSet<>(this.binding.channels.get());

        if (on)
        {
            next.add(componentId);
        }
        else
        {
            next.remove(componentId);
        }

        this.binding.channels.set(next);

        if (this.sink != null)
        {
            String param = ModifierKeyframePaths.replayMaskParam(
                this.binding.bindingId.get(), componentId
            );

            if (!param.isEmpty())
            {
                if (on)
                {
                    this.sink.writeFloat(param, 1F);
                }
                else
                {
                    this.sink.clearFloatChannel(param);
                }
            }
        }
    }

    private void fillPoseBones(UIBoneTreeList list)
    {
        this.suppressBoneSync = true;

        try
        {
            Set<String> selected = this.binding.bones.get();
            Set<String> known = new HashSet<>();

            if (this.form instanceof ModelForm modelForm)
            {
                ModelInstance model = ModelFormRenderer.getModel(modelForm);

                if (model != null)
                {
                    list.fillBones(model.model, model.getEffectiveDisabledBones());
                    known.addAll(list.getList());
                }
                else
                {
                    list.clear();
                }
            }
            else
            {
                list.clear();
            }

            Set<String> orphans = new HashSet<>();

            for (String bone : selected)
            {
                if (bone != null && !bone.isEmpty() && !known.contains(bone))
                {
                    orphans.add(bone);
                    list.addCustomRow(bone, bone, 0, true);
                }
            }

            list.orphans(orphans, (id) -> UIKeys.FORMS_EDITORS_MODIFIERS_NOT_FOUND);

            if (!orphans.isEmpty())
            {
                list.finishCustomFill();
            }

            List<String> current = new ArrayList<>();

            for (String bone : selected)
            {
                if (bone != null && !bone.isEmpty())
                {
                    current.add(bone);
                }
            }

            list.setCurrent(current);
        }
        finally
        {
            this.suppressBoneSync = false;
        }
    }

    private void writeBones(List<String> selected)
    {
        if (this.suppressBoneSync)
        {
            return;
        }

        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> previous = new HashSet<>(this.binding.bones.get());
        Set<String> next = selected == null ? Set.of() : new HashSet<>(selected);

        this.binding.bones.set(next);

        if (this.sink == null)
        {
            return;
        }

        for (String bone : next)
        {
            if (bone == null || bone.isEmpty() || previous.contains(bone))
            {
                continue;
            }

            String param = ModifierKeyframePaths.replayBoneParam(this.binding.bindingId.get(), bone);

            if (!param.isEmpty())
            {
                this.sink.writeFloat(param, 1F);
            }
        }

        for (String bone : previous)
        {
            if (bone == null || bone.isEmpty() || next.contains(bone))
            {
                continue;
            }

            String param = ModifierKeyframePaths.replayBoneParam(this.binding.bindingId.get(), bone);

            if (!param.isEmpty())
            {
                this.sink.clearFloatChannel(param);
            }
        }
    }

    @Override
    protected Icon getHeaderLeadingIcon()
    {
        if (this.orphan)
        {
            return null;
        }

        String path = this.binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return null;
        }

        Icon icon = UIReplaysEditor.getIcon(path);

        return icon == null || icon == Icons.NONE ? null : icon;
    }

    @Override
    protected int getHeaderAccentRgb()
    {
        if (this.orphan)
        {
            return 0;
        }

        return this.resolveTrackColorRgb();
    }

    @Override
    public void render(UIContext context)
    {
        /* Accent after {@link UISection} surface so the recessed fill does not cover it. */
        super.render(context);

        if (this.orphan)
        {
            /* Full section so orphans stay obvious next to red-ish track accents. */
            context.batcher.box(
                this.area.x,
                this.area.y,
                this.area.ex(),
                this.area.ey(),
                Colors.setA(Colors.RED, 0.32F)
            );
        }
        else
        {
            int rgb = this.resolveTrackColorRgb();

            if (rgb != 0 && this.title != null && this.title.area.h > 0)
            {
                /* Header only — align to title bar, not the padded section outer box. */
                context.batcher.box(
                    this.area.x,
                    this.title.area.y,
                    this.area.x + 2,
                    this.title.area.ey(),
                    Colors.A100 | rgb
                );
            }
        }
    }

    private int resolveTrackColorRgb()
    {
        String path = this.binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return 0;
        }

        return UIReplaysEditor.getColor(path) & Colors.RGB;
    }
}
