package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.ICursor;
import mchorse.bbs_mod.ui.forms.IUIFormList;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.editors.forms.UIAnchorForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIBillboardForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIBlockForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIExtrudedForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIFluidForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIFramebufferForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIItemForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UILabelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UILightForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIMobForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIParticleForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIParticleGroupForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIParticleStreamForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIPathForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIShapeForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIStructureForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UITrailForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIVanillaParticleForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIVideoForm;
import mchorse.bbs_mod.ui.forms.editors.states.keyframes.UIAnimationStateEditor;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class UIFormEditor extends UIElement implements IUIFormList, ICursor
{
    public enum InspectorMode
    {
        FORM,
        /** Body-part props live on the left split; {@link UIFormEditor#setInspectorMode} maps this to {@link #FORM}. */
        @Deprecated
        BODY_PART,
        KEYFRAME
    }

    private static Map<Class, Supplier<UIForm>> panels = new HashMap<>();

    /* Palette for picking a form for body parts */
    public UIFormPalette palette;

    /* Main form editor element */
    public UIElement formEditor;
    public UIPickableFormRenderer renderer;
    public UIForm editor;

    /* States editor */
    public UIElement statesEditor;
    public UIAnimationStateEditor statesKeyframes;
    public UIIcon openStates;
    public UIIcon plause;
    public UIIcon shiftDuration;

    /* Dual sidebars: left outliner tree, right inspector */
    public UIElement rightSidebar;
    public UIFormOutliner outliner;
    public UIDraggable outlinerSplitter;
    public UIDraggable treeResizer;
    public UIDraggable inspectorResizer;
    public float outlinerSplitRatio = 0.5F;
    public UIIcon formModeBtn;
    public UIIcon keyframeModeBtn;
    public UIElement keyframeEditorContainer;
    public UIFormEditorSidebars sidebars;
    private UILabel keyframePlaceholder;
    private InspectorMode inspectorMode = InspectorMode.FORM;

    /* Forms sidebar compatibility reference */
    public UIElement forms;
    public UIForms formsList;
    public UIBodyPartEditor bodyPartEditor;
    public UIIcon bodyPartGizmoIcon;

    /* Sidebar icons */
    public UIElement icons;
    public UIIcon finish;
    public UIIcon toggleSidebar;
    public UIIcon openStateEditor;

    public Form form;

    /** Runs after any value of the edited form changed, so the owner of the document can tell it has unsaved changes. */
    public Runnable onEdited;

    private Consumer<Form> callback;
    public FormEditorBodyPartActions bodyPartActions;
    public FormEditorGizmoController gizmo;
    public FormEditorGizmoToolbar gizmoToolbar;
    public FormEditorStatesController states;
    public FormEditorModelSettingsController modelSettings;
    private UIFormUndoHandler undoHandler;

    static
    {
        register(BillboardForm.class, UIBillboardForm::new);
        register(VideoForm.class, UIVideoForm::new);
        register(ExtrudedForm.class, UIExtrudedForm::new);
        register(LabelForm.class, UILabelForm::new);
        register(ModelForm.class, UIModelForm::new);
        register(ShapeForm.class, UIShapeForm::new);
        register(ParticleForm.class, UIParticleForm::new);
        register(BlockForm.class, UIBlockForm::new);
        register(StructureForm.class, UIStructureForm::new);
        register(ItemForm.class, UIItemForm::new);
        register(AnchorForm.class, UIAnchorForm::new);
        register(PathForm.class, UIPathForm::new);
        register(MobForm.class, UIMobForm::new);
        register(VanillaParticleForm.class, UIVanillaParticleForm::new);
        register(ParticleGroupForm.class, UIParticleGroupForm::new);
        register(ParticleStreamForm.class, UIParticleStreamForm::new);
        register(TrailForm.class, UITrailForm::new);
        register(FramebufferForm.class, UIFramebufferForm::new);
        register(FluidForm.class, UIFluidForm::new);
        register(LightForm.class, UILightForm::new);
    }

    public static void register(Class clazz, Supplier<UIForm> supplier)
    {
        panels.put(clazz, supplier);
    }

    public static UIForm createPanel(Form form)
    {
        if (form == null)
        {
            return null;
        }

        Supplier<UIForm> supplier = null;

        for (Class<?> clazz = form.getClass(); clazz != null && clazz != Object.class; clazz = clazz.getSuperclass())
        {
            supplier = panels.get(clazz);

            if (supplier != null)
            {
                break;
            }
        }

        return supplier == null ? null : supplier.get();
    }

    public UIFormEditor(UIFormPalette palette)
    {
        this.palette = palette;

        this.undoHandler = new UIFormUndoHandler(this);
        this.bodyPartActions = new FormEditorBodyPartActions(this);
        this.gizmo = new FormEditorGizmoController(this);
        this.sidebars = new UIFormEditorSidebars(this);
        this.states = new FormEditorStatesController(this);
        this.modelSettings = new FormEditorModelSettingsController(this);
        this.sidebars.loadSplits();

        this.formModeBtn = new UIIcon(Icons.PROPERTIES, (b) -> this.setInspectorMode(InspectorMode.FORM));
        this.formModeBtn.tooltip(UIKeys.FORMS_EDITOR_FORM, Direction.BOTTOM);
        this.formModeBtn.activePrimary();
        this.formModeBtn.active(true);

        this.keyframeModeBtn = new UIIcon(Icons.GRAPH, (b) -> this.setInspectorMode(InspectorMode.KEYFRAME));
        this.keyframeModeBtn.tooltip(UIKeys.FORMS_EDITOR_KEYFRAME, Direction.BOTTOM);
        this.keyframeModeBtn.activePrimary();
        this.keyframeModeBtn.setEnabled(false);

        UIElement modeSwitch = UI.row(0, this.formModeBtn, this.keyframeModeBtn);

        /* Left column: form tree (top) + body-part props (bottom when a part is selected). */
        this.forms = new UIElement();
        this.forms.relative(this).x(0).w(this.sidebars.getTreeWidth()).minW(160).h(1F);

        this.outliner = new UIFormOutliner(this, this.bodyPartActions.getCopyPasteController(), modeSwitch);
        this.outliner.relative(this.forms).w(1F).h(1F);
        this.formsList = this.outliner.formsList;
        this.bodyPartGizmoIcon = this.outliner.bodyPartGizmoIcon;
        this.outliner.updateBodyPartListButtons();

        this.bodyPartEditor = new UIBodyPartEditor(this);
        this.bodyPartEditor.relative(this.forms).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);
        this.bodyPartEditor.setVisible(false);

        this.outlinerSplitter = this.sidebars.createOutlinerSplitter();
        this.forms.add(this.outliner, this.bodyPartEditor, this.outlinerSplitter);

        /* Right column: form / keyframe inspector only. */
        this.rightSidebar = new UIElement();
        this.rightSidebar.relative(this).x(1F).w(this.sidebars.getInspectorWidth()).minW(180).h(1F).anchorX(1F);

        this.keyframeEditorContainer = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (UIFormEditor.this.keyframePlaceholder != null)
                {
                    UIFormEditor.this.keyframePlaceholder.setVisible(this.getChildren().size() <= 1);
                }

                super.render(context);
            }
        };
        this.keyframeEditorContainer.relative(this.rightSidebar).w(1F).h(1F);
        this.keyframePlaceholder = UI.label(UIKeys.FORMS_EDITOR_KEYFRAME).color(Colors.GRAY);
        this.keyframePlaceholder.relative(this.keyframeEditorContainer).x(0.5F).y(0.5F).anchor(0.5F, 0.5F);
        this.keyframeEditorContainer.add(this.keyframePlaceholder);
        this.keyframeEditorContainer.setVisible(false);

        this.formEditor = new UIElement();
        this.formEditor.relative(this.rightSidebar).w(1F).h(1F);

        this.states.mount();
        this.modelSettings.mount();

        this.renderer = new UIPickableFormRenderer(this);
        this.renderer.updatable();
        this.renderer.full(this);

        /* Space plays and pauses the preview clock, whichever tab is open; the state editor keeps its own play button on the same key */
        this.keys().register(Keys.PLAUSE, () ->
        {
            this.getPreviewClock().toggle();
            UIUtils.playClick();
        }).active(() -> this.isEditing() && !this.statesEditor.isVisible() && !this.modelSettings.isOpen());

        this.finish = new UIIcon(Icons.IN, (b) -> this.palette.exit());
        this.finish.tooltip(UIKeys.FORMS_EDITOR_FINISH, Direction.RIGHT);
        this.toggleSidebar = new UIIcon(() ->
        {
            boolean open = (this.forms != null && this.forms.isVisible())
                || (this.rightSidebar != null && this.rightSidebar.isVisible());

            return open ? Icons.LEFTLOAD : Icons.RIGHTLOAD;
        }, (b) ->
        {
            this.sidebars.toggleSidebar();
            UIFormEditorSidebars.setToggled(!UIFormEditorSidebars.isToggled());
        });
        this.toggleSidebar.tooltip(UIKeys.FORMS_EDITOR_TOGGLE_TREE, Direction.RIGHT);
        this.openStateEditor = new UIIcon(Icons.GALLERY, (b) -> this.toggleStateEditor());
        this.openStateEditor.tooltip(UIKeys.FORMS_EDITOR_STATES_TOGGLE, Direction.RIGHT);
        this.openStateEditor.activePrimary();

        this.icons = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
        this.icons.column(0).vertical().stretch().height(20);
        this.icons.add(this.modelSettings.getIcon(), this.openStateEditor, this.toggleSidebar, this.finish);
        /* Gutter just to the right of the left outliner. */
        this.icons.relative(this.forms).x(1F, 8).y(1F, -8).w(20).h(4 * 20).anchorY(1F);

        UIRenderable sidebarsBackground = this.sidebars.createBackground();

        this.treeResizer = this.sidebars.createTreeResizer();
        this.inspectorResizer = this.sidebars.createInspectorResizer();

        this.gizmoToolbar = new FormEditorGizmoToolbar(this);

        this.forms.add(this.treeResizer);
        this.rightSidebar.add(this.formEditor, this.keyframeEditorContainer, this.inspectorResizer);
        this.add(this.renderer, sidebarsBackground, this.forms, this.rightSidebar, this.statesEditor, this.gizmoToolbar.getRoot(), this.modelSettings.getView(), this.icons);
        this.add(new UIFormEditorUndoKeys(this).full(this));

        this.sidebars.applyInitialVisibility();
        this.states.registerKeys();
        this.sidebars.updateStatesEditorLayout();
        this.setUndoId("form_editor");
    }

    public boolean clickViewport(UIContext context, StencilFormFramebuffer stencil)
    {
        return this.gizmo.clickViewport(context, stencil);
    }

    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        return this.gizmo.startGizmo(context, stencilIndex);
    }

    public boolean isBodyPartGizmoMode()
    {
        return this.gizmo.isBodyPartGizmoMode();
    }

    public void enableFormTransformGizmoFromGeneralPanel()
    {
        this.gizmo.enableFormTransformGizmoFromGeneralPanel();
    }

    public void disableFormTransformGizmo()
    {
        this.gizmo.disableFormTransformGizmo();
    }

    public GizmoDrag buildHotkeyDrag(UIPropTransform transform)
    {
        return this.gizmo.buildHotkeyDrag(transform);
    }

    public void pickFormFromRenderer(Pair<Form, String> pair)
    {
        this.gizmo.pickFormFromRenderer(pair);
    }

    public void refillState()
    {
        this.states.refillState();
    }

    private void pickState(AnimationState state)
    {
        this.states.pickState(state);
    }

    public void updateStatesEditorLayout()
    {
        if (this.sidebars != null)
        {
            this.sidebars.updateStatesEditorLayout();
        }
    }

    private void toggleStateEditor()
    {
        this.states.toggleStateEditor();
    }

    public InspectorMode getInspectorMode()
    {
        return this.inspectorMode;
    }

    /** Discrete undo step for the next value change batch (e.g. modifier key writes). */
    public void markNextUndoUnmergeable()
    {
        if (this.undoHandler != null)
        {
            this.undoHandler.markNextUndoUnmergeable();
        }
    }

    void createFormContextMenu(ContextMenuManager menu)
    {
        this.bodyPartActions.createFormContextMenu(menu);
    }

    void addBodyPart(BodyPart part)
    {
        this.bodyPartActions.addBodyPart(part);
    }

    void removeBodyPart()
    {
        this.bodyPartActions.removeBodyPart();
    }

    public void setInspectorMode(InspectorMode mode)
    {
        /* Body-part props live on the left split; right rail is FORM | KEYFRAME only. */
        if (mode == InspectorMode.BODY_PART)
        {
            mode = InspectorMode.FORM;
        }

        this.inspectorMode = mode;

        boolean isForm = mode == InspectorMode.FORM;
        boolean isKeyframe = mode == InspectorMode.KEYFRAME;

        this.formEditor.setVisible(isForm);

        if (this.keyframeEditorContainer != null)
        {
            this.keyframeEditorContainer.setVisible(isKeyframe);
        }

        if (this.statesKeyframes != null)
        {
            this.statesKeyframes.setKeyframePropertiesVisible(isKeyframe);
        }

        if (this.formModeBtn != null)
        {
            this.formModeBtn.active(isForm);
        }

        if (this.keyframeModeBtn != null)
        {
            this.keyframeModeBtn.active(isKeyframe);
        }

        this.rightSidebar.resize();
    }

    void pickForm(UIForms.FormEntry entry)
    {
        if (entry == null)
        {
            return;
        }

        if (entry.part != null)
        {
            this.bodyPartEditor.setPart(entry.part, entry.form);
            this.bodyPartEditor.setVisible(true);
            this.outlinerSplitter.setVisible(true);
        }
        else
        {
            this.bodyPartEditor.setVisible(false);
            this.outlinerSplitter.setVisible(false);
        }

        this.sidebars.updateLeftSplit();
        this.switchEditor(entry.getForm());

        if (this.outliner != null)
        {
            this.outliner.syncSelectionChrome();
        }
    }


    public void openFormList(Form current, Consumer<Form> callback)
    {
        UIFormEditorList list = new UIFormEditorList(this);

        list.setSelected(current);
        this.callback = callback;

        list.full(this);
        list.resize();
        this.add(list);
    }

    public boolean isEditing()
    {
        return this.form != null;
    }

    public boolean edit(Form form)
    {
        this.form = null;

        if (form == null)
        {
            return false;
        }

        form = FormUtils.copy(form);

        this.setInspectorMode(InspectorMode.FORM);
        this.resetPreviewClock();

        /* A form that plays over time starts playing as the editor opens, so that it is seen at once */
        if (form.playsOnPreviewClock())
        {
            this.getPreviewClock().play();
        }

        if (this.switchEditor(form))
        {
            this.undoHandler.reset();
            this.renderer.getPathTool().stop();

            if (this.statesEditor.isVisible())
            {
                this.toggleStateEditor();
            }

            this.form = form;
            this.form.setId("form");
            this.form.preCallback(this.undoHandler::handlePreValues);

            AnimationState main = form.states.getMain();

            if (main == null)
            {
                main = CollectionUtils.getSafe(form.states.getAllTyped(), 0);
            }

            this.pickState(main);

            if (UIFormEditorSidebars.isToggled() != this.forms.isVisible())
            {
                this.sidebars.toggleSidebar();
            }

            this.palette.accept(form);
            this.renderer.reset();
            this.renderer.form = form;
            this.refreshFormList();
            this.formsList.setIndex(0);

            /* Root form has no body-part — keep the lower half collapsed. */
            this.bodyPartEditor.setVisible(false);
            this.outlinerSplitter.setVisible(false);
            this.sidebars.updateLeftSplit();

            if (this.outliner != null)
            {
                this.outliner.updateBodyPartListButtons();
            }

            this.form.clearStatePlayers();

            /* Last, so that what the setup above touches is not taken for an edit of the user */
            this.form.postCallback((value, flags) ->
            {
                if (this.onEdited != null)
                {
                    this.onEdited.run();
                }
            });

            return true;
        }

        return false;
    }

    public void undo()
    {
        if (this.form != null && this.undoHandler.getUndoManager().undo(this.form))
        {
            UIUtils.playClick();
            this.refreshFormList();
        }
    }

    public void redo()
    {
        if (this.form != null && this.undoHandler.getUndoManager().redo(this.form))
        {
            UIUtils.playClick();
            this.refreshFormList();
        }
    }

    public void refreshFormList()
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        this.formsList.setForm(this.form);
        this.formsList.setCurrentScroll(current);

        if (this.outliner != null)
        {
            this.outliner.updateBodyPartListButtons();
        }
    }

    public boolean switchEditor(Form form)
    {
        UIForm editor = this.createFormPanel(form);

        if (editor == null)
        {
            return false;
        }

        editor.setUndoId("form_panel");

        if (this.editor != null)
        {
            this.editor.removeFromParent();
        }

        this.editor = editor;

        this.formEditor.prepend(this.editor);

        this.editor.setEditor(this);
        this.editor.startEdit(form);
        this.editor.full(this.formEditor).resize();
        this.gizmo.syncTargetToEditor();
        this.refillState();
        this.modelSettings.refresh();

        return true;
    }

    protected UIForm createFormPanel(Form form)
    {
        return createPanel(form);
    }

    public Form finish()
    {
        Form form = this.form;

        this.modelSettings.close();
        this.form.setId("");
        this.form.resetCallbacks();
        this.form.states.cleanUp();
        this.exit();

        this.editor.finishEdit();
        this.editor.removeFromParent();
        this.editor = null;
        this.form = null;
        this.resetPreviewClock();

        return form;
    }

    @Override
    public void exit()
    {
        this.callback = null;

        List<UIFormList> children = this.getChildren(UIFormList.class);

        if (!children.isEmpty())
        {
            children.get(0).removeFromParent();
        }
    }

    @Override
    public void resize()
    {
        this.updateStatesEditorLayout();
        super.resize();
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        if (this.sidebars != null)
        {
            this.sidebars.applySidebarSizing();
        }
    }

    @Override
    public void toggleEditor()
    {}

    @Override
    public void accept(Form form)
    {
        if (this.callback != null)
        {
            this.callback.accept(form);
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putInt("body_part", this.formsList.getIndex());
    }

    @Override
    public void applyAllUndoData(MapType data)
    {
        if (this.editor != null && this.form != null)
        {
            this.switchEditor(this.form);
        }

        super.applyAllUndoData(data);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        /* The palette is still open after the form is left, and what is undone then is not of this editor */
        if (this.form == null)
        {
            return;
        }

        this.refreshFormList();

        UIForms.FormEntry bodyPart = CollectionUtils.getSafe(this.formsList.getList(), data.getInt("body_part"));

        if (bodyPart != null)
        {
            this.formsList.setCurrentScroll(bodyPart);
            this.pickForm(bodyPart);
        }

        this.refillState();
    }

    public void preFormRender(UIContext context, Form form)
    {
        this.states.preFormRender(context, form);
    }

    private void resetPreviewClock()
    {
        this.states.resetPreviewClock();
    }

    public ModifierPreviewClock getPreviewClock()
    {
        return this.states.getPreviewClock();
    }

    public float getPreviewTick(UIContext context)
    {
        return this.states.getPreviewTick(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.undoHandler != null)
        {
            this.undoHandler.submitUndo();
        }

        super.render(context);
    }

    public TransformSpace getGizmoSpace()
    {
        return this.gizmo.getGizmoSpace();
    }

    public Matrix4f getOrigin(float transition)
    {
        return this.gizmo.getOrigin(transition);
    }

    public Matrix4f getOriginMatrix(float transition)
    {
        return this.gizmo.getOriginMatrix(transition);
    }

    public Matrix4f getParentOriginMatrix(float transition)
    {
        return this.gizmo.getParentOriginMatrix(transition);
    }

    public float getCursor(float transition)
    {
        return this.states.getCursor(transition);
    }

    public float getSamplingTick()
    {
        return this.states.getSamplingTick();
    }

    public void applyStateForSampling(float tick)
    {
        this.states.applyStateForSampling(tick);
    }

    @Override
    public int getCursor()
    {
        return this.states.getCursor();
    }

    @Override
    public void setCursor(int tick)
    {
        this.states.setCursor(tick);
    }
}
