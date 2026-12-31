package mchorse.bbs_mod.ui.forms.editors.states.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobBoneFrame;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierTimelineHost;
import mchorse.bbs_mod.modifiers.ui.timeline.UIModifiersTimelineView;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.film.replays.overlays.UIAnimationToPoseOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarHost;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.film.toolbar.sections.HistorySection;
import mchorse.bbs_mod.ui.film.toolbar.sections.KeyframeSections;
import mchorse.bbs_mod.ui.film.toolbar.sections.TimelineSections;
import mchorse.bbs_mod.ui.film.variables.UIVariablesTimelinePanel;
import mchorse.bbs_mod.ui.film.variables.VariablesHost;
import mchorse.bbs_mod.ui.forms.ModelMaterialTracks;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class UIAnimationStateEditor extends UIElement
{
    public UIKeyframeEditor keyframeEditor;

    public UIFormEditor editor;
    public UIDraggable draggable;

    private AnimationState state;
    private Set<String> keys = new LinkedHashSet<>();
    private AnimationStateCategory category = AnimationStateCategory.BASE;
    private UIAnimationStateCategoryBar categoryBar;
    private UIModifiersTimelineView modifiersTimeline;
    private UIVariablesTimelinePanel variablesPanel;
    private final TimelineToolbarHost toolbar;
    private AnimationStateCategory toolbarCategory;

    public UIAnimationStateEditor(UIFormEditor editor)
    {
        this.editor = editor;

        this.draggable = new UIDraggable((context) ->
        {
            float fy = -(context.mouseY - this.editor.area.ey()) / (float) this.editor.area.h;

            int minViewportH = 120;
            float maxFy = this.editor.area.h > 0 ? (this.editor.area.h - minViewportH) / (float) this.editor.area.h : 0.75F;
            float clamped = MathUtils.clamp(fy, 0.15F, Math.min(0.75F, maxFy));

            BBSSettings.editorLayoutSettings.setStateEditorSizeV(clamped);

            this.editor.updateStatesEditorLayout();
            this.editor.resize();
        });

        this.draggable.rendering((context) ->
        {
            int mx = this.area.mx();
            int y = this.area.y;

            context.batcher.box(mx - 20, y, mx + 20, y + 2, Colors.WHITE);
        });

        this.draggable.hoverOnly().relative(this).x(0.5F).y(0).w(80).h(6).anchor(0.5F, 0.5F);

        this.toolbar = new TimelineToolbarHost(this, ValueTimelineToolbarDocks.ANIMATION_STATE, List.of());
        this.toolbar.setTimelineVisible(false);
        /* Over the toolbar, so the editor can still be resized with the bar docked at the top */
        this.add(this.draggable);
        this.ensureModifiersUi();
    }

    public AnimationState getState()
    {
        return this.state;
    }

    /** Whether a track of the state has keys: a container with many entries leaves out the ones not in use, unless their tracks have. */
    private boolean hasKeys(String path)
    {
        KeyframeChannel<?> channel = this.state.properties.properties.get(path);

        return channel != null && !channel.isEmpty();
    }

    public void setState(AnimationState state)
    {
        UIKeyframes lastEditor = null;

        if (this.keyframeEditor != null)
        {
            lastEditor = this.keyframeEditor.view;

            this.keyframeEditor.removeFromParent();
            this.keyframeEditor = null;
        }

        this.state = state;

        if (this.state == null)
        {
            this.applyCategoryVisibility();
            this.syncKeyframePropertiesToInspectorMode();
            return;
        }

        this.ensureModifiersUi();

        List<UIKeyframeSheet> sheets = new ArrayList<>();

        /* Form properties */
        Form lastForm = null;
        List<UIKeyframeSheet> formSheets = new ArrayList<>();

        ModelMaterialTracks.prepare(this.editor.form);
        for (String key : FormUtils.collectPropertyPaths(this.editor.form, this::hasKeys, false))
        {
            KeyframeChannel property = this.state.properties.getOrCreate(this.editor.form, key);

            if (property != null)
            {
                BaseValueBasic formProperty = FormUtils.getProperty(this.editor.form, key);
                Form form = FormUtils.getForm(formProperty);

                if (form != lastForm)
                {
                    if (lastForm != null)
                    {
                        this.flushForm(sheets, formSheets, lastForm);
                    }

                    lastForm = form;
                }

                UIKeyframeSheet sheet = new UIKeyframeSheet(UIReplaysEditor.getColor(key), false, property, formProperty);

                formSheets.add(sheet.icon(UIReplaysEditor.getIcon(key)));
            }
        }

        if (lastForm != null)
        {
            this.flushForm(sheets, formSheets, lastForm);
        }

        this.keys.clear();

        for (UIKeyframeSheet sheet : sheets)
        {
            this.keys.add(sheet.isBoneTrack ? sheet.title.get() : StringUtils.fileName(sheet.id));
        }

        sheets.removeIf((v) ->
        {
            if (v.id.equals("anchor"))
            {
                return true;
            }

            String filterKey = v.isBoneTrack ? v.title.get() : StringUtils.fileName(v.id);
            for (String s : BBSSettings.disabledSheets.get())
            {
                if (filterKey.equals(s) || v.id.equals(s) || v.id.endsWith("/" + s))
                {
                    return true;
                }
            }

            return false;
        });

        lastForm = null;

        for (UIKeyframeSheet sheet : sheets)
        {
            Form form = sheet.property == null ? null : FormUtils.getForm(sheet.property);

            if (!Objects.equals(lastForm, form))
            {
                sheet.separator = true;
            }

            lastForm = form;
        }

        if (!sheets.isEmpty())
        {
            this.keyframeEditor = new UIKeyframeEditor((consumer) -> new UIAnimationStateKeyframes(this.editor, consumer))
                .target(this.editor.keyframeEditorContainer)
                .editPanelTopOffset(() -> 0)
                .pickListener(() -> this.editor.setInspectorMode(UIFormEditor.InspectorMode.KEYFRAME));
            this.keyframeEditor.relative(this.toolbar.getContent()).full(this.toolbar.getContent());
            this.keyframeEditor.setUndoId("form_animation_state_keyframe_editor");

            /* Reset */
            if (lastEditor != null)
            {
                this.keyframeEditor.view.copyViewport(lastEditor);
            }

            this.keyframeEditor.view.duration(() -> this.state.duration.get());
            this.keyframeEditor.view.context((menu) ->
            {
                int mouseY = this.getContext().mouseY;
                UIKeyframeSheet sheet = this.keyframeEditor.view.getGraph().getSheet(mouseY);
                Form sheetForm = sheet != null && sheet.property != null ? FormUtils.getForm(sheet.property) : null;

                if (sheetForm instanceof ModelForm modelForm)
                {
                    if (sheet.channel.getFactory() == KeyframeFactories.POSE && StringUtils.fileName(sheet.id).equals("pose"))
                    {
                        menu.action(Icons.POSE, UIKeys.FILM_REPLAY_CONTEXT_ANIMATION_TO_KEYFRAMES, () ->
                        {
                            ModelInstance model = ModelFormRenderer.getModel(modelForm);

                            if (model != null)
                            {
                                UIOverlay.addOverlay(this.getContext(), new UIAnimationToPoseOverlayPanel((animationKey, onlyKeyframes, length, step) ->
                                {
                                    int current = this.editor.getCursor();
                                    IEntity entity = this.editor.renderer.getTargetEntity();

                                    UIReplaysEditorUtils.animationToPoseKeyframes(this.keyframeEditor, sheet, modelForm, entity, current, animationKey, onlyKeyframes, length, step);
                                }, modelForm, sheet), 560, 340);
                            }
                        });
                    }
                }

                if (this.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet)
                {
                    menu.action(Icons.FILTER, UIKeys.FILM_REPLAY_FILTER_SHEETS, this::openTrackFilter);
                }
            });

            for (UIKeyframeSheet sheet : sheets)
            {
                this.keyframeEditor.view.addSheet(sheet);
            }

            this.keyframeEditor.view.organizeTracks();

            this.toolbar.getContent().prepend(this.keyframeEditor);
        }

        if (this.modifiersTimeline != null)
        {
            this.modifiersTimeline.forceResync();
        }

        this.bringCategoryBarToFront();
        this.applyCategoryVisibility();
        this.syncKeyframePropertiesToInspectorMode();
        this.resize();

        if (this.keyframeEditor != null && lastEditor == null)
        {
            this.keyframeEditor.view.resetView();
        }
    }

    public AnimationStateCategory getCategory()
    {
        return this.category;
    }

    public void setCategory(AnimationStateCategory category)
    {
        if (category == null || this.category == category)
        {
            return;
        }

        this.category = category;
        this.applyCategoryVisibility();
        this.syncKeyframePropertiesToInspectorMode();

        if (this.category.isStack() && this.modifiersTimeline != null)
        {
            this.modifiersTimeline.forceResync();
        }
    }

    private void syncKeyframePropertiesToInspectorMode()
    {
        this.setKeyframePropertiesVisible(this.editor.getInspectorMode() == UIFormEditor.InspectorMode.KEYFRAME);
    }

    public void setKeyframePropertiesVisible(boolean visible)
    {
        boolean modifiersMode = this.category.isStack();

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setPropertiesVisible(visible && !modifiersMode);
        }

        if (this.modifiersTimeline != null)
        {
            this.modifiersTimeline.setPropertiesVisible(visible && modifiersMode);
        }

        if (this.variablesPanel != null)
        {
            this.variablesPanel.setPropertiesVisible(visible && this.category == AnimationStateCategory.VARIABLES);
        }
    }

    private void updateToolbar(boolean hasState)
    {
        if (this.toolbarCategory != this.category)
        {
            this.toolbarCategory = this.category;
            this.toolbar.setSections(this.createToolbarSections());
        }

        this.toolbar.setTimelineVisible(hasState);
    }

    private List<ToolbarSection> createToolbarSections()
    {
        List<ToolbarSection> sections = new ArrayList<>();

        if (this.category.isStack() && this.modifiersTimeline != null)
        {
            sections.addAll(KeyframeSections.build(this.modifiersTimeline::getKeyframes, TimelineSections.modifierItems(this.modifiersTimeline), null));
        }
        else if (this.category == AnimationStateCategory.VARIABLES && this.variablesPanel != null)
        {
            sections.addAll(KeyframeSections.build(this.variablesPanel::getKeyframes, TimelineSections.variableItems(this.variablesPanel), null));
        }
        else
        {
            ToolbarItem filter = ToolbarItem.action(UIKeys.FILM_REPLAY_FILTER_SHEETS, this::openTrackFilter)
                .icon(Icons.FILTER)
                .enabledIf(() -> this.keyframeEditor != null && !this.keyframeEditor.view.isEditing());

            sections.addAll(KeyframeSections.build(() -> this.keyframeEditor == null ? null : this.keyframeEditor.view, List.of(), List.of(filter)));
        }

        sections.add(HistorySection.history(this.editor::undo, this.editor::redo, () -> this.state != null));

        return sections;
    }

    private void openTrackFilter()
    {
        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(BBSSettings.disabledSheets.get(), this.keys);

        UIOverlay.addOverlay(this.getContext(), panel, 240, 0.9F);

        panel.onClose((e) ->
        {
            this.setState(this.state);
            BBSSettings.disabledSheets.set(BBSSettings.disabledSheets.get());
        });
    }

    private void ensureModifiersUi()
    {
        if (!ModifiersFeatures.isAnyEnabled() || this.categoryBar != null)
        {
            return;
        }

        this.categoryBar = new UIAnimationStateCategoryBar(this::getCategory, this::setCategory);
        this.categoryBar.relative(this.toolbar.getContent()).x(0).y(0).w(UIKeyframes.LABEL_WIDTH_DEFAULT).h(20);

        this.modifiersTimeline = new UIModifiersTimelineView(new StateModifierTimelineHost());
        this.modifiersTimeline.relative(this.toolbar.getContent()).full(this.toolbar.getContent());
        this.modifiersTimeline.setVisible(false);

        this.variablesPanel = new UIVariablesTimelinePanel(new StateVariablesHost());
        this.variablesPanel.relative(this.toolbar.getContent()).full(this.toolbar.getContent());
        this.variablesPanel.setVisible(false);

        this.toolbar.getContent().add(this.modifiersTimeline);
        this.toolbar.getContent().add(this.variablesPanel);
        this.toolbar.getContent().add(this.categoryBar);
    }

    private void bringCategoryBarToFront()
    {
        if (this.categoryBar == null)
        {
            return;
        }

        if (this.categoryBar.getParent() != null)
        {
            this.categoryBar.removeFromParent();
        }

        this.toolbar.getContent().add(this.categoryBar);
    }

    private void applyCategoryVisibility()
    {
        boolean modifiersEnabled = ModifiersFeatures.isAnyEnabled() && this.categoryBar != null;
        boolean hasState = this.state != null;
        boolean modifiersMode = modifiersEnabled && this.category.isStack();

        this.updateToolbar(hasState);

        if (this.categoryBar != null)
        {
            this.categoryBar.setVisible(modifiersEnabled && hasState);
        }

        if (this.keyframeEditor != null)
        {
            this.keyframeEditor.setVisible(hasState && !modifiersMode);
        }

        if (this.modifiersTimeline != null)
        {
            this.modifiersTimeline.setVisible(hasState && modifiersMode);
        }

        if (this.variablesPanel != null)
        {
            this.variablesPanel.setVisible(hasState && modifiersEnabled && this.category == AnimationStateCategory.VARIABLES);
        }
    }

    private int getActiveLabelWidth()
    {
        if (this.category == AnimationStateCategory.VARIABLES)
        {
            return UIKeyframes.LABEL_WIDTH_DEFAULT;
        }

        if (this.category.isStack() && this.modifiersTimeline != null)
        {
            return this.modifiersTimeline.getLabelWidth();
        }

        return this.keyframeEditor != null ? this.keyframeEditor.view.getLabelWidth() : UIKeyframes.LABEL_WIDTH_DEFAULT;
    }

    /** The Variables panel in the state editor: the local variables of the state, edited next to its modifiers. */
    private class StateVariablesHost implements VariablesHost
    {
        @Override
        public List<VariableScope> getScopes()
        {
            return List.of(VariableScope.LOCAL);
        }

        @Override
        public VariableScope getDefaultScope()
        {
            return VariableScope.LOCAL;
        }

        @Override
        public VariableTracks getStore(VariableScope scope)
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            return current == null ? null : current.localVariables;
        }

        @Override
        public UIKeyframes createView(Consumer<Keyframe> picked)
        {
            return new UIAnimationStateKeyframes(UIAnimationStateEditor.this.editor, picked);
        }

        @Override
        public int getDuration()
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            return current == null ? 0 : current.duration.get();
        }

        @Override
        public void renderBackground(UIContext context, UIKeyframes view)
        {}

        @Override
        public Set<String> collectIssues()
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            return current == null ? Set.of() : current.modifierKeyframes.getExpressionIssues();
        }

        @Override
        public void clearIssues()
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            if (current != null)
            {
                current.modifierKeyframes.clearExpressionIssues();
            }
        }

        @Override
        public String getUndoId()
        {
            return "form_animation_state_variables_editor";
        }

        @Override
        public List<String> getReferenceTexts()
        {
            return VariableReferences.texts(UIAnimationStateEditor.this.state, UIAnimationStateEditor.this.editor.form);
        }

        @Override
        public UIElement getEditTarget()
        {
            return UIAnimationStateEditor.this.editor.keyframeEditorContainer;
        }

        @Override
        public void onKeyPicked()
        {
            UIAnimationStateEditor.this.editor.setInspectorMode(UIFormEditor.InspectorMode.KEYFRAME);
        }
    }

    private class StateModifierTimelineHost implements ModifierTimelineHost
    {
        @Override
        public ModifierStackKind getStackKind()
        {
            return ModifierStackKind.STATE;
        }

        @Override
        public ModifierFamily getFamily()
        {
            return UIAnimationStateEditor.this.category == AnimationStateCategory.CONSTRAINTS ? ModifierFamily.CONSTRAINT : ModifierFamily.MODIFIER;
        }

        @Override
        public void showFamily(ModifierFamily family)
        {
            UIAnimationStateEditor.this.setCategory(family == ModifierFamily.CONSTRAINT ? AnimationStateCategory.CONSTRAINTS : AnimationStateCategory.MODIFIERS);
        }

        @Override
        public Form getForm()
        {
            return UIAnimationStateEditor.this.editor.form;
        }

        @Override
        public ModifierKeyframeMaps getModifierKeyframes()
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            return current == null ? null : current.modifierKeyframes;
        }

        @Override
        public ModifierStack getContextModifierStack()
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            return current == null ? null : current.contextModifiers;
        }

        @Override
        public ModifierFolders getContextFolders()
        {
            AnimationState current = UIAnimationStateEditor.this.state;

            return current == null ? null : current.contextFolders;
        }

        @Override
        public Icon getContextOwnershipIcon()
        {
            return Icons.POSE;
        }

        @Override
        public Supplier<Integer> getDuration()
        {
            return () ->
            {
                AnimationState current = UIAnimationStateEditor.this.state;

                return current == null ? 0 : current.duration.get();
            };
        }

        @Override
        public Function<Consumer<Keyframe>, UIKeyframes> createKeyframesView()
        {
            return consumer -> new UIAnimationStateKeyframes(UIAnimationStateEditor.this.editor, consumer);
        }

        @Override
        public UIElement getEditTarget()
        {
            return UIAnimationStateEditor.this.editor.keyframeEditorContainer;
        }

        @Override
        public Supplier<Integer> getEditPanelTopOffset()
        {
            return () -> 0;
        }

        @Override
        public String getUndoId()
        {
            return "form_animation_state_modifier_keyframe_editor";
        }

        @Override
        public ModifierKeyframeContext getKeyframeContext()
        {
            return ModifierKeyframeContext.ANIMATION_STATE;
        }

        @Override
        public Runnable getPickListener()
        {
            return () -> UIAnimationStateEditor.this.editor.setInspectorMode(UIFormEditor.InspectorMode.KEYFRAME);
        }

        @Override
        public void onModified()
        {
            UIAnimationStateEditor.this.editor.markNextUndoUnmergeable();
        }
    }

    private void flushForm(List<UIKeyframeSheet> sheets, List<UIKeyframeSheet> formSheets, Form form)
    {
        for (UIKeyframeSheet sheet : formSheets)
        {
            sheets.add(sheet);
            if (sheet.channel.getFactory() == KeyframeFactories.POSE && PerLimbService.isPoseName(StringUtils.fileName(sheet.id)))
            {
                UIReplaysEditorUtils.addBoneTrackSheets(form, this.state.properties, sheets, null, StringUtils.fileName(sheet.id));
            }
        }
        formSheets.clear();
    }

    public boolean clickViewport(UIContext context, StencilFormFramebuffer stencil)
    {
        if (this.category != AnimationStateCategory.BASE)
        {
            return false;
        }

        if (stencil.hasPicked() && this.state != null)
        {
            Pair<Form, String> pair = stencil.getPicked();

            if (pair != null)
            {
                return UIReplaysEditorUtils.pickFormWithOffers(context, pair, (form, bone, insert) ->
                {
                    this.pickFormBone(form, bone, insert);
                });
            }
        }

        return false;
    }

    /** The bone the gizmo is on, or {@code null}. */
    public Pair<String, TransformSpace> getBone()
    {
        return this.category != AnimationStateCategory.BASE || this.keyframeEditor == null ? null : this.keyframeEditor.getBone();
    }

    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.category != AnimationStateCategory.BASE || this.keyframeEditor == null)
        {
            return false;
        }

        UIPropTransform transform = UIReplaysEditorUtils.getEditableTransform(this.keyframeEditor);
        GizmoDrag drag = this.buildGizmoDrag(transform, context.getTransition());

        return Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, transform, drag);
    }

    public void pickForm(Form form, String bone)
    {
        this.pickFormBone(form, bone, false);
    }

    private void pickFormBone(Form form, String bone, boolean insert)
    {
        UIReplaysEditorUtils.pickForm(this.keyframeEditor, this.editor, form, bone, insert);
    }

    public GizmoDrag buildGizmoDrag(UIPropTransform transform, float transition)
    {
        if (transform == null || transform.getTransform() == null)
        {
            return null;
        }

        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(this.editor.renderer.camera, this.editor.renderer.area);

        if (drag != null)
        {
            float tick = this.editor.getSamplingTick();

            drag.setGlobalAxes(this.editor.renderer.getSceneAxes());

            Matrix4f posed = new Matrix4f();

            this.editor.renderer.measurePose(() ->
            {
                drag.setJacobian(GizmoDrag.computeTranslateJacobian(
                    transform.getTransform(),
                    () ->
                    {
                        this.editor.applyStateForSampling(tick);

                        Matrix4f origin = this.getOrigin(transition);

                        return origin == null ? new Vector3f() : this.editor.renderer.toSceneMatrix(origin).getTranslation(new Vector3f());
                    }
                ));
                drag.setRotateAxes(GizmoDrag.computeRotateAxes(
                    transform.getTransform(),
                    () ->
                    {
                        this.editor.applyStateForSampling(tick);

                        Matrix4f origin = this.getOriginMatrix(transition);

                        return origin == null ? new Matrix4f() : MatrixStackUtils.stripScale(this.editor.renderer.toSceneMatrix(origin));
                    }
                ));

                this.editor.applyStateForSampling(tick);
                posed.set(this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition)));
            });
            drag.turnToDrawn(this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition)), posed);
            drag.setFrameAxes(
                this.editor.renderer.toSceneMatrix(this.getOriginMatrix(transition)),
                this.editor.renderer.toSceneMatrix(this.getParentOriginMatrix(transition))
            );

            this.editor.applyStateForSampling(tick);
        }

        return drag;
    }

    public Matrix4f getOrigin(float transition)
    {
        return this.getOriginInternal(transition, false);
    }

    public TransformSpace getGizmoSpace()
    {
        return this.keyframeEditor == null ? TransformSpace.LOCAL : this.keyframeEditor.getBoneSpace();
    }

    public Matrix4f getOriginMatrix(float transition)
    {
        return this.getOriginInternal(transition, true);
    }

    public Matrix4f getParentOriginMatrix(float transition)
    {
        return this.getOriginFlavour(transition, TransformSpace.PARENT.placesOnOwnFrame());
    }

    private Matrix4f getOriginInternal(float transition, boolean forceMatrix)
    {
        if (this.keyframeEditor == null)
        {
            return Matrices.EMPTY_4F;
        }

        Pair<String, TransformSpace> bone = this.keyframeEditor.getBone();

        if (bone == null)
        {
            return Matrices.EMPTY_4F;
        }

        return this.getOriginFlavour(transition, forceMatrix || bone.b.placesOnOwnFrame());
    }

    private Matrix4f getOriginFlavour(float transition, boolean ownFrame)
    {
        if (this.keyframeEditor == null)
        {
            return Matrices.EMPTY_4F;
        }

        Pair<String, TransformSpace> bone = this.keyframeEditor.getBone();

        if (bone == null)
        {
            return Matrices.EMPTY_4F;
        }

        Form root = FormUtils.getRoot(this.editor.form);
        MatrixCache map = this.editor.renderer.collectMatrices(root, transition);
        MatrixCacheEntry entry = map.get(bone.a);

        if (entry == null)
        {
            return Matrices.EMPTY_4F;
        }

        Matrix4f matrix = MobBoneFrame.gizmo(root, bone.a, ownFrame ? entry.matrix() : entry.origin());

        return matrix == null ? Matrices.EMPTY_4F : matrix;
    }

    @Override
    public void resize()
    {
        if (this.categoryBar != null && this.categoryBar.isVisible())
        {
            int labelWidth = this.getActiveLabelWidth();

            this.categoryBar.relative(this.toolbar.getContent()).x(0).y(0).w(labelWidth).h(20);
            this.categoryBar.resize();
        }

        super.resize();
    }

    @Override
    public void render(UIContext context)
    {
        if (this.category == AnimationStateCategory.BASE && this.keyframeEditor != null)
        {
            UIPropTransform transform = UIReplaysEditorUtils.getEditableTransform(this.keyframeEditor);

            if (transform != null)
            {
                transform.hotkeyDrag(() ->
                {
                    UIContext current = this.getContext();

                    return this.buildGizmoDrag(transform, current == null ? 0F : current.getTransition());
                });
            }
        }

        this.toolbar.render(context, () -> UIAnimationStateEditor.super.render(context));
    }
}
