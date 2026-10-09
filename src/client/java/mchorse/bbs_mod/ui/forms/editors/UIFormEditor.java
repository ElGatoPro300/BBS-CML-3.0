package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.BodyPartManager;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.ICursor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.forms.IUIFormList;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.editors.forms.UIAnchorForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIBillboardForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIBlockForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIExtrudedForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIFramebufferForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIItemForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UILabelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIMobForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIParticleForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIStructureForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UITrailForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIVanillaParticleForm;
import mchorse.bbs_mod.ui.forms.editors.states.UIAnimationStatesOverlayPanel;
import mchorse.bbs_mod.ui.forms.editors.states.keyframes.UIAnimationStateEditor;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.ui.forms.editors.utils.UISetupFaceOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.ui.utils.resizers.layout.EditorSidebarSizing;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.presets.PresetManager;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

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

    private static final String SPLIT_TREE_WIDTH = "form_editor.tree_width";
    private static final String SPLIT_INSPECTOR_WIDTH = "form_editor.inspector_width";
    private static final String SPLIT_OUTLINER = "form_editor.outliner_split";

    private static boolean TOGGLED = true;

    private float treeWidth = 0.22F;
    private float inspectorWidth = 0.22F;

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

    private Consumer<Form> callback;
    private UICopyPasteController copyPasteController;
    private UIFormUndoHandler undoHandler;

    private int lastTick;
    private int cursor;
    private boolean playing;

    static
    {
        register(BillboardForm.class, UIBillboardForm::new);
        register(ExtrudedForm.class, UIExtrudedForm::new);
        register(LabelForm.class, UILabelForm::new);
        register(ModelForm.class, UIModelForm::new);
        register(ParticleForm.class, UIParticleForm::new);
        register(BlockForm.class, UIBlockForm::new);
        register(StructureForm.class, UIStructureForm::new);
        register(ItemForm.class, UIItemForm::new);
        register(AnchorForm.class, UIAnchorForm::new);
        register(MobForm.class, UIMobForm::new);
        register(VanillaParticleForm.class, UIVanillaParticleForm::new);
        register(TrailForm.class, UITrailForm::new);
        register(FramebufferForm.class, UIFramebufferForm::new);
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
        this.copyPasteController = new UICopyPasteController(PresetManager.BODY_PARTS, "_FormEditorBodyPart")
            .supplier(this::copyBodyPart)
            .consumer(this::pasteBodyPart)
            .canCopy(() ->
            {
                /* formsList is wired after UIFormOutliner construction; guard ctor chrome updates. */
                if (this.formsList == null)
                {
                    return false;
                }

                UIForms.FormEntry current = this.formsList.getCurrentFirst();

                return current != null && current.part != null;
            })
            .canPaste(() ->
            {
                if (this.formsList == null)
                {
                    return false;
                }

                UIForms.FormEntry current = this.formsList.getCurrentFirst();

                return current != null && current.getForm() != null;
            });

        this.loadSidebarSplits();

        this.formModeBtn = new UIIcon(Icons.PROPERTIES, (b) -> this.setInspectorMode(InspectorMode.FORM));
        this.formModeBtn.tooltip(UIKeys.FORMS_EDITOR_FORM, Direction.BOTTOM);
        this.formModeBtn.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);
        this.formModeBtn.active(true);

        this.keyframeModeBtn = new UIIcon(Icons.GRAPH, (b) -> this.setInspectorMode(InspectorMode.KEYFRAME));
        this.keyframeModeBtn.tooltip(UIKeys.FORMS_EDITOR_KEYFRAME, Direction.BOTTOM);
        this.keyframeModeBtn.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);
        this.keyframeModeBtn.setEnabled(false);

        UIElement modeSwitch = UI.row(0, this.formModeBtn, this.keyframeModeBtn);

        /* Left column: form tree (top) + body-part props (bottom when a part is selected). */
        this.forms = new UIElement();
        this.forms.relative(this).x(0).w(this.treeWidth).minW(160).h(1F);

        this.outliner = new UIFormOutliner(this, this.copyPasteController, modeSwitch);
        this.outliner.relative(this.forms).w(1F).h(1F);
        this.formsList = this.outliner.formsList;
        this.bodyPartGizmoIcon = this.outliner.bodyPartGizmoIcon;
        this.outliner.updateBodyPartListButtons();

        this.bodyPartEditor = new UIBodyPartEditor(this);
        this.bodyPartEditor.relative(this.forms).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);
        this.bodyPartEditor.setVisible(false);

        this.outlinerSplitter = new UIDraggable((context) ->
        {
            int diff = context.mouseY - this.forms.area.y;
            float f = diff / (float) this.forms.area.h;

            this.outlinerSplitRatio = MathUtils.clamp(f, 0.2F, 0.8F);
            this.updateLeftSplit();
        });
        this.outlinerSplitter.rendering((context) ->
        {
            float alpha = (this.outlinerSplitter.isDragging() || this.outlinerSplitter.area.isInside(context)) ? 0.75F : 0.45F;
            int color = Colors.setA(BBSSettings.primaryColor.get(), alpha);

            context.batcher.box(this.outlinerSplitter.area.x, this.outlinerSplitter.area.y + 2, this.outlinerSplitter.area.ex(), this.outlinerSplitter.area.ey() - 2, color);
        }).dragEnd(() -> this.persistSplit(SPLIT_OUTLINER, this.outlinerSplitRatio));
        this.outlinerSplitter.relative(this.forms).y(this.outlinerSplitRatio).w(1F).h(6).anchor(0F, 0.5F);
        this.outlinerSplitter.setVisible(false);

        this.forms.add(this.outliner, this.bodyPartEditor, this.outlinerSplitter);

        /* Right column: form / keyframe inspector only. */
        this.rightSidebar = new UIElement();
        this.rightSidebar.relative(this).x(1F).w(this.inspectorWidth).minW(180).h(1F).anchorX(1F);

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

        this.statesEditor = new UIElement()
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

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + 1, outline);
                context.batcher.box(this.area.x + 20, this.area.y, this.area.x + 21, this.area.ey(), outline);

                super.render(context);
            }
        };
        this.statesEditor.setVisible(false);

        this.openStates = new UIIcon(Icons.MORE, (b) ->
        {
            UIAnimationStatesOverlayPanel panel = new UIAnimationStatesOverlayPanel(this.form.states, this.statesKeyframes.getState(), (state) -> this.pickState(state));

            panel.setUndoId("animation_states_overlay_panel");
            UIOverlay.addOverlay(this.getContext(), panel, 280, 0.5F).eventPropagataion(EventPropagation.PASS);
        });
        this.openStates.relative(this.statesEditor).x(0).y(1).w(20).h(20);
        this.openStates.tooltip(UIKeys.FORMS_EDITOR_STATES_OPEN, Direction.RIGHT);
        this.plause = new UIIcon(() -> this.playing ? Icons.PAUSE : Icons.PLAY, (b) -> this.plause());
        this.plause.relative(this.statesEditor).x(0).y(21).w(20).h(20);
        this.plause.tooltip(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE, Direction.RIGHT);
        this.shiftDuration = new UIIcon(Icons.SHIFT_TO, (b) ->
        {
            AnimationState state = this.statesKeyframes.getState();

            if (state != null)
            {
                state.duration.set(this.cursor);
            }
        });
        this.shiftDuration.relative(this.statesEditor).x(0).y(41).w(20).h(20);
        this.shiftDuration.tooltip(UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT_DURATION, Direction.RIGHT);
        this.shiftDuration.keys().register(Keys.CLIP_SHIFT, () -> this.shiftDuration.clickItself());

        this.statesKeyframes = new UIAnimationStateEditor(this);
        this.statesKeyframes.relative(this.statesEditor).x(21).y(1).w(1F, -21).h(1F, -1);

        this.statesEditor.add(this.openStates, this.plause, this.shiftDuration, this.statesKeyframes);

        this.renderer = new UIPickableFormRenderer(this);
        this.renderer.updatable();
        this.renderer.full(this);

        this.finish = new UIIcon(Icons.IN, (b) -> this.palette.exit());
        this.finish.tooltip(UIKeys.FORMS_EDITOR_FINISH, Direction.RIGHT);
        this.toggleSidebar = new UIIcon(() ->
        {
            boolean open = (this.forms != null && this.forms.isVisible())
                || (this.rightSidebar != null && this.rightSidebar.isVisible());

            return open ? Icons.LEFTLOAD : Icons.RIGHTLOAD;
        }, (b) ->
        {
            this.toggleSidebar();

            TOGGLED = !TOGGLED;
        });
        this.toggleSidebar.tooltip(UIKeys.FORMS_EDITOR_TOGGLE_TREE, Direction.RIGHT);
        this.openStateEditor = new UIIcon(Icons.GALLERY, (b) -> this.toggleStateEditor());
        this.openStateEditor.tooltip(UIKeys.FORMS_EDITOR_STATES_TOGGLE, Direction.RIGHT);
        this.openStateEditor.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);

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
        this.icons.add(this.openStateEditor, this.toggleSidebar, this.finish);
        /* Gutter just to the right of the left outliner. */
        this.icons.relative(this.forms).x(1F, 8).y(1F, -8).w(20).h(3 * 20).anchorY(1F);

        UIRenderable sidebarsBackground = new UIRenderable((context) ->
        {
            int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

            if (this.forms.isVisible())
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.forms.area);
                }
                else
                {
                    this.forms.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.forms.area.ex() - 1, this.forms.area.y, this.forms.area.ex(), this.forms.area.ey(), outline);
            }

            if (this.rightSidebar.isVisible())
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.rightSidebar.area);
                }
                else
                {
                    this.rightSidebar.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.x + 1, this.rightSidebar.area.ey(), outline);
            }
        });

        this.treeResizer = new UIDraggable((context) ->
        {
            int diff = context.mouseX - this.forms.area.x;
            float f = diff / (float) this.area.w;

            this.treeWidth = MathUtils.clamp(f, 0.12F, 0.4F);
            this.forms.w(this.treeWidth).resize();
            this.updateLeftSplit();
            this.updateStatesEditorLayout();
            this.resize();
        }).dragEnd(() -> this.persistSplit(SPLIT_TREE_WIDTH, this.treeWidth));
        this.treeResizer.relative(this.forms).x(1F).y(0.5F).w(6).h(40).anchor(0.5F, 0.5F);

        this.inspectorResizer = new UIDraggable((context) ->
        {
            int diff = this.area.ex() - context.mouseX;
            float f = diff / (float) this.area.w;

            this.inspectorWidth = MathUtils.clamp(f, 0.15F, 0.45F);
            this.rightSidebar.w(this.inspectorWidth).resize();
            this.updateStatesEditorLayout();
            this.resize();
        }).dragEnd(() -> this.persistSplit(SPLIT_INSPECTOR_WIDTH, this.inspectorWidth));
        this.inspectorResizer.relative(this.rightSidebar).x(0F).y(0.5F).w(6).h(40).anchor(0.5F, 0.5F);

        this.forms.add(this.treeResizer);
        this.rightSidebar.add(this.formEditor, this.keyframeEditorContainer, this.inspectorResizer);
        this.add(this.renderer, sidebarsBackground, this.forms, this.rightSidebar, this.statesEditor, this.icons);
        this.add(new UIFormEditorUndoKeys(this).full(this));

        if (!TOGGLED)
        {
            this.forms.setVisible(false);
            this.rightSidebar.setVisible(false);
        }

        this.keys().register(Keys.FORMS_OPEN_STATES_EDITOR, () ->
        {
            if (!this.statesEditor.isVisible())
            {
                this.toggleStateEditor();
            }

            if (!UIOverlay.has(this.getContext()))
            {
                this.openStates.clickItself();
            }
        });
        this.plause.keys().register(Keys.PLAUSE, () ->
        {
            this.plause();
            UIUtils.playClick();
        });

        this.updateStatesEditorLayout();
        this.setUndoId("form_editor");
    }

    public boolean clickViewport(UIContext context, StencilFormFramebuffer stencil)
    {
        if (this.renderer.getGizmoInteraction().mouseClicked(context))
        {
            return true;
        }

        if (this.statesEditor.isVisible() && this.statesKeyframes.clickViewport(context, stencil))
        {
            return true;
        }
        else if (stencil.hasPicked() && context.mouseButton == 0)
        {
            Pair<Form, String> pair = stencil.getPicked();

            if (pair != null)
            {
                this.pickFormFromRenderer(pair);

                return true;
            }
        }

        return false;
    }

    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.statesEditor.isVisible())
        {
            return this.statesKeyframes.startGizmo(context, stencilIndex);
        }

        UIPropTransform transform = this.isBodyPartGizmoMode() ? this.bodyPartEditor.transform : (this.editor == null ? null : this.editor.getEditableTransform());
        GizmoDrag drag = this.buildGizmoDrag(transform, context.getTransition());

        return Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, transform, drag);
    }

    public boolean isBodyPartGizmoMode()
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        return this.outliner != null && this.outliner.isBodyPartGizmo()
            && current != null && current.part != null && current.getForm() != null;
    }

    private GizmoDrag buildGizmoDrag(UIPropTransform transform, float transition)
    {
        if (transform == null || transform.getTransform() == null)
        {
            return null;
        }

        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(this.renderer.camera, this.renderer.area);

        if (drag != null)
        {
            drag.setGlobalAxes(this.renderer.getSceneAxes());
            drag.setJacobian(GizmoDrag.computeTranslateJacobian(
                transform.getTransform(),
                () ->
                {
                    Matrix4f origin = this.getOrigin(transition);

                    return origin == null ? new Vector3f() : this.renderer.toSceneMatrix(origin).getTranslation(new Vector3f());
                }
            ));
            drag.setRotateAxes(GizmoDrag.computeRotateAxes(
                transform.getTransform(),
                () ->
                {
                    Matrix4f origin = this.getOriginMatrix(transition);

                    return origin == null ? new Matrix4f() : MatrixStackUtils.stripScale(this.renderer.toSceneMatrix(origin));
                }
            ));
            drag.setAdditiveRotationBase(this.poseRotationBase(transform, transition));
            drag.setFrameAxes(
                this.renderer.toSceneMatrix(this.getOriginMatrix(transition)),
                this.renderer.toSceneMatrix(this.getParentOriginMatrix(transition))
            );
        }

        return drag;
    }

    private Vector3f poseRotationBase(UIPropTransform transform, float transition)
    {
        if (this.isBodyPartGizmoMode() || this.statesEditor.isVisible() || this.editor == null)
        {
            return null;
        }

        return this.editor.poseRotationBase(transform, transition);
    }

    public GizmoDrag buildHotkeyDrag(UIPropTransform transform)
    {
        UIContext context = this.getContext();

        return this.buildGizmoDrag(transform, context == null ? 0F : context.getTransition());
    }

    public void pickFormFromRenderer(Pair<Form, String> pair)
    {
        if (Window.isCtrlPressed() && !pair.b.isEmpty()) this.bodyPartEditor.pickBone(pair);
        else if (Window.isAltPressed()) UIReplaysEditorUtils.offerAdjacent(this.getContext(), pair.a, pair.b, (bone) -> this.pickFormBone(pair.a, bone));
        else if (Window.isShiftPressed()) UIReplaysEditorUtils.offerHierarchy(this.getContext(), pair.a, pair.b, (bone) -> this.pickFormBone(pair.a, bone));
        else this.pickFormBone(pair.a, pair.b);
    }

    private void pickFormBone(Form form, String bone)
    {
        this.formsList.setCurrentForm(form);
        this.pickForm(this.formsList.getCurrentFirst());

        if (!bone.isEmpty())
        {
            this.editor.pickBone(bone);
        }
    }

    public void refillState()
    {
        if (this.statesKeyframes.getState() != null)
        {
            this.pickState(this.statesKeyframes.getState());
        }
    }

    private void pickState(AnimationState state)
    {
        this.statesKeyframes.setState(state);
    }

    private void plause()
    {
        this.playing = !this.playing;
    }

    public void updateStatesEditorLayout()
    {
        if (this.statesEditor == null)
        {
            return;
        }

        float vSize = BBSSettings.editorLayoutSettings.getStateEditorSizeV();
        boolean leftOpen = this.forms != null && this.forms.isVisible();
        boolean rightOpen = this.rightSidebar != null && this.rightSidebar.isVisible();
        int leftInset = leftOpen ? Math.max(0, this.forms.area.ex() - this.area.x) : 0;

        this.statesEditor.resetFlex().relative(this).x(leftInset).y(1F).h(vSize).anchorY(1F);

        if (rightOpen)
        {
            this.statesEditor.wTo(this.rightSidebar.area);
        }
        else
        {
            this.statesEditor.w(1F, -leftInset);
        }

        if (this.icons != null)
        {
            this.icons.post(null);

            if (this.statesEditor.isVisible())
            {
                this.icons.row(0);
                this.icons.relative(this.forms).x(1F, 8).y(1F - vSize, -8).w(3 * 20).h(20).anchorY(1F);
            }
            else
            {
                this.icons.column(0).vertical().stretch().height(20);
                this.icons.relative(this.forms).x(1F, 8).y(1F, -8).w(20).h(3 * 20).anchorY(1F);
            }

            this.icons.resize();
        }

        if (this.keyframeModeBtn != null)
        {
            this.keyframeModeBtn.setEnabled(this.statesEditor.isVisible());

            if (!this.statesEditor.isVisible() && this.inspectorMode == InspectorMode.KEYFRAME)
            {
                this.setInspectorMode(InspectorMode.FORM);
            }
        }

        if (this.openStateEditor != null)
        {
            this.openStateEditor.active(this.statesEditor.isVisible());
        }
    }

    private void toggleStateEditor()
    {
        this.statesEditor.toggleVisible();
        this.updateStatesEditorLayout();
        this.resize();
    }

    private void toggleSidebar()
    {
        boolean visible = !(this.forms.isVisible() || this.rightSidebar.isVisible());

        this.forms.setVisible(visible);
        this.rightSidebar.setVisible(visible);
        this.updateStatesEditorLayout();
        this.resize();
    }

    private void loadSidebarSplits()
    {
        if (BBSSettings.editorLayoutSettings == null)
        {
            return;
        }

        this.treeWidth = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_TREE_WIDTH, this.treeWidth), 0.12F, 0.4F);
        this.inspectorWidth = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_INSPECTOR_WIDTH, this.inspectorWidth), 0.15F, 0.45F);
        this.outlinerSplitRatio = MathUtils.clamp(BBSSettings.editorLayoutSettings.getSplitSize(SPLIT_OUTLINER, this.outlinerSplitRatio), 0.15F, 0.85F);
    }

    private void persistSplit(String key, float value)
    {
        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setSplitSize(key, value);
        }
    }

    void createFormContextMenu(ContextMenuManager menu)
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        if (current == null)
        {
            return;
        }

        menu.custom(new UIPresetContextMenu(this.copyPasteController)
            .labels(UIKeys.FORMS_EDITOR_CONTEXT_COPY, UIKeys.FORMS_EDITOR_CONTEXT_PASTE));

        if (current.getForm() != null)
        {
            menu.action(Icons.ADD, UIKeys.FORMS_EDITOR_CONTEXT_ADD, () -> this.addBodyPart(new BodyPart("")));
        }

        if (current.part != null)
        {
            if (current.getForm() instanceof FramebufferForm framebuffer && current.form instanceof ModelForm parent)
            {
                menu.action(Icons.CAMERA, UIKeys.FORMS_EDITOR_CONTEXT_SETUP_FACE, () ->
                {
                    UIOverlay.addOverlay(this.getContext(), new UISetupFaceOverlayPanel((model, offset) -> this.setupFace(framebuffer, parent, model, offset)), 240, 170);
                });
            }

            menu.action(Icons.REMOVE, UIKeys.FORMS_EDITOR_CONTEXT_REMOVE, this::removeBodyPart);

            List<BodyPart> all = current.part.getManager().getAllTyped();

            if (all.size() > 1)
            {
                int index = all.indexOf(current.part);

                if (index > 0) menu.action(Icons.ARROW_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () -> this.moveBodyPart(current, -1));
                if (index < all.size() - 1) menu.action(Icons.ARROW_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () -> this.moveBodyPart(current, 1));
            }
        }
    }

    /**
     * Fill a framebuffer form with the pieces a face is made of: the parent model's own texture
     * as a flat billboard, its face square erased from the parent so the framebuffer shows
     * through, and a rig for the eyes on top of it.
     */
    private void setupFace(FramebufferForm framebuffer, ModelForm parent, String model, double verticalOffset)
    {
        BaseValue.edit(parent, (v) ->
        {
            BillboardForm face = new BillboardForm();
            ModelForm eyes = new ModelForm();
            BodyPart facePart = new BodyPart("");
            BodyPart eyesPart = new BodyPart("");

            face.texture.set(parent.texture.get());

            if (face.texture.get() == null)
            {
                ModelInstance parentModel = ModelFormRenderer.getModel(parent);

                if (parentModel != null)
                {
                    face.texture.set(parentModel.texture);
                }
            }

            Link texture = face.texture.get();
            Vector4f crop = new Vector4f(8F, 8F, 48F, 48F);

            if (texture != null)
            {
                Texture skin = BBSModClient.getTextures().getTexture(texture);
                int textureScale = 1;

                if (skin.width >= 64 && skin.width % 64 == 0)
                {
                    textureScale = skin.width / 64;
                    crop.set(8F * textureScale, 8F * textureScale, skin.width - 16F * textureScale, skin.height - 16F * textureScale);
                }

                MultiLink multi = texture instanceof MultiLink existing ? (MultiLink) existing.copy() : new MultiLink();

                if (!(texture instanceof MultiLink))
                {
                    multi.children.add(new FilteredLink(texture));
                }

                FilteredLink erase = new FilteredLink(Link.assets("textures/pixel.png"));

                erase.erase = true;
                erase.shiftX = 8 * textureScale;
                erase.shiftY = 8 * textureScale;
                erase.scale = 8F * textureScale;
                multi.children.add(erase);
                multi.recalculateId();
                parent.texture.set(multi);
            }

            face.resizeCrop.set(true);
            face.crop.set(crop);
            facePart.setForm(face);
            facePart.transform.get().translate.set(0F, -0.5F, 0F);

            eyes.model.set(model);
            eyesPart.setForm(eyes);
            eyesPart.transform.get().translate.set(0F, (float) (-1D + verticalOffset / 8D), -0.495F);
            eyesPart.transform.get().scale.set(2F);

            framebuffer.transform.get().translate.set(0F, 0.5F, 0.25F);
            framebuffer.parts.addBodyPart(facePart);
            framebuffer.parts.addBodyPart(eyesPart);
        });

        this.refreshFormList();
        this.switchEditor(framebuffer);
        this.refillState();
    }

    private void moveBodyPart(UIForms.FormEntry current, int direction)
    {
        BodyPartManager manager = current.part.getManager();
        List<BodyPart> all = manager.getAllTyped();
        int index = all.indexOf(current.part);
        int newIndex = MathUtils.clamp(index + direction, 0, all.size() - 1);

        if (newIndex != index)
        {
            manager.moveBodyPart(current.part, newIndex);
            this.formsList.setForm(this.form);

            UIForms.FormEntry selection = null;

            for (UIForms.FormEntry entry : this.formsList.getList())
            {
                if (entry.part == current.part)
                {
                    selection = entry;

                    break;
                }
            }

            if (selection != null)
            {
                this.formsList.setCurrentScroll(selection);
                this.pickForm(selection);
            }
        }

        this.refillState();
    }

    void addBodyPart(BodyPart part)
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        current.getForm().parts.addBodyPart(part);
        this.refreshFormList();
    }

    private MapType copyBodyPart()
    {
        return this.formsList.getCurrentFirst().part.toData().asMap();
    }

    private void pasteBodyPart(MapType data, int mouseX, int mouseY)
    {
        BodyPart part = new BodyPart("");

        part.fromData(data);
        this.addBodyPart(part);
        this.refillState();
    }

    void removeBodyPart()
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        if (current == null || current.part == null)
        {
            return;
        }

        int index = this.formsList.getIndex();
        current.form.parts.removeBodyPart(current.part);
        this.refreshFormList();
        this.formsList.setIndex(Math.max(0, index - 1));
        UIForms.FormEntry next = this.formsList.getCurrentFirst();
        if (next != null)
        {
            this.pickForm(next);
        }
        this.refillState();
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

        if (this.statesKeyframes != null && this.statesKeyframes.keyframeEditor != null)
        {
            this.statesKeyframes.keyframeEditor.setPropertiesVisible(isKeyframe);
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

        this.updateLeftSplit();
        this.switchEditor(entry.getForm());

        if (this.outliner != null)
        {
            this.outliner.syncSelectionChrome();
        }
    }

    /**
     * When a body part is selected, tree / body share {@link #outlinerSplitRatio};
     * otherwise the outliner fills the left rail.
     */
    private void updateLeftSplit()
    {
        boolean showBody = this.bodyPartEditor != null && this.bodyPartEditor.isVisible();

        if (showBody)
        {
            this.outliner.h(this.outlinerSplitRatio);
            this.outlinerSplitter.y(this.outlinerSplitRatio).setVisible(true);
            this.bodyPartEditor.y(this.outlinerSplitRatio).h(1F - this.outlinerSplitRatio);
        }
        else
        {
            this.outliner.h(1F);

            if (this.outlinerSplitter != null)
            {
                this.outlinerSplitter.setVisible(false);
            }
        }

        this.forms.resize();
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

        if (this.switchEditor(form))
        {
            this.undoHandler.reset();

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

            if (TOGGLED != this.forms.isVisible())
            {
                this.toggleSidebar();
            }

            this.palette.accept(form);
            this.renderer.reset();
            this.renderer.form = form;
            this.refreshFormList();
            this.formsList.setIndex(0);

            /* Root form has no body-part — keep the lower half collapsed. */
            this.bodyPartEditor.setVisible(false);
            this.outlinerSplitter.setVisible(false);
            this.updateLeftSplit();

            if (this.outliner != null)
            {
                this.outliner.updateBodyPartListButtons();
            }

            this.form.clearStatePlayers();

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
        UIForm editor = createPanel(form);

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
        this.refillState();

        return true;
    }

    public Form finish()
    {
        Form form = this.form;

        this.form.setId("");
        this.form.resetCallbacks();
        this.form.states.cleanUp();
        this.exit();

        this.editor.finishEdit();
        this.editor.removeFromParent();
        this.editor = null;
        this.form = null;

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

        if (this.forms != null)
        {
            EditorSidebarSizing.apply(this, this.forms, 160);
        }

        if (this.rightSidebar != null)
        {
            EditorSidebarSizing.apply(this, this.rightSidebar, 180);
        }

        this.updateStatesEditorLayout();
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
        int tick = (int) context.getTick();

        if (this.statesEditor.isVisible())
        {
            AnimationState state = this.statesKeyframes.getState();

            if (state != null)
            {
                if (this.playing)
                {
                    if (tick != this.lastTick)
                    {
                        this.cursor += 1;
                    }

                    if (this.cursor >= state.duration.get())
                    {
                        this.playing = false;
                        this.cursor = 0;
                    }
                }

                state.properties.applyProperties(form, this.cursor + (this.playing ? context.getTransition() : 0));
            }
        }

        this.lastTick = tick;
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
        if (this.statesEditor.isVisible())
        {
            return this.statesKeyframes.getGizmoSpace();
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.bodyPartEditor.transform.getSpace();
        }

        return this.editor == null ? TransformSpace.LOCAL : this.editor.getGizmoSpace();
    }

    public Matrix4f getOrigin(float transition)
    {
        if (this.statesEditor.isVisible())
        {
            return this.statesKeyframes.getOrigin(transition);
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor == null ? null : this.editor.getBodyPartGizmoOrigin(transition, this.bodyPartEditor.transform.getSpace());
        }

        return this.editor == null ? null : this.editor.getOrigin(transition);
    }

    public Matrix4f getOriginMatrix(float transition)
    {
        if (this.statesEditor.isVisible())
        {
            return this.statesKeyframes.getOriginMatrix(transition);
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor == null ? null : this.editor.getBodyPartGizmoOrigin(transition, TransformSpace.LOCAL);
        }

        return this.editor == null ? null : this.editor.getOriginMatrix(transition);
    }

    public Matrix4f getParentOriginMatrix(float transition)
    {
        if (this.statesEditor.isVisible())
        {
            return this.statesKeyframes.getParentOriginMatrix(transition);
        }

        if (this.isBodyPartGizmoMode())
        {
            return this.editor == null ? null : this.editor.getBodyPartGizmoOrigin(transition, TransformSpace.PARENT);
        }

        return this.editor == null ? null : this.editor.getParentOriginMatrix(transition);
    }

    public float getCursor(float transition)
    {
        return this.cursor + (this.playing ? transition : 0F);
    }

    public float getSamplingTick()
    {
        UIContext context = this.getContext();

        return this.getCursor(context == null ? 0F : context.getTransition());
    }

    public void applyStateForSampling(float tick)
    {
        if (!this.statesEditor.isVisible())
        {
            return;
        }

        AnimationState state = this.statesKeyframes.getState();

        if (state != null && this.renderer.form != null)
        {
            state.properties.applyProperties(this.renderer.form, tick);
        }
    }

    @Override
    public int getCursor()
    {
        return this.cursor;
    }

    @Override
    public void setCursor(int tick)
    {
        this.cursor = tick;
    }
}
