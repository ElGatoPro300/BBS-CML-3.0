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
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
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
        FORM, BODY_PART, KEYFRAME
    }

    private static Map<Class, Supplier<UIForm>> panels = new HashMap<>();

    private static float treeWidth = 0.2F;
    private static boolean TOGGLED = true;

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

    /* Right Sidebar (Blender-style Outliner + Inspector) */
    public UIElement rightSidebar;
    public UIElement outliner;
    public UIElement outlinerHeader;
    public UIDraggable outlinerSplitter;
    public float outlinerSplitRatio = 0.35F;
    public UIIcon formModeBtn;
    public UIIcon bodyPartModeBtn;
    public UIIcon keyframeModeBtn;
    public UIElement keyframeEditorContainer;
    private UILabel keyframePlaceholder;
    private InspectorMode inspectorMode = InspectorMode.FORM;

    /* Forms sidebar compatibility reference */
    public UIElement forms;
    public UIForms formsList;
    public UIBodyPartEditor bodyPartEditor;
    public UIIcon bodyPartGizmoIcon;
    private boolean bodyPartGizmo;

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
                UIForms.FormEntry current = this.formsList.getCurrentFirst();

                return current != null && current.part != null;
            })
            .canPaste(() ->
            {
                UIForms.FormEntry current = this.formsList.getCurrentFirst();

                return current != null && current.getForm() != null;
            });

        /* Right sidebar (Container for Outliner and Inspector) */
        this.rightSidebar = new UIElement();
        this.rightSidebar.relative(this).x(1F).w(treeWidth).minW(180).h(1F).anchorX(1F);
        this.forms = this.rightSidebar;

        /* Outliner zone (Top) */
        this.outliner = new UIElement();
        this.outliner.relative(this.rightSidebar).w(1F).h(this.outlinerSplitRatio);

        UIIcon addPart = new UIIcon(Icons.ADD, (b) ->
        {
            UIForms.FormEntry current = this.formsList.getCurrentFirst();

            if (current != null && current.getForm() != null)
            {
                this.addBodyPart(new BodyPart(""));
            }
        });
        addPart.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_ADD, Direction.BOTTOM);

        this.bodyPartGizmoIcon = new UIIcon(Icons.ALL_DIRECTIONS, (b) ->
        {
            this.bodyPartGizmo = !this.bodyPartGizmo;
            b.active(this.bodyPartGizmo);
        });
        this.bodyPartGizmoIcon.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);
        this.bodyPartGizmoIcon.active(this.bodyPartGizmo);
        this.bodyPartGizmoIcon.tooltip(UIKeys.FORMS_EDITOR_BODY_PART_GIZMO, Direction.BOTTOM);
        this.bodyPartGizmoIcon.keys().register(Keys.FORMS_TOGGLE_BODY_PART_GIZMO, this.bodyPartGizmoIcon::clickItself);
        this.bodyPartGizmoIcon.setEnabled(false);

        this.formModeBtn = new UIIcon(Icons.PROPERTIES, (b) -> this.setInspectorMode(InspectorMode.FORM));
        this.formModeBtn.tooltip(UIKeys.FORMS_EDITOR_FORM, Direction.BOTTOM);
        this.formModeBtn.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);
        this.formModeBtn.active(true);

        this.bodyPartModeBtn = new UIIcon(Icons.LIMB, (b) -> this.setInspectorMode(InspectorMode.BODY_PART));
        this.bodyPartModeBtn.tooltip(UIKeys.FORMS_EDITOR_BODY_PART, Direction.BOTTOM);
        this.bodyPartModeBtn.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);
        this.bodyPartModeBtn.setEnabled(false);

        this.keyframeModeBtn = new UIIcon(Icons.GRAPH, (b) -> this.setInspectorMode(InspectorMode.KEYFRAME));
        this.keyframeModeBtn.tooltip(UIKeys.FORMS_EDITOR_KEYFRAME, Direction.BOTTOM);
        this.keyframeModeBtn.activeBackground(Colors.A50 | Colors.A100 | Colors.BLUE);
        this.keyframeModeBtn.setEnabled(false);

        this.outlinerHeader = new UIElement()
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
                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
        this.outlinerHeader.relative(this.outliner).w(1F).h(20);

        addPart.relative(this.outlinerHeader).x(0).y(0).w(20).h(20);
        this.bodyPartGizmoIcon.relative(this.outlinerHeader).x(20).y(0).w(20).h(20);

        UIElement modeSwitch = UI.row(0, this.formModeBtn, this.bodyPartModeBtn, this.keyframeModeBtn);
        modeSwitch.relative(this.outlinerHeader).x(1F).y(0).w(60).h(20).anchorX(1F);

        this.outlinerHeader.add(addPart, this.bodyPartGizmoIcon, modeSwitch);

        this.formsList = new UIForms((l) ->
        {
            if (!l.isEmpty())
            {
                this.pickForm(l.get(0));
            }
        });
        this.formsList.relative(this.outliner).y(20).w(1F).h(1F, -20);
        this.formsList.context(this::createFormContextMenu);
        this.formsList.keys().register(Keys.COPY, () -> this.copyPasteController.copy())
            .inside().label(UIKeys.FORMS_EDITOR_CONTEXT_COPY).active(this.copyPasteController::canCopy);
        this.formsList.keys().register(Keys.PASTE, () -> this.copyPasteController.paste(0, 0))
            .inside().label(UIKeys.FORMS_EDITOR_CONTEXT_PASTE).active(this.copyPasteController::canPaste);
        this.formsList.keys().register(Keys.DELETE, this::removeBodyPart)
            .inside().label(UIKeys.FORMS_EDITOR_CONTEXT_REMOVE)
            .active(() ->
            {
                UIForms.FormEntry current = this.formsList.getCurrentFirst();
                return current != null && current.part != null;
            });

        this.bodyPartEditor = new UIBodyPartEditor(this);
        this.bodyPartEditor.relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);
        this.bodyPartEditor.setVisible(false);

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
        this.keyframeEditorContainer.relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);
        this.keyframePlaceholder = UI.label(UIKeys.FORMS_EDITOR_KEYFRAME).color(Colors.GRAY);
        this.keyframePlaceholder.relative(this.keyframeEditorContainer).x(0.5F).y(0.5F).anchor(0.5F, 0.5F);
        this.keyframeEditorContainer.add(this.keyframePlaceholder);
        this.keyframeEditorContainer.setVisible(false);

        this.outliner.add(this.outlinerHeader, this.formsList);

        /* Outliner horizontal splitter */
        this.outlinerSplitter = new UIDraggable((context) ->
        {
            int diff = context.mouseY - this.rightSidebar.area.y;
            float f = diff / (float) this.rightSidebar.area.h;

            this.outlinerSplitRatio = MathUtils.clamp(f, 0.15F, 0.85F);
            this.updateSidebarSplit();
        });
        this.outlinerSplitter.rendering((context) ->
        {
            int mx = this.outlinerSplitter.area.mx();
            int my = this.outlinerSplitter.area.my();

            context.batcher.box(mx - 15, my, mx + 15, my + 1, Colors.A50 | Colors.WHITE);
        });
        this.outlinerSplitter.hoverOnly().relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(6).anchor(0F, 0.5F);

        /* Inspector zone (Bottom) */
        this.formEditor = new UIElement();
        this.formEditor.relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);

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
        this.toggleSidebar = new UIIcon(() -> (this.rightSidebar != null && this.rightSidebar.isVisible()) ? Icons.RIGHTLOAD : Icons.LEFTLOAD, (b) ->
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
        this.icons.relative(this).x(8).y(1F, -8).w(20).h(3 * 20).anchorY(1F);

        UIRenderable background = new UIRenderable((context) ->
        {
            if (this.rightSidebar.isVisible())
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.rightSidebar.area);
                }
                else
                {
                    this.rightSidebar.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.ex(), this.rightSidebar.area.y + 1, outline);
                context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.x + 1, this.rightSidebar.area.ey(), outline);
                int sy = this.outliner.area.ey();
                context.batcher.box(this.rightSidebar.area.x, sy, this.rightSidebar.area.ex(), sy + 1, outline);
            }
        });

        UIDraggable draggable = new UIDraggable((context) ->
        {
            int diff = this.area.ex() - context.mouseX;
            float f = diff / (float) this.area.w;

            treeWidth = MathUtils.clamp(f, 0.15F, 0.55F);

            this.rightSidebar.w(treeWidth).resize();
            this.updateStatesEditorLayout();
            this.resize();
        });
        draggable.hoverOnly().rendering((context) -> {});
        draggable.relative(this.rightSidebar).x(0F).y(0F).w(6).h(1F).anchor(0.5F, 0F);

        this.rightSidebar.add(background, this.outliner, this.outlinerSplitter, this.formEditor, this.bodyPartEditor, this.keyframeEditorContainer, draggable);
        this.add(this.renderer, this.rightSidebar, this.statesEditor, this.icons);
        this.add(new UIFormEditorUndoKeys(this).full(this));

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

        return this.bodyPartGizmo && current != null && current.part != null && current.getForm() != null;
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

        this.statesEditor.resetFlex().relative(this).x(0).y(1F).h(vSize).anchorY(1F);

        if (this.rightSidebar != null && this.rightSidebar.isVisible())
        {
            this.statesEditor.wTo(this.rightSidebar.area);
        }
        else
        {
            this.statesEditor.w(1F);
        }

        if (this.icons != null)
        {
            this.icons.post(null);

            if (this.statesEditor.isVisible())
            {
                this.icons.row(0);
                this.icons.relative(this).x(8).y(1F - vSize, -8).w(3 * 20).h(20).anchorY(1F);
            }
            else
            {
                this.icons.column(0).vertical().stretch().height(20);
                this.icons.relative(this).x(8).y(1F, -8).w(20).h(3 * 20).anchorY(1F);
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
        this.rightSidebar.toggleVisible();
        this.updateStatesEditorLayout();
        this.resize();
    }

    private void createFormContextMenu(ContextMenuManager menu)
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

    private void addBodyPart(BodyPart part)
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

    private void removeBodyPart()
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
        this.inspectorMode = mode;

        boolean isForm = mode == InspectorMode.FORM;
        boolean isBodyPart = mode == InspectorMode.BODY_PART;
        boolean isKeyframe = mode == InspectorMode.KEYFRAME;

        this.formEditor.setVisible(isForm);
        this.bodyPartEditor.setVisible(isBodyPart);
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

        if (this.bodyPartModeBtn != null)
        {
            this.bodyPartModeBtn.active(isBodyPart);
        }

        if (this.keyframeModeBtn != null)
        {
            this.keyframeModeBtn.active(isKeyframe);
        }

        this.rightSidebar.resize();
    }

    private void pickForm(UIForms.FormEntry entry)
    {
        if (entry == null)
        {
            return;
        }

        boolean hasPart = entry.part != null;

        if (this.bodyPartGizmoIcon != null)
        {
            this.bodyPartGizmoIcon.setEnabled(hasPart && entry.getForm() != null);
        }

        if (hasPart)
        {
            this.bodyPartEditor.setPart(entry.part, entry.form);
            this.bodyPartModeBtn.setEnabled(true);
        }
        else
        {
            this.bodyPartModeBtn.setEnabled(false);

            if (this.inspectorMode == InspectorMode.BODY_PART)
            {
                this.setInspectorMode(InspectorMode.FORM);
            }
        }

        this.switchEditor(entry.getForm());
    }

    private void updateSidebarSplit()
    {
        this.outliner.h(this.outlinerSplitRatio);
        this.outlinerSplitter.y(this.outlinerSplitRatio);
        this.formEditor.y(this.outlinerSplitRatio).h(1F - this.outlinerSplitRatio);
        this.bodyPartEditor.y(this.outlinerSplitRatio).h(1F - this.outlinerSplitRatio);
        if (this.keyframeEditorContainer != null)
        {
            this.keyframeEditorContainer.y(this.outlinerSplitRatio).h(1F - this.outlinerSplitRatio);
        }

        this.rightSidebar.resize();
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

            this.form.clearStatePlayers();

            return true;
        }

        return false;
    }

    public void undo()
    {
        if (this.form != null && this.undoHandler.getUndoManager().undo(this.form)) UIUtils.playClick();
    }

    public void redo()
    {
        if (this.form != null && this.undoHandler.getUndoManager().redo(this.form)) UIUtils.playClick();
    }

    public void refreshFormList()
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        this.formsList.setForm(this.form);
        this.formsList.setCurrentScroll(current);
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
        EditorSidebarSizing.apply(this, this.rightSidebar, 180);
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

                float stateTick = this.cursor + (this.playing ? context.getTransition() : 0);

                state.properties.applyProperties(form, stateTick);
                form.modifierPlayback.set(
                    ModifierKeyframeContext.ANIMATION_STATE,
                    state.modifierKeyframes,
                    stateTick
                );
            }
        }
        else if (form != null)
        {
            /* Offline form editor: animate from form defaults on the render pose copy. */
            form.modifierPlayback.set(
                ModifierKeyframeContext.FORM_DEFAULTS,
                null,
                tick + context.getTransition()
            );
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
            this.renderer.form.modifierPlayback.set(
                ModifierKeyframeContext.ANIMATION_STATE,
                state.modifierKeyframes,
                tick
            );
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
