package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.renderers.mob.MobBoneFrame;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.ui.ModifierFamilyUi;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.editors.FormEditorGizmoController.GizmoTarget;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.UIGizmoHotkeys;
import mchorse.bbs_mod.ui.forms.editors.panels.ModifierFormTabs;
import mchorse.bbs_mod.ui.forms.editors.panels.UIBoneListFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIGeneralFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModifiersFormPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIPanelBase;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.BoneSelection;
import mchorse.bbs_mod.ui.utils.IBoneSelectionHost;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public abstract class UIForm <T extends Form> extends UIPanelBase<UIFormPanel<T>> implements IBoneSelectionHost
{
    private static final List<Consumer<UIForm<?>>> EXTENSIONS = new ArrayList<>();

    public UIFormEditor editor;

    public T form;
    public UIFormPanel<T> defaultPanel;
    public UIGeneralFormPanel generalPanel;

    private UIPropTransform general;
    private ModifierFormTabs modifierTabs;

    private final BoneSelection boneSelection = new BoneSelection();
    /** The panels are being told about a bone: what they answer is not a pick. */
    private boolean sharingBone;

    public static void registerPanelExtension(Consumer<UIForm<?>> extension)
    {
        if (extension != null)
        {
            EXTENSIONS.add(Objects.requireNonNull(extension));
        }
    }

    public UIForm()
    {
        super(Direction.LEFT);

        for (Consumer<UIForm<?>> extension : EXTENSIONS)
        {
            extension.accept(this);
        }

        this.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, this::cyclePanels);

        UIGizmoHotkeys hotkeys = new UIGizmoHotkeys(this);

        hotkeys.full(this);
        this.add(hotkeys);
    }

    /**
     * Form-level (General) transform the gizmo edits when TARGET is FORM.
     * Forms with a pose editor expose pose separately (see {@link UIModelForm#getPoseGizmoTransform()}).
     */
    public UIPropTransform getEditableTransform()
    {
        return this.general;
    }

    @Override
    public void setPanel(UIFormPanel<T> panel)
    {
        if (this.modifierTabs != null)
        {
            this.modifierTabs.opened(panel);
        }

        super.setPanel(panel);

        if (this.editor != null)
        {
            if (panel == this.generalPanel)
            {
                this.editor.enableFormTransformGizmoFromGeneralPanel();
            }
            else if ((panel == this.defaultPanel || panel instanceof UIBoneListFormPanel) && this.getPoseGizmoTransform() != null)
            {
                this.editor.disableFormTransformGizmo();
            }
        }
    }

    /**
     * The pose editor this form edits bones through, or null when the form has no skeleton.
     */
    public UIPoseEditor getPoseEditor()
    {
        return null;
    }

    /** Pose transform shared by all form editors that expose a skeleton. */
    public UIPropTransform getPoseGizmoTransform()
    {
        UIPoseEditor poseEditor = this.getPoseEditor();

        return poseEditor == null ? null : poseEditor.transform;
    }

    /** Opens the panel that another form has open, when this one has it: the same kind of panel, or the tab of the same family of the stack. */
    public void openPanelOf(UIForm<?> other)
    {
        ModifierFamily family = other.modifierTabs == null ? null : other.modifierTabs.familyOf(other.view);
        UIFormPanel tab = family == null || this.modifierTabs == null ? null : this.modifierTabs.get(family);

        if (tab != null)
        {
            this.setPanel(tab);

            return;
        }

        Class<?> type = other.view.getClass();

        for (UIFormPanel<T> panel : this.panels)
        {
            if (panel.getClass() == type)
            {
                this.setPanel(panel);

                return;
            }
        }
    }

    /** The path the gizmo sits on: the selected bone, or the form itself when there is none. */
    protected String bonePath()
    {
        UIPoseEditor poseEditor = this.getPoseEditor();
        String bone = poseEditor == null ? null : poseEditor.groups.getCurrentFirst();
        String path = FormUtils.getPath(this.form);

        return bone == null || bone.isEmpty() ? path : StringUtils.combinePaths(path, bone);
    }

    private void cyclePanels()
    {
        int index = this.panels.indexOf(this.view);
        int newIndex = MathUtils.cycler(index + (Window.isShiftPressed() ? -1 : 1), this.panels);

        this.setPanel(this.panels.get(newIndex));
        UIUtils.playClick();
    }

    public Matrix4f getOrigin(float transition)
    {
        return this.getOrigin(transition, this.bonePath(), this.getGizmoSpace());
    }

    /** The space the gizmo should be drawn in (the active panel's transform space). */
    public TransformSpace getGizmoSpace()
    {
        UIPoseEditor poseEditor = this.getPoseEditor();

        if (poseEditor != null)
        {
            return poseEditor.transform.getSpace();
        }

        return this.generalPanel != null ? this.generalPanel.transform.getSpace() : TransformSpace.LOCAL;
    }

    /**
     * Always the bone's FULL local matrix (its own rotation included), whatever the
     * picker says. Required by sampling helpers for axis extraction.
     */
    public Matrix4f getOriginMatrix(float transition)
    {
        return this.getOrigin(transition, this.bonePath(), TransformSpace.LOCAL);
    }

    /**
     * Always the ORIGIN flavour, the frame before the edited thing's own rotation.
     */
    public Matrix4f getParentOriginMatrix(float transition)
    {
        return this.getOrigin(transition, this.bonePath(), TransformSpace.PARENT);
    }

    /**
     * Origin for the body part gizmo mode: the edited form's OWN root frame.
     */
    public Matrix4f getBodyPartGizmoOrigin(float transition, TransformSpace space)
    {
        return this.getOrigin(transition, FormUtils.getPath(this.form), space);
    }

    /**
     * The frame's placement matrix: its own for LOCAL, the origin flavour for every other.
     */
    protected Matrix4f getOrigin(float transition, String path, TransformSpace space)
    {
        Form root = FormUtils.getRoot(this.form);
        MatrixCache map = this.editor.renderer.collectMatrices(root, transition);
        Matrix4f matrix = MobBoneFrame.gizmo(root, path, space.placesOnOwnFrame() ? map.get(path).matrix() : map.get(path).origin());

        return matrix == null ? Matrices.EMPTY_4F : matrix;
    }

    /**
     * The bone's evaluated channel rotation (radians).
     */
    protected Vector3f getEvaluatedRotation(float transition, String path)
    {
        Form root = FormUtils.getRoot(this.form);

        return this.editor.renderer.collectMatrices(root, transition).get(path).evaluatedRotation();
    }

    /**
     * The additive euler base under the pose editor's channels for the picked bone.
     */
    public Vector3f poseRotationBase(UIPropTransform transform, float transition)
    {
        UIPoseEditor poseEditor = this.getPoseEditor();

        if (poseEditor == null || transform != poseEditor.transform || !(this.form instanceof IPosedForm posedForm))
        {
            return null;
        }

        String bone = poseEditor.groups.getCurrentFirst();

        if (bone == null)
        {
            return null;
        }

        return FormUtils.additivePoseRotationBase(posedForm.getPose(), bone, this.getEvaluatedRotation(transition, this.bonePath()));
    }

    protected void registerDefaultPanels()
    {
        UIGeneralFormPanel panel = new UIGeneralFormPanel(this);

        this.registerPanel(panel, UIKeys.FORMS_EDITORS_GENERAL, Icons.GEAR);

        this.generalPanel = panel;
        this.general = panel.transform;
        this.general.hotkeyDrag(() -> this.editor == null ? null : this.editor.buildHotkeyDrag(this.general));

        if (ModifiersFeatures.isAnyEnabled())
        {
            this.modifierTabs = new ModifierFormTabs(this);
        }

        for (ModifierFamily family : ModifierFamily.values())
        {
            if (ModifiersFeatures.isEnabled(family))
            {
                UIFormPanel tab = family == ModifierFamily.CONSTRAINT ? this.createConstraintsPanel() : new UIModifiersFormPanel(this);

                this.registerPanel(tab, ModifierFamilyUi.title(family), ModifierFamilyUi.icon(family));
                this.modifierTabs.register(family, tab);
            }
        }
    }

    /** The tab of the constraints; the stack goes on top of what it has. */
    protected UIFormPanel createConstraintsPanel()
    {
        return new UIModifiersFormPanel(this);
    }

    public void setEditor(UIFormEditor editor)
    {
        this.editor = editor;
    }

    public void startEdit(T form)
    {
        this.form = form;
        this.sharingBone = true;

        for (UIFormPanel<T> panel : this.panels)
        {
            panel.startEdit(form);
        }

        if (this.modifierTabs != null)
        {
            this.modifierTabs.startEdit(form);
        }

        this.sharingBone = false;

        this.editWhileHidden(this.general);
        this.editWhileHidden(this.getPoseGizmoTransform());
        this.setPanel(this.defaultPanel);

        if (this.getPoseEditor() != null)
        {
            this.selectBone(this.getPoseEditor().getGroup(), this.defaultPanel);
        }
    }

    public void finishEdit()
    {
        for (UIFormPanel<T> panel : this.panels)
        {
            panel.finishEdit();
        }
    }

    private void editWhileHidden(UIPropTransform transform)
    {
        if (transform != null)
        {
            transform.setStand(this);
        }
    }

    @Override
    public BoneSelection getBoneSelection()
    {
        return this.boneSelection;
    }

    /** Makes a bone the one that every panel edits. */
    public void pickBone(String bone)
    {
        this.selectBone(bone, null);
    }

    /** @param source the panel where the bone was picked, which shows it already, or {@code null} */
    public void selectBone(String bone, UIFormPanel<?> source)
    {
        if (this.sharingBone || bone == null || bone.isEmpty())
        {
            return;
        }

        this.boneSelection.set(bone);
        this.sharingBone = true;

        for (UIFormPanel<T> panel : this.panels)
        {
            if (panel != source)
            {
                panel.pickBone(bone);
            }
        }

        this.sharingBone = false;
    }

    @Override
    protected void renderBackground(UIContext context, int x, int y, int w, int h)
    {
        Area area = new Area(x, y, w, h);
        int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            area.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.box(x, y, x + w, y + 1, outline);
        context.batcher.box(x, y, x + 1, y + h, outline);
        context.batcher.box(x + w - 1, y, x + w, y + h, outline);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putInt("panel", this.panels.indexOf(this.view));
        data.putDouble("scroll", this.view.options.scroll.getScroll());
        UIPoseEditor pose = this.getPoseEditor();
        if (pose != null && pose.getGroup() != null) data.putString("pose_bone", pose.getGroup());
        if (this.editor != null) data.putBool("gizmo_form", this.editor.gizmo.isGizmoTargetingFormTransform());
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        this.setPanel(this.panels.get(data.getInt("panel")));
        this.view.options.scroll.setScroll(data.getDouble("scroll"));
        if (data.has("pose_bone")) this.pickBone(data.getString("pose_bone"));
        if (this.editor != null && data.has("gizmo_form")) this.editor.gizmo.setGizmoTarget(data.getBool("gizmo_form") ? GizmoTarget.FORM : GizmoTarget.POSE);
    }
}
