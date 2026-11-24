package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.registry.ModifierBindingChrome;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Preserves scroll/focus/section-height state across inspector remounts and
 * resyncs the bound {@link UIModifierPanel} when playhead tick or key identity changes.
 */
final class ModifierTimelineInspectorSync
{
    private final UIModifiersTimelineView view;
    private final ModifierTimelineHost host;

    private UIModifierPanel boundTimelineInspector;
    private double inspectorScroll;
    private double inspectorListScroll;
    private boolean inspectorShowHidden;
    private String inspectorScrollOwner = "";
    private String inspectorScrollKind = "";
    private UIElement inspectorScrollPanel;
    private int inspectorScrollFrames;
    private String inspectorFocus = "";
    private double lastInspectorSyncTick = Double.NaN;
    private String lastInspectorSyncToken = "";

    ModifierTimelineInspectorSync(UIModifiersTimelineView view, ModifierTimelineHost host)
    {
        this.view = view;
        this.host = host;
    }

    boolean isBoundInspectorMounted()
    {
        return this.boundTimelineInspector != null && this.boundTimelineInspector.hasParent();
    }

    void bindInspector(UIModifierPanel panel, Modifier modifier)
    {
        this.boundTimelineInspector = panel;
        this.lastInspectorSyncTick = this.view.resolveAnimatableTick(modifier);
        this.lastInspectorSyncToken = this.inspectorSyncToken(modifier);
    }

    void captureMountedFocus()
    {
        this.inspectorFocus = this.mountedInspectorFocus();
    }

    void keepInspectorScroll()
    {
        UIElement panel = this.view.keyframeEditor.getEditPanel();
        UIScrollView scroll = panel == null ? null : firstScrollView(panel);

        if (panel == null || scroll == null)
        {
            return;
        }

        if (panel != this.inspectorScrollPanel)
        {
            this.adoptInspectorPanel(panel);
        }

        UIModifierPanel inspector = inspectorOf(panel);

        if (this.inspectorScrollFrames > 0)
        {
            scroll.scroll.setScroll(this.inspectorScroll);
            this.inspectorScrollFrames -= 1;

            if (inspector != null)
            {
                inspector.restoreBoneListScroll(this.inspectorListScroll);
            }

            if (inspector != null && !this.inspectorFocus.isEmpty())
            {
                inspector.restoreFocusedLimb(this.inspectorFocus);
            }

            return;
        }

        this.inspectorScroll = scroll.scroll.getScroll();
        this.inspectorListScroll = inspector == null ? 0D : inspector.getBoneListScroll();
        this.inspectorShowHidden = inspector != null && inspector.getShowHiddenBones();
        this.inspectorScrollOwner = ownerOf(inspector);
        this.inspectorScrollKind = kindOf(inspector);
    }

    void adoptInspectorPanel(UIElement panel)
    {
        UIScrollView scroll = panel == null ? null : firstScrollView(panel);

        if (panel == null || scroll == null || panel == this.inspectorScrollPanel)
        {
            return;
        }

        UIModifierPanel inspector = inspectorOf(panel);
        String owner = ownerOf(inspector);
        String kind = kindOf(inspector);

        this.inspectorScrollPanel = panel;
        this.inspectorScrollFrames = !kind.isEmpty() && kind.equals(this.inspectorScrollKind) ? 6 : 0;

        if (this.inspectorScrollFrames > 0 && inspector != null)
        {
            inspector.restoreShowHiddenBones(this.inspectorShowHidden);
        }

        settleSections(panel);

        if (this.inspectorScrollFrames <= 0 || !owner.equals(this.inspectorScrollOwner))
        {
            this.inspectorFocus = "";
        }

        if (this.inspectorScrollFrames <= 0)
        {
            return;
        }

        panel.resize();
        scroll.scroll.setScroll(this.inspectorScroll);

        if (inspector != null)
        {
            inspector.restoreBoneListScroll(this.inspectorListScroll);
        }

        Consumer<UIContext> previous = scroll.preRenderCallback;

        scroll.preRender((context) ->
        {
            if (this.inspectorScrollFrames > 0 && this.inspectorScrollPanel == panel)
            {
                scroll.scroll.setScroll(this.inspectorScroll);
            }

            if (previous != null)
            {
                previous.accept(context);
            }
        });

        if (inspector != null && !this.inspectorFocus.isEmpty())
        {
            inspector.restoreFocusedLimb(this.inspectorFocus);
        }
    }

    void syncBoundTimelineInspector()
    {
        if (this.boundTimelineInspector == null || !this.boundTimelineInspector.hasParent())
        {
            this.boundTimelineInspector = null;
            this.lastInspectorSyncTick = Double.NaN;
            this.lastInspectorSyncToken = "";

            return;
        }

        Modifier modifier = this.boundTimelineInspector.getModifier();
        double tick = this.view.resolveAnimatableTick(modifier);
        String token = this.inspectorSyncToken(modifier);

        if (tick == this.lastInspectorSyncTick && token.equals(this.lastInspectorSyncToken))
        {
            return;
        }

        this.lastInspectorSyncTick = tick;
        this.lastInspectorSyncToken = token;
        this.boundTimelineInspector.resyncTimelineChrome();
    }

    private static void settleSections(UIElement panel)
    {
        UIModifierPanel inspector = inspectorOf(panel);

        if (inspector != null)
        {
            inspector.resyncTimelineChrome();
        }

        panel.resize();

        for (UIText text : panel.getChildren(UIText.class, new ArrayList<>(), true))
        {
            text.measure();
        }

        panel.resize();

        for (UISection section : panel.getChildren(UISection.class, new ArrayList<>(), true))
        {
            section.syncHeight();
        }

        panel.resize();
    }

    private static UIModifierPanel inspectorOf(UIElement panel)
    {
        return panel == null ? null : panel.getChildren(UIModifierPanel.class, new ArrayList<>(), true).stream().findFirst().orElse(null);
    }

    private static String ownerOf(UIModifierPanel inspector)
    {
        return inspector == null || inspector.getModifier() == null ? "" : inspector.getModifier().instanceId.get();
    }

    private static String kindOf(UIModifierPanel inspector)
    {
        return inspector == null || inspector.getModifier() == null ? "" : String.valueOf(inspector.getModifier().getType());
    }

    private String mountedInspectorFocus()
    {
        UIElement panel = this.view.keyframeEditor.getEditPanel();

        if (panel == null)
        {
            return "";
        }

        for (UIModifierPanel inspector : panel.getChildren(UIModifierPanel.class, new ArrayList<>(), true))
        {
            return inspector.getFocusedLimb();
        }

        return "";
    }

    private static UIScrollView firstScrollView(UIElement root)
    {
        List<UIScrollView> views = root.getChildren(UIScrollView.class, new ArrayList<>(), true);

        return views.isEmpty() ? null : views.get(0);
    }

    private String inspectorSyncToken(Modifier modifier)
    {
        StringBuilder token = new StringBuilder();

        if (modifier != null)
        {
            token.append(modifier.instanceId.get());
        }

        token.append('@');
        token.append(BBSSettings.modifiersShowCompanionTracks != null
            && BBSSettings.modifiersShowCompanionTracks.get() ? '1' : '0');
        token.append('@');

        Keyframe keyframe = null;

        if (this.view.keyframeEditor.editor != null)
        {
            keyframe = this.view.keyframeEditor.editor.getKeyframe();
        }

        if (keyframe == null && this.view.keyframeEditor.view.getGraph() != null)
        {
            keyframe = this.view.keyframeEditor.view.getGraph().getSelected();
        }

        if (keyframe != null)
        {
            token.append(System.identityHashCode(keyframe)).append(':').append(keyframe.getTick());
        }

        this.appendReplayBindingSyncToken(token, modifier);

        return token.toString();
    }

    private void appendReplayBindingSyncToken(StringBuilder token, Modifier modifier)
    {
        if (token == null || !ModifierBindingChrome.shown(modifier))
        {
            return;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        float tick = (float) this.view.resolveAnimatableTick(modifier);
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.EXPANDED
            : maps.getActiveBank(instanceId);
        ModifierKeyframeContext context = this.host.getKeyframeContext();

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (binding == null)
            {
                continue;
            }

            String bindingId = binding.bindingId.get();

            token.append('|').append(bindingId == null ? "" : bindingId);
            token.append('C').append(binding.channels.get());
            token.append('B').append(binding.bones.get());

            if (maps == null || bindingId == null || bindingId.isEmpty())
            {
                continue;
            }

            token.append('P').append(Float.floatToIntBits(
                ModifierKeyframeResolver.resolveFloat(
                    context, maps, ModifierKeyframePaths.phaseBindingPath(instanceId, bank, bindingId), tick, 0F
                )
            ));

            for (String bone : binding.bones.get())
            {
                if (bone == null || bone.isEmpty())
                {
                    continue;
                }

                token.append('p').append(bone).append('=').append(Float.floatToIntBits(
                    ModifierKeyframeResolver.resolveFloat(
                        context, maps, ModifierKeyframePaths.phaseBindingBonePath(instanceId, bank, bindingId, bone), tick, 0F
                    )
                ));
            }

            for (String channelId : binding.channels.get())
            {
                if (channelId == null || channelId.isEmpty())
                {
                    continue;
                }

                token.append('W').append(channelId).append('=').append(Float.floatToIntBits(
                    ModifierKeyframeResolver.resolveFloat(
                        context, maps, ModifierKeyframePaths.replayChannelPath(instanceId, bank, bindingId, channelId), tick, 1F
                    )
                ));
            }
        }
    }
}
