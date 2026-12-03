package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierInspectorFrame;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierReplayBindingRow;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIBooleanKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIFormulaKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UINumericKeyframeFactory;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.pose.UIActionsOverlayEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds keyframe side panels (package inspector, expanded child factory, companion weight,
 * formula validation, and action-overlay child editor) for {@link UIModifiersTimelineView}.
 */
final class ModifierTimelineSidePanels
{
    private final UIModifiersTimelineView view;
    private final ModifierTimelineHost host;
    private final ModifierTrackListModel trackModel;
    private final ModifierTimelineInspectorSync inspectorSync;

    ModifierTimelineSidePanels(
        UIModifiersTimelineView view,
        ModifierTimelineHost host,
        ModifierTrackListModel trackModel,
        ModifierTimelineInspectorSync inspectorSync
    )
    {
        this.view = view;
        this.host = host;
        this.trackModel = trackModel;
        this.inspectorSync = inspectorSync;
    }

    UIElement createSidePanel(Keyframe keyframe)
    {
        if (keyframe != null)
        {
            UIKeyframeSheet earlySheet = this.view.keyframeEditor.getSheet(keyframe);
            String earlyId = earlySheet == null ? "" : ModifierKeyframePaths.extractInstanceId(earlySheet.id);

            if (!earlyId.isEmpty())
            {
                this.view.setStickyAnimatable(earlyId, keyframe.getTick());
            }
        }

        UIKeyframeSheet sheet = this.view.keyframeEditor.getSheet(keyframe);

        if (this.isExpandedPackageSheet(sheet))
        {
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            UIElement common = this.createModifierInspectorForInstance(instanceId, true);
            UIKeyframeFactory header = UIKeyframeFactory.createPanel(keyframe, this.view.keyframeEditor.view);

            if (header == null)
            {
                return asScrollableSidePanel(common);
            }

            if (header instanceof UINumericKeyframeFactory numeric)
            {
                numeric.hidePrimaryValueField();
            }
            else if (header instanceof UIBooleanKeyframeFactory bool)
            {
                bool.hidePrimaryValueField();
            }

            if (common != null)
            {
                addInspectorToFactory(header, common);
            }

            return header;
        }

        UIKeyframeFactory factory = UIKeyframeFactory.createPanel(keyframe, this.view.keyframeEditor.view);

        if (factory instanceof UIFormulaKeyframeFactory formulaFactory && sheet != null)
        {
            this.judgeFormula(formulaFactory, ModifierKeyframePaths.extractInstanceId(sheet.id), keyframe.getTick());
        }

        boolean expandedChild = this.isExpandedDopeChildSheet(sheet);
        boolean companionWeight = this.isExpandedCompanionWeightSheet(sheet);
        boolean phaseExtra = this.isExpandedPhaseExtraSheet(sheet);
        boolean overlayTrack = sheet != null && ModifierKeyframePaths.isOverlayTrackPath(sheet.id);
        boolean factoryOnly = expandedChild || companionWeight || phaseExtra || overlayTrack;

        if (factory == null)
        {
            return asScrollableSidePanel(
                factoryOnly ? null : this.createModifierInspector(keyframe)
            );
        }

        if (factoryOnly)
        {
            applyCompanionFactoryChrome(factory, sheet, companionWeight);

            return factory;
        }

        if (factory instanceof UINumericKeyframeFactory numeric)
        {
            numeric.hidePrimaryValueField();
        }
        else if (factory instanceof UIBooleanKeyframeFactory bool)
        {
            bool.hidePrimaryValueField();
        }

        UIElement inspector = this.createModifierInspector(keyframe);

        if (inspector != null)
        {
            addInspectorToFactory(factory, inspector);
        }

        if (sheet != null && ModifierKeyframeColumnSync.isPackageParam(ModifierKeyframePaths.extractParamId(sheet.id)))
        {
            this.appendActionsChild(factory, inspector, ModifierKeyframePaths.extractInstanceId(sheet.id), keyframe);
        }

        return factory;
    }

    private void judgeFormula(UIFormulaKeyframeFactory factory, String instanceId, float tick)
    {
        if (!(this.trackModel.findModifier(instanceId) instanceof FormulaModifier formula))
        {
            return;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        ModifierKeyframeContext context = this.host.getKeyframeContext();
        boolean variables = maps != null
            && (context == ModifierKeyframeContext.FILM_REPLAY || context == ModifierKeyframeContext.FILM_CLIP || context == ModifierKeyframeContext.ANIMATION_STATE);

        factory.formula.judge(
            (text) ->
            {
                List<Modifier> all = new ArrayList<>();

                for (ModifierTrackListModel.Entry entry : this.trackModel.getAllEntries())
                {
                    all.add(entry.modifier());
                }

                return formula.validate(text, all);
            },
            (text) ->
            {
                if (!variables)
                {
                    return List.of();
                }

                FilmVariablesLookup lookup = maps.variablesAt(tick);

                return VariableReferences.unknown(text, lookup::has);
            }
        );
        factory.formula.showFormula(factory.formula.getText());
    }

    @SuppressWarnings("unchecked")
    private void appendActionsChild(UIKeyframeFactory header, UIElement inspector, String instanceId, Keyframe<?> parent)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || !(this.trackModel.findModifier(instanceId) instanceof OverlayActionsModifier))
        {
            return;
        }

        KeyframeChannel<ActionsOverlay> channel = OverlayActionsTrack.channelOf(maps, instanceId, maps.getActiveBank(instanceId));

        if (channel == null)
        {
            return;
        }

        for (Keyframe<ActionsOverlay> child : channel.getKeyframes())
        {
            if (Math.abs(child.getTick() - parent.getTick()) <= 1.0E-4F)
            {
                UIActionsOverlayEditor editor = new UIActionsOverlayEditor(child::preNotify, child::postNotify);

                editor.setOverlay(child.getValue(), this.host.getForm() instanceof ModelForm model ? model : null);
                editor.marginTop(UIConstants.SECTION_GAP);

                if (inspector instanceof UIModifierInspectorFrame frame)
                {
                    frame.addCompanion(editor);
                }
                else
                {
                    header.scroll.add(editor);
                }

                return;
            }
        }
    }

    private static void addInspectorToFactory(UIKeyframeFactory factory, UIElement inspector)
    {
        boolean top = BBSSettings.modifiersInspectorTitleOnTop != null && BBSSettings.modifiersInspectorTitleOnTop.get();

        if (top && inspector instanceof UIModifierInspectorFrame frame)
        {
            UIElement row = frame.detachTitleRow();

            factory.scroll.prepend(row.marginBottom(UIConstants.SECTION_GAP));
            factory.scroll.add(inspector);

            return;
        }

        factory.scroll.add(inspector.marginTop(UIConstants.SECTION_GAP));
    }

    private static void applyCompanionFactoryChrome(
        UIKeyframeFactory factory,
        UIKeyframeSheet sheet,
        boolean clampWeight
    )
    {
        IKey paramLabel = paramLabelForSheet(sheet);

        if (factory instanceof UINumericKeyframeFactory numeric)
        {
            if (clampWeight)
            {
                numeric.limitPrimaryValue(0D, 1D);
            }

            numeric.showPrimaryValueWithLabel(paramLabel);
        }
        else if (factory instanceof UIBooleanKeyframeFactory boolFactory)
        {
            boolFactory.showPrimaryValueWithLabel(paramLabel);
        }
    }

    @SuppressWarnings("unused")
    private UIElement createSingleReplayBindingInspector(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return null;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String bindingId = ModifierKeyframePaths.extractReplayBindingId(sheet.id);
        String weightParam = ModifierKeyframePaths.extractParamId(sheet.id);
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (form == null || maps == null || instanceId.isEmpty() || bindingId.isEmpty())
        {
            return null;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (modifier == null)
        {
            return null;
        }

        ModifierReplayBinding binding = modifier.replayBindings.findByBindingId(bindingId);

        if (binding == null)
        {
            return null;
        }

        ModifierTimelineAnimatableSink sink = new ModifierTimelineAnimatableSink(
            modifier,
            maps,
            this.host.getKeyframeContext(),
            () -> this.view.resolveAnimatableTick(modifier),
            this.view.keyframeEditor.view,
            this.host::onModified
        );
        UIModifierReplayBindingRow row = new UIModifierReplayBindingRow(
            binding, form, instanceId, sink, this.host::onModified, null, null, null
        );

        row.setStructuralActionsVisible(false);
        row.setFocusedCompanionWeight(weightParam);

        return row;
    }

    private boolean isExpandedPackageSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        return !this.view.isTrackGroupCollapsed(instanceId)
            && ModifierKeyframeColumnSync.isPackageParam(paramId);
    }

    private boolean isExpandedDopeChildSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        if (instanceId.isEmpty() || paramId.isEmpty()
            || this.view.isTrackGroupCollapsed(instanceId)
            || ModifierKeyframeColumnSync.isPackageParam(paramId)
            || ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id)
            || ModifierKeyframePaths.isReplayPath(sheet.id)
            || ModifierKeyframePaths.isFloatCompanionPath(sheet.id))
        {
            return false;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (modifier == null)
        {
            return false;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        List<String> dope = type == null ? List.of() : type.getDopeTrackParams();

        return dope != null && dope.contains(paramId);
    }

    private boolean isExpandedCompanionWeightSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        if (instanceId.isEmpty() || this.view.isTrackGroupCollapsed(instanceId))
        {
            return false;
        }

        return ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id)
            || ModifierKeyframePaths.isReplayPath(sheet.id);
    }

    private boolean isExpandedPhaseExtraSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null || !ModifierKeyframePaths.isFloatCompanionPath(sheet.id))
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        return !instanceId.isEmpty() && !this.view.isTrackGroupCollapsed(instanceId);
    }

    private static IKey paramLabelForSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return IKey.EMPTY;
        }

        if (sheet.title != null)
        {
            return sheet.title;
        }

        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        return IKey.constant(paramId.isEmpty() ? "?" : paramId);
    }

    private static UIElement asScrollableSidePanel(UIElement content)
    {
        if (content == null)
        {
            return null;
        }

        UIElement root = new UIElement();
        UIScrollView scroll = UI.scrollView(UIConstants.MARGIN, Math.max(UIConstants.SCROLL_PADDING, 4));

        scroll.scroll.cancelScrolling();
        scroll.full(root);
        scroll.add(content);
        root.add(scroll);

        return root;
    }

    private UIElement createModifierInspector(Keyframe keyframe)
    {
        UIKeyframeSheet sheet = this.view.keyframeEditor.getSheet(keyframe);

        if (sheet == null)
        {
            return null;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        return this.createModifierInspectorForInstance(instanceId, false);
    }

    private UIElement createModifierInspectorForInstance(String instanceId, boolean commonChromeOnly)
    {
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        boolean clipWorkspace = this.host.isClipModifiersWorkspace();

        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return null;
        }

        if (!clipWorkspace && form == null)
        {
            return null;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (modifier == null)
        {
            return null;
        }

        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        if (descriptor == null)
        {
            return null;
        }

        UIModifierPanel panel = descriptor.createEditorPanel(modifier);

        if (panel == null)
        {
            return null;
        }

        panel.setAnimatableSink(new ModifierTimelineAnimatableSink(
            modifier,
            maps,
            this.host.getKeyframeContext(),
            () -> this.view.resolveAnimatableTick(modifier),
            this.view.keyframeEditor.view,
            this.host::onModified
        ));
        panel.setTrackPickInteraction(
            this.host.getTrackPickInteraction(),
            this.host::onModified,
            this.host.getBindingPickLauncher()
        );
        panel.setInstancePick(this.view.instancePick);
        panel.setCameraClips(this.host::getCameraClips);
        panel.setHostModifiers(() ->
        {
            List<Modifier> all = new ArrayList<>();

            for (ModifierTrackListModel.Entry entry : this.trackModel.getAllEntries())
            {
                all.add(entry.modifier());
            }

            return all;
        });
        panel.setCommonChromeOnly(commonChromeOnly);
        panel.setNestedOwner(form, LimbTarget.chainPath(this.trackModel.regionPrefixOf(instanceId)));
        panel.setForm(this.trackModel.ownerFormOf(instanceId, form));
        panel.fill(modifier);
        this.inspectorSync.bindInspector(panel, modifier);

        return new UIModifierInspectorFrame(panel, ModifierRegistry.INSTANCE.get(modifier.getType()));
    }
}
