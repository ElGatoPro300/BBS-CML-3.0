package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierFormPropertyCandidates;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipIdentity;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * One foldable Replay binding as {@link UISection}: header actions + numeric/pose body.
 */
public class UIModifierReplayBindingRow extends UISection
{
    private static final int ACTION_W = UIConstants.CONTROL_HEIGHT;
    private static final int ACTIONS_W = ACTION_W * 3 + 4;

    private final ModifierReplayBinding binding;
    private final Form form;
    private final Supplier<Clips> cameraClips;
    private final ModifierAnimatableSink sink;
    private final Runnable markUndo;
    private final Runnable onRemove;
    private final Runnable onMoveUp;
    private final Runnable onMoveDown;
    private final ModifierReplayPoseBody poseBody;
    private final ModifierReplayNumericBody numericBody;

    private final UIIcon moveUp;
    private final UIIcon moveDown;
    private final UIIcon remove;
    private final UIIcon relink;
    private boolean orphan;
    private boolean suppressWeightSync;
    /**
     * Expanded weight-track inspector: show the 0…1 weight row inside this
     * section even when the bank is expanded (compact chrome is normally hidden).
     */
    private boolean forceWeightChrome;
    /** Relative param {@code replay/<id>/channels|mask|bones/…} for the focused track. */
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

        String resolvedInstanceId = instanceId == null ? "" : instanceId;

        this.binding = binding;
        this.form = form;
        this.cameraClips = cameraClips;
        this.sink = sink;
        this.markUndo = markUndo;
        this.onRemove = onRemove;
        this.onMoveUp = onMoveUp;
        this.onMoveDown = onMoveDown;
        this.poseBody = new ModifierReplayPoseBody(this, binding, form, sink, markUndo);
        this.numericBody = new ModifierReplayNumericBody(this, binding, resolvedInstanceId, sink, markUndo);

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

        if (kind == ModifierReplayBindingKind.POSE_TRACK)
        {
            return false;
        }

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

    BaseValueBasic resolveProperty()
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
            this.poseBody.mount(this.forceWeightChrome, this.focusedWeightParam);
        }
        else
        {
            this.numericBody.mount(this.forceWeightChrome, this.focusedWeightParam);
        }

        this.h(this.getTargetHeight());
        this.resizeClipPanels();
    }

    /** Always-visible binding Phase (not gated by companion-tracks setting). */
    void mountBindingPhaseRow()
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

    void mountWeightTrackpad(String param, IKey subject)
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

    private void writeCompactWeight(String param, float value)
    {
        if (this.suppressWeightSync || this.sink == null || param == null || param.isEmpty())
        {
            return;
        }

        this.sink.writeFloat(param, value);
    }

    void wireSinkTrackpad(UITrackpad trackpad, String param)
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
        trackpad.expressionHighlighter(new ModifierFormulaHighlighter());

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
