package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ik.ControlSnap;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueBoneMarks;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIBendRow;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.MobBoneTree;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UIDataContextMenu;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class UIPoseEditor extends UIElement
{
    private static String lastLimb = "";
    public UIPoseBoneStringList groups;
    public UISearchList<String> groupsSearch;
    public UIPoseBoneFilter boneFilter;
    /** The categories of bones the user made, only when the setting for them is on */
    public UIPoseBoneCategories categories;
    public UITrackpad fix;
    public UIColor color;
    public UIToggle lighting;
    private UIElement appearanceRow;
    /** The eye of the list of bones: shows the bones the model hides, as the tree of the modifiers does */
    public UIIcon hiddenToggle;
    public UIIcon presetsButton;
    private Collection<String> disabledBones;
    private boolean showHidden;
    public UIBoneTexture texture;
    public UIToggle noShading;
    public UIToggle armorOpacity;
    public UIPropTransform transform;

    private String group = "";
    private Pose pose;
    protected Form previewForm;
    protected IModel model;
    protected Map<String, String> flippedParts;

    private int suppressPoseSync;
    private Consumer<String> bonePicked;

    /** The bone that was picked last, in any editor of poses, or an empty string. */
    public static String getLastBone()
    {
        return lastLimb;
    }

    public UIPoseEditor()
    {
        this(BBSSettings.poseBoneMarks, BBSSettings.poseBonesFilterMarked);
    }

    public UIPoseEditor(ValueBoneMarks marks, ValueBoolean onlyMarked)
    {
        this.groups = new UIPoseBoneStringList(this::pickBones);
        this.groups.background();
        this.groups.scroll.cancelScrolling();
        this.groups.context(() ->
        {
            UIDataContextMenu menu = new UIDataContextMenu(PoseManager.INSTANCE, this.group, () -> this.pose.toData(), this::pastePose);
            UIIcon presets = new UIIcon(Icons.POSE, (b) ->
            {
                menu.removeFromParent();
                this.openPresetsOverlay();
            });
            UIIcon flip = new UIIcon(Icons.CONVERT, (b) -> this.flipPose());

            presets.tooltip(UIKeys.OVERLAYS_POSES_OPEN, Direction.TOP);
            flip.tooltip(UIKeys.POSE_CONTEXT_FLIP_POSE, Direction.TOP);
            menu.row.addBefore(menu.copy, presets);
            menu.row.addBefore(menu.save, flip);

            if (this.model != null && this.previewForm instanceof ModelForm form && !ModelIKRuntime.getChains(this.model, form).isEmpty())
            {
                UIIcon snap = new UIIcon(Icons.IK, (b) -> this.snapControls(form));

                snap.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_SNAP_TOOLTIP, Direction.TOP);
                menu.row.addBefore(menu.save, snap);
            }

            return menu;
        });

        this.fix = new UITrackpad((v) -> this.applyFixToSelection(v.floatValue()));
        this.fix.limit(0D, 1D).increment(1D).values(0.1, 0.05D, 0.2D);
        this.fix.tooltip(UIKeys.POSE_CONTEXT_FIX_TOOLTIP);
        this.fix.context((menu) ->
        {
            menu.action(Icons.DOWNLOAD, UIKeys.POSE_CONTEXT_APPLY, () ->
            {
                this.applyChildren((p) -> this.setFix(p, (float) this.fix.getValue()));
            });
        });
        this.color = new UIColor((c) -> this.applyColorToSelection(c));
        this.color.withAlpha();
        this.color.context((menu) ->
        {
            menu.action(Icons.DOWNLOAD, UIKeys.POSE_CONTEXT_APPLY, () ->
            {
                this.applyChildren((p) -> this.setColor(p, this.color.picker.color.getARGBColor()));
            });
        });
        this.lighting = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_LIGHTING, (b) -> this.applyLightingToSelection(b.getValue()));
        this.lighting.h(UIConstants.CONTROL_HEIGHT);
        this.lighting.context((menu) ->
        {
            menu.action(Icons.DOWNLOAD, UIKeys.POSE_CONTEXT_APPLY, () ->
            {
                this.applyChildren((p) -> this.setLighting(p, this.lighting.getValue()));
            });
        });
        this.texture = new UIBoneTexture((link, children) ->
            this.forEachSelectedPose(transform -> this.setTexture(transform, link, children)));
        this.noShading = new UIToggle(UIKeys.FORMS_EDITORS_NOSHADING_SHADERS, (b) -> this.applyNoshadingToSelection(b.getValue()));
        this.noShading.tooltip(UIKeys.FORMS_EDITORS_COLOR_NOSHADING_OPACITY_TOOLTIP);
        this.noShading.h(UIConstants.CONTROL_HEIGHT);
        this.noShading.context((menu) ->
        {
            menu.action(Icons.DOWNLOAD, UIKeys.POSE_CONTEXT_APPLY, () ->
            {
                this.applyChildren((p) -> this.setNoshadingOpacity(p, this.noShading.getValue()));
            });
        });
        this.armorOpacity = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_ARMOR_OPACITY, (b) -> this.applyArmorOpacityToSelection(b.getValue()));
        this.armorOpacity.tooltip(UIKeys.POSE_ARMOR_OPACITY_TOOLTIP);
        this.armorOpacity.h(UIConstants.CONTROL_HEIGHT);
        this.armorOpacity.context((menu) ->
        {
            menu.action(Icons.DOWNLOAD, UIKeys.POSE_CONTEXT_APPLY, () ->
            {
                this.applyChildren((p) -> this.setArmorOpacity(p, this.armorOpacity.getValue()));
            });
        });
        this.transform = this.createTransformEditor();
        this.transform.setModel();
        this.boneFilter = new UIPoseBoneFilter(this.groups, marks, onlyMarked);
        this.groupsSearch = this.boneFilter.search;
        this.presetsButton = new UIIcon(Icons.POSE, (b) -> this.openPresetsOverlay());
        this.presetsButton.tooltip(UIKeys.OVERLAYS_POSES_OPEN);
        this.presetsButton.relative(this.groupsSearch).x(1F, -40).y(0).wh(20, 20);
        this.hiddenToggle = new UIIcon(() -> this.showHidden ? Icons.VISIBLE : Icons.INVISIBLE, (b) -> this.toggleHidden());
        this.hiddenToggle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);
        this.hiddenToggle.relative(this.groupsSearch).x(1F, -60).y(0).wh(20, 20);
        this.groupsSearch.search.w(1F, -40);
        this.groupsSearch.add(this.presetsButton, this.hiddenToggle);

        this.keys().register(Keys.TRANSFORMATIONS_TOGGLE_FIX, this::toggleFix).category(UIKeys.TRANSFORMS_KEYS_CATEGORY);

        this.column().vertical().stretch();
        this.appearanceRow = UI.row(this.color, this.lighting);
        if (BBSSettings.modelBlockCategoriesPanelEnabled.get())
        {
            this.categories = new UIPoseBoneCategories(() -> this.group, () -> this.groups.getCurrent(), this::selectBones, this::selectBone);
            this.add(this.categories);
        }

        this.add(this.groupsSearch, UI.label(UIKeys.POSE_CONTEXT_FIX), this.fix, this.appearanceRow, this.texture, this.noShading.marginTop(4), this.armorOpacity.marginTop(4), this.transform.marginTop(4));
    }

    private void applyChildren(Consumer<PoseTransform> consumer)
    {
        if (this.model == null)
        {
            return;
        }

        for (String bone : this.groups.getCurrent())
        {
            Collection<String> keys = this.model.getAllChildrenKeys(bone);

            for (String key : keys)
            {
                consumer.accept(this.pose.get(key));
            }
        }
    }

    public Pose getPose()
    {
        return this.pose;
    }

    /**
     * First selected bone name (for keyframe paths and legacy callers).
     */
    /** Told the first of the bones that are selected, whenever they change. */
    public void onBonePicked(Consumer<String> bonePicked)
    {
        this.bonePicked = bonePicked;
    }

    public String getGroup()
    {
        return this.groups.getCurrentFirst();
    }

    private void beginSuppressPoseSync()
    {
        this.suppressPoseSync++;
    }

    private void endSuppressPoseSync()
    {
        this.suppressPoseSync--;
    }

    protected void pastePose(MapType data)
    {
        this.restoreSelectionAfter(() -> this.pose.fromData(data));
    }

    private void snapControls(ModelForm form)
    {
        Pose pose = this.pose.copy();

        ControlSnap.apply(this.model, form, pose);
        this.pastePose(pose.toData());
    }

    protected void flipPose()
    {
        this.restoreSelectionAfter(() -> this.pose.flip(this.flippedParts));
    }

    private void restoreSelectionAfter(Runnable action)
    {
        List<String> current = new ArrayList<>(this.groups.getCurrent());

        action.run();
        this.groups.setCurrent(current);
        this.pickBones(this.groups.getCurrent());
    }

    public void setPose(Pose pose, String group)
    {
        this.pose = pose;
        this.group = group;

        if (this.categories != null)
        {
            this.categories.refresh();
        }
    }

    public void setPreviewForm(Form form)
    {
        this.previewForm = form;
    }

    public void openPresetsOverlay()
    {
        UIContext context = this.getContext();

        if (context == null || this.pose == null)
        {
            return;
        }

        UIPosePresetsOverlayPanel.open(
            context,
            this.group,
            this.previewForm,
            () -> this.pose.toData(),
            () -> new ArrayList<>(this.groups.getCurrent()),
            this::pastePose
        );
    }

    public void fillGroups(Collection<String> groups, boolean reset)
    {
        this.model = null;
        this.flippedParts = null;
        this.disabledBones = null;

        this.groups.fillFlat(groups);
        this.updateGroupsState(reset);
    }

    /** The bones of a mob as a tree (see {@link MobBoneTree}), instead of a flat list. */
    public void fillGroupsTree(Collection<String> bones, boolean reset)
    {
        this.model = null;
        this.flippedParts = null;
        this.disabledBones = null;

        this.groups.beginCustomFill();
        MobBoneTree.fill(this.groups, bones, (bone) -> bone, new HashSet<>());
        this.groups.finishCustomFill();
        this.updateGroupsState(reset);
    }

    public void fillGroups(IModel model, Map<String, String> flippedParts, boolean reset)
    {
        this.fillGroups(model, flippedParts, reset, null);
    }

    public void fillGroups(IModel model, Map<String, String> flippedParts, boolean reset, Collection<String> disabledBones)
    {
        this.model = model;
        this.flippedParts = flippedParts;
        this.disabledBones = disabledBones == null || disabledBones.isEmpty() ? null : new ArrayList<>(disabledBones);

        if (model == null)
        {
            this.groups.clear();
            this.updateGroupsState(reset);
            return;
        }

        this.groups.fillBones(model, this.showHidden ? null : disabledBones);
        this.updateGroupsState(reset);
    }

    /** Lists the bones the model hides, or leaves them out again; the selection stays. */
    private void toggleHidden()
    {
        this.showHidden = !this.showHidden;
        this.hiddenToggle.tooltip(this.showHidden ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_HIDE_HIDDEN : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SHOW_HIDDEN);

        if (this.model != null)
        {
            this.groups.fillBones(this.model, this.showHidden ? null : this.disabledBones);
            this.updateGroupsState(false);
        }
    }

    private void updateGroupsState(boolean reset)
    {
        boolean hasBones = !this.groups.getList().isEmpty();
        String preferred = lastLimb;
        this.boneFilter.bind(this.group);

        /* The eye only means something for a model that hides bones */
        boolean hidesBones = this.disabledBones != null;

        this.hiddenToggle.setVisible(hidesBones);
        /* Only the width is set: the next layout of the column applies it (resizing the search alone moved it out of the column) */
        this.groupsSearch.search.w(1F, hidesBones ? -60 : -40);

        this.fix.setVisible(hasBones);
        this.color.setVisible(hasBones);
        this.lighting.setVisible(hasBones);
        this.noShading.setVisible(hasBones);
        this.armorOpacity.setVisible(hasBones);
        this.transform.setVisible(hasBones);
        /* A hidden control still takes its place in the column: the one that is not shown (the texture of a bone, for a mob) is taken out of it */
        boolean showTexture = hasBones && this.model != null;

        this.texture.setVisible(showTexture);

        if (!showTexture && this.texture.getParent() == this)
        {
            this.texture.removeFromParent();
            this.resize();
        }
        else if (showTexture && this.texture.getParent() == null)
        {
            /* Only a texture that is in no layout is put in this column: an owner that arranges the controls itself (the key editor of a
             * pose) keeps it where it placed it, and resizing the editor alone there pushed it below its own place */
            this.addAfter(this.appearanceRow, this.texture);
            this.resize();
        }

        List<String> list = this.groups.getVisibleList();
        int i = Math.max(reset ? 0 : list.indexOf(preferred), 0);

        this.groups.setCurrentScroll(CollectionUtils.getSafe(list, i));
        this.pickBones(this.groups.getCurrent());
    }

    /** Selects all the bones given that the list has, as a selection made by hand would. */
    private void selectBones(List<String> bones)
    {
        List<String> present = new ArrayList<>();

        for (String bone : bones)
        {
            if (this.groups.getList().contains(bone))
            {
                present.add(bone);
            }
        }

        if (present.isEmpty())
        {
            return;
        }

        this.groups.setCurrent(present);
        this.pickBones(this.groups.getCurrent());
    }

    public void selectBone(String bone)
    {
        this.boneFilter.reveal(bone);
        lastLimb = bone;

        this.groups.setCurrentScroll(bone);
        this.pickBones(this.groups.getCurrent());
    }

    /* Subclass overridable methods */

    protected UIPropTransform createTransformEditor()
    {
        return new UIPosePropTransform();
    }

    /**
     * Applies transform edits from the primary bone to the rest of the multi-selection.
     */
    private class UIPosePropTransform extends UIPropTransform
    {
        @Override
        protected void editSecondaryRotation(Consumer<Transform> edit)
        {
            super.editSecondaryRotation(edit);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }

        @Override
        protected void editBend(Consumer<PoseTransform> edit)
        {
            this.preCallback();
            UIPoseEditor.this.forEachSelectedPose(edit);
            this.postCallback();
        }

        UIPosePropTransform()
        {
            this.enableHotkeys();
        }

        @Override
        public void setT(Axis axis, double x, double y, double z)
        {
            super.setT(axis, x, y, z);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }

        @Override
        public void setS(Axis axis, double x, double y, double z)
        {
            super.setS(axis, x, y, z);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }

        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
            super.setR(axis, x, y, z);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }

        @Override
        public void setRQuat(Quaternionf quat)
        {
            super.setRQuat(quat);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }

        @Override
        public void setP(Axis axis, double x, double y, double z)
        {
            super.setP(axis, x, y, z);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }

        @Override
        protected void applyRotationMode(boolean quaternion)
        {
            super.applyRotationMode(quaternion);
            UIPoseEditor.this.syncPoseTransformToSelection();
        }
    }

    protected void pickBone(String bone)
    {
        if (bone == null || bone.isEmpty())
        {
            this.pickBones(Collections.emptyList());
            return;
        }

        this.pickBones(Collections.singletonList(bone));
    }

    protected void pickBones(List<String> bones)
    {
        if (bones == null || bones.isEmpty() || this.pose == null)
        {
            lastLimb = "";
            this.fix.setValue(0F);
            this.transform.setBendJoint(null);
            this.color.setColor(Colors.WHITE);
            this.lighting.setValue(false);
            this.noShading.setValue(false);
            this.armorOpacity.setValue(false);
            this.transform.setTransform(null);
            this.texture.setValue(null);

            return;
        }

        String primary = bones.get(0);

        lastLimb = primary;

        PoseTransform poseTransform = this.pose.get(primary);

        this.fix.setValue(poseTransform.fix);
        this.transform.setBendJoint(UIBendRow.jointOf(this.model, primary));
        this.color.setColor(poseTransform.color.getARGBColor());
        this.lighting.setValue(poseTransform.lighting == 0F);
        this.noShading.setValue(poseTransform.noshadingOpacity);
        this.armorOpacity.setValue(poseTransform.armorOpacity);
        this.transform.setTransform(poseTransform);
        this.texture.setValue(poseTransform);

        if (this.bonePicked != null)
        {
            this.bonePicked.accept(primary);
        }
    }

    private void syncPoseTransformToSelection()
    {
        if (this.suppressPoseSync > 0)
        {
            return;
        }

        List<String> bones = this.groups.getCurrent();

        if (bones.size() <= 1)
        {
            return;
        }

        if (!(this.transform.getTransform() instanceof PoseTransform primary))
        {
            return;
        }

        for (String bone : bones)
        {
            PoseTransform pt = this.pose.get(bone);

            if (pt != primary)
            {
                pt.copy(primary);
            }
        }
    }

    private void forEachSelectedPose(Consumer<PoseTransform> consumer)
    {
        for (String bone : this.groups.getCurrent())
        {
            consumer.accept(this.pose.get(bone));
        }
    }

    private void applyFixToSelection(float value)
    {
        this.forEachSelectedPose((pt) -> this.setFix(pt, value));
        this.fix.setValue(value);
    }

    private void applyColorToSelection(int argb)
    {
        this.forEachSelectedPose((pt) -> this.setColor(pt, argb));
        this.color.setColor(argb);
    }

    private void applyLightingToSelection(boolean value)
    {
        this.forEachSelectedPose((pt) -> this.setLighting(pt, value));
        this.lighting.setValue(value);
    }

    private void applyNoshadingToSelection(boolean value)
    {
        this.forEachSelectedPose((pt) -> this.setNoshadingOpacity(pt, value));
        this.noShading.setValue(value);
    }

    private void applyArmorOpacityToSelection(boolean value)
    {
        this.forEachSelectedPose((pt) -> this.setArmorOpacity(pt, value));
        this.armorOpacity.setValue(value);
    }

    private void toggleFix()
    {
        if (this.groups.getCurrent().isEmpty())
        {
            return;
        }

        float next = this.fix.getValue() >= 0.5F ? 0F : 1F;

        this.applyFixToSelection(next);
    }

    protected void setFix(PoseTransform transform, float value)
    {
        transform.fix = value;
    }

    protected void setColor(PoseTransform transform, int value)
    {
        transform.color.set(value);
    }

    protected void setLighting(PoseTransform poseTransform, boolean value)
    {
        poseTransform.lighting = value ? 0F : 1F;
    }

    protected void setTexture(PoseTransform transform, Link texture, boolean children)
    {
        transform.texture = LinkUtils.copy(texture);
        transform.textureChildren = children;
    }

    protected void setNoshadingOpacity(PoseTransform poseTransform, boolean value)
    {
        poseTransform.noshadingOpacity = value;
    }

    protected void setArmorOpacity(PoseTransform poseTransform, boolean value)
    {
        poseTransform.armorOpacity = value;
    }
}
