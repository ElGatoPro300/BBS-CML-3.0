package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.curves.TransformKeys;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class UIPoseKeyframeFactory extends UIKeyframeFactory<Pose>
{
    public UIPoseFactoryEditor poseEditor;

    public UIPoseKeyframeFactory(Keyframe<Pose> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.poseEditor = new UIPoseFactoryEditor(editor, keyframe);

        UIKeyframeSheet sheet = editor != null && editor.getGraph() != null ? editor.getGraph().getSheet(keyframe) : null;
        boolean filled = false;

        if (sheet != null && sheet.property != null)
        {
            Form form = FormUtils.getForm(sheet.property);

            if (form instanceof ModelForm modelForm)
            {
                ModelInstance model = ModelFormRenderer.getModel(modelForm);

                if (model != null)
                {
                    this.poseEditor.setPreviewForm(modelForm);
                    this.poseEditor.setPose(keyframe.getValue(), model.poseGroup);
                    this.poseEditor.fillGroups(model.model, model.flippedParts, false, model.getEffectiveDisabledBones());
                    filled = true;
                }
            }
            else if (form instanceof MobForm mobForm)
            {
                List<String> bones = FormUtilsClient.getRenderer(mobForm).getBones();

                this.poseEditor.setPreviewForm(mobForm);
                this.poseEditor.setPose(keyframe.getValue(), mobForm.mobID.get());
                this.poseEditor.fillGroupsTree(bones, false);
                /* The colour of a bone is drawn (a mob is drawn bone by bone for it); its lighting is not */
                this.poseEditor.lighting.setVisible(false);
                filled = true;
            }
        }

        if (!filled)
        {
            this.poseEditor.setPose(keyframe.getValue(), "");

            if (keyframe != null && keyframe.getValue() != null && keyframe.getValue().transforms != null)
            {
                this.poseEditor.fillGroups(new ArrayList<>(keyframe.getValue().transforms.keySet()), false);
            }
        }

        if (sheet != null && editor.isEditing())
        {
            this.showGraphBone(editor.transformChannels.getBone());
        }

        this.scroll.add(this.poseEditor);
    }

    /** The controls are of the bone whose curve is drawn, or the numbers would be of something else than what is being moved. */
    private void showGraphBone(String bone)
    {
        if (this.poseEditor.groups.getList().contains(bone))
        {
            this.poseEditor.selectBone(bone);
        }
    }

    /** The colour and lighting row; the lighting a mob lacks leaves the colour alone in it. */
    private UIElement poseColorRow()
    {
        return this.poseEditor.lighting.isVisible() ? UI.row(this.poseEditor.color, this.poseEditor.lighting) : UI.row(this.poseEditor.color);
    }

    /** The controls of the selected bone; the texture a mob lacks leaves no empty place in the column. */
    private UIElement[] poseControls()
    {
        List<UIElement> controls = new ArrayList<>();

        controls.add(this.poseEditor.transform);
        controls.add(UI.label(UIKeys.POSE_CONTEXT_FIX));
        controls.add(this.poseEditor.fix);

        controls.add(this.poseColorRow());

        if (this.poseEditor.texture.isVisible())
        {
            controls.add(this.poseEditor.texture);
        }


        if (this.poseEditor.noShading.isVisible())
        {
            controls.add(this.poseEditor.noShading.marginTop(4));
        }

        controls.add(this.poseEditor.armorOpacity.marginTop(4));

        return controls.toArray(new UIElement[0]);
    }

    /** The widgets of the editor of the pose: the ones of the selected bone, with the search of the groups first when they are shown. */
    protected UIElement[] poseWidgets(boolean groups)
    {
        UIElement[] controls = this.poseControls();

        if (!groups)
        {
            return controls;
        }

        UIElement[] all = new UIElement[controls.length + 1];

        all[0] = this.poseEditor.groupsSearch;
        System.arraycopy(controls, 0, all, 1, controls.length);

        return all;
    }

    @Override
    public void resize()
    {
        this.poseEditor.removeAll();

        if (this.getFlex().getW() > 240)
        {
            int headerHeight = this.scroll.getChildren(UIElement.class).getFirst().getFlex().getH();
            int padding = Math.max(UIConstants.SCROLL_PADDING, 4);
            int availableHeight = this.getFlex().getH() - headerHeight - UIConstants.MARGIN - padding * 2;

            int bodyHeight = Math.max(UIConstants.LIST_ITEM_HEIGHT + 20, availableHeight);

            this.poseEditor.groupsSearch.h(bodyHeight);
            this.poseEditor.add(UI.row(
                UI.scrollView(this.poseWidgets(false)).h(bodyHeight),
                this.poseEditor.groupsSearch
            ));
        }
        else
        {
            this.poseEditor.groupsSearch.h(UIConstants.LIST_ITEM_HEIGHT * 6 + 20);
            this.poseEditor.add(this.poseWidgets(true));
        }

        /* Ew... */
        for (UIElement child : this.scroll.getChildren(UIElement.class))
        {
            child.noCulling();
        }

        super.resize();
    }

    public static class UIPoseFactoryEditor extends UIPoseEditor
    {
        private UIKeyframes editor;
        private Keyframe<Pose> keyframe;

        public static void apply(UIKeyframes editor, Keyframe keyframe, Consumer<Pose> consumer)
        {
            if (editor.posePending.edit(keyframe, consumer))
            {
                return;
            }

            boolean edited = false;

            for (UIKeyframeSheet sheet : editor.getGraph().getSheets())
            {
                if (sheet.channel.getFactory() != keyframe.getFactory()) continue;

                for (Keyframe kf : sheet.selection.getSelected())
                {
                    if (kf.getValue() instanceof Pose pose)
                    {
                        edited |= kf == keyframe;
                        kf.preNotify();
                        TransformKeys.edit(kf, consumer);
                        kf.postNotify();
                    }
                }
            }

            /* The keyframe the controls show is always edited, even when the selection holds others: the setters work on its values */
            if (!edited && keyframe.getValue() instanceof Pose pose)
            {
                keyframe.preNotify();
                TransformKeys.edit(keyframe, consumer);
                keyframe.postNotify();
            }
        }

        public static void apply(UIKeyframes editor, Keyframe keyframe, String group, Consumer<PoseTransform> consumer)
        {
            apply(editor, keyframe, (pose) -> consumer.accept(pose.get(group)));
        }

        /**
         * Applies the consumer to each named bone on every selected keyframe pose (one keyframe notify round).
         */
        public static void apply(UIKeyframes editor, Keyframe keyframe, List<String> boneNames, Consumer<PoseTransform> consumer)
        {
            if (boneNames == null || boneNames.isEmpty())
            {
                return;
            }

            apply(editor, keyframe, (pose) ->
            {
                for (String bone : boneNames)
                {
                    consumer.accept(pose.get(bone));
                }
            });
        }

        public UIPoseFactoryEditor(UIKeyframes editor, Keyframe<Pose> keyframe)
        {
            super();

            this.editor = editor;
            this.keyframe = keyframe;

            ((UIPoseTransforms) this.transform).setKeyframe(this);
        }

        private String getGroup(PoseTransform transform)
        {
            return CollectionUtils.getKey(this.getPose().transforms, transform);
        }

        @Override
        protected UIPropTransform createTransformEditor()
        {
            return new UIPoseTransforms().enableHotkeys();
        }

        @Override
        protected void pastePose(MapType data)
        {
            List<String> current = new ArrayList<>(this.groups.getCurrent());

            apply(this.editor, this.keyframe, (pose) -> pose.fromData(data));
            this.groups.setCurrent(current);
            this.pickBones(this.groups.getCurrent());
        }

        @Override
        protected void flipPose()
        {
            List<String> current = new ArrayList<>(this.groups.getCurrent());

            apply(this.editor, this.keyframe, (pose) -> pose.flip(this.flippedParts));
            this.groups.setCurrent(current);
            this.pickBones(this.groups.getCurrent());
        }

        @Override
        protected void setTexture(PoseTransform transform, Link texture, boolean children)
        {
            apply(this.editor, this.keyframe, this.getGroup(transform), poseT ->
            {
                poseT.texture = LinkUtils.copy(texture);
                poseT.textureChildren = children;
            });
        }

        @Override
        protected void setFix(PoseTransform transform, float value)
        {
            apply(this.editor, this.keyframe, this.getGroup(transform), (poseT) -> poseT.fix = value);
        }

        @Override
        protected void setColor(PoseTransform transform, int value)
        {
            apply(this.editor, this.keyframe, this.getGroup(transform), (poseT) -> poseT.color.set(value));
        }

        @Override
        protected void setLighting(PoseTransform poseTransform, boolean value)
        {
            apply(this.editor, this.keyframe, this.getGroup(poseTransform), (poseT) -> poseT.lighting = value ? 0F : 1F);
        }

        @Override
        protected void setNoshadingOpacity(PoseTransform poseTransform, boolean value)
        {
            apply(this.editor, this.keyframe, this.getGroup(poseTransform), (poseT) -> poseT.noshadingOpacity = value);
        }

        @Override
        protected void setArmorOpacity(PoseTransform poseTransform, boolean value)
        {
            apply(this.editor, this.keyframe, this.getGroup(poseTransform), (poseT) -> poseT.armorOpacity = value);
        }
    }

    public static class UIPoseTransforms extends UIPropTransform
    {
        private UIPoseFactoryEditor editor;

        public void setKeyframe(UIPoseFactoryEditor editor)
        {
            this.editor = editor;
        }

        /**
         * With realtime keyframes on, moving the values while the cursor is on another tick than the keyframe
         * makes a keyframe at the cursor, from the pose as it is interpolated there, and goes on with it.
         */
        private void checkRealtimeKeyframe()
        {
            if (!BBSSettings.realtimeKeyframes.get() || this.editor.keyframe == null)
            {
                return;
            }

            UIFilmPanel film = this.editor.getParent(UIFilmPanel.class);

            if (film == null)
            {
                return;
            }

            int cursor = film.getCursor();
            Keyframe<Pose> current = this.editor.keyframe;

            if (Math.abs(current.getTick() - cursor) < 0.0001F)
            {
                return;
            }

            UIKeyframeSheet sheet = this.editor.editor.getGraph().getSheet(current);

            if (sheet == null)
            {
                return;
            }

            List<String> bones = new ArrayList<>(this.editor.groups.getCurrent());
            int index = sheet.channel.insert(cursor, (Pose) sheet.channel.interpolate(cursor));
            Keyframe<Pose> created = (Keyframe<Pose>) sheet.channel.get(index);

            if (created == null)
            {
                return;
            }

            this.editor.keyframe = created;
            this.editor.setPose(created.getValue(), this.editor.getGroup());
            this.editor.groups.setCurrent(bones);

            /* The controls work out their change from the transform they hold: it has to be the one of the new keyframe */
            if (!bones.isEmpty())
            {
                PoseTransform transform = created.getValue().get(bones.get(0));

                if (transform != null)
                {
                    this.setTransform(transform);
                }
            }

            sheet.selection.clear();
            sheet.selection.add(created);
        }

        @Override
        protected void reset()
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                poseT.translate.set(0F, 0F, 0F);
                poseT.scale.set(1F, 1F, 1F);
                poseT.resetRotation();
                poseT.rotate2.zero();
                poseT.bend.zero();
            });
            this.refillTransform();
        }

        @Override
        public void pasteTranslation(Vector3d translation)
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) -> poseT.translate.set(translation));
            this.refillTransform();
        }

        @Override
        public void pasteScale(Vector3d scale)
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) -> poseT.scale.set(scale));
            this.refillTransform();
        }

        @Override
        public void pasteRotation(Vector3d rotation)
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                if (poseT.rotationMode == Transform.RotationMode.QUATERNION)
                {
                    poseT.quat.set(Matrices.toQuaternionZYXDegrees((float) rotation.x, (float) rotation.y, (float) rotation.z));
                }
                else
                {
                    poseT.rotate.set(Vectors.toRad(rotation));
                }
            });
            this.refillTransform();
        }

        @Override
        public void pastePivot(Vector3d pivot)
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) -> poseT.pivot.set(pivot));
            this.refillTransform();
        }

        @Override
        public void setP(Axis axis, double x, double y, double z)
        {
            this.checkRealtimeKeyframe();
            Transform transform = this.getTransform();
            float dx = (float) (x - (transform != null ? transform.pivot.x : 0F));
            float dy = (float) (y - (transform != null ? transform.pivot.y : 0F));
            float dz = (float) (z - (transform != null ? transform.pivot.z : 0F));

            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                poseT.pivot.x += dx;
                poseT.pivot.y += dy;
                poseT.pivot.z += dz;
            });
        }

        @Override
        public void setT(Axis axis, double x, double y, double z)
        {
            this.checkRealtimeKeyframe();
            Transform transform = this.getTransform();
            float dx = (float) (x - (transform != null ? transform.translate.x : 0F));
            float dy = (float) (y - (transform != null ? transform.translate.y : 0F));
            float dz = (float) (z - (transform != null ? transform.translate.z : 0F));

            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                poseT.translate.x += dx;
                poseT.translate.y += dy;
                poseT.translate.z += dz;
            });
        }

        @Override
        public void setS(Axis axis, double x, double y, double z)
        {
            this.checkRealtimeKeyframe();
            Transform transform = this.getTransform();
            float dx = (float) (x - (transform != null ? transform.scale.x : 1F));
            float dy = (float) (y - (transform != null ? transform.scale.y : 1F));
            float dz = (float) (z - (transform != null ? transform.scale.z : 1F));

            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                poseT.scale.x += dx;
                poseT.scale.y += dy;
                poseT.scale.z += dz;
            });
        }

        @Override
        protected void editBend(Consumer<PoseTransform> edit)
        {
            this.checkRealtimeKeyframe();
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), edit);
        }

        @Override
        protected void editSecondaryRotation(Consumer<Transform> edit)
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), edit::accept);
        }

        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
            this.checkRealtimeKeyframe();
            Transform transform = this.getTransform();

            if (transform != null && transform.rotationMode == Transform.RotationMode.QUATERNION)
            {
                Quaternionf q = Matrices.toQuaternionZYXDegrees((float) x, (float) y, (float) z);
                this.setRQuat(q);
                return;
            }

            float dx = MathUtils.toRad((float) x) - (transform != null ? transform.rotate.x : 0F);
            float dy = MathUtils.toRad((float) y) - (transform != null ? transform.rotate.y : 0F);
            float dz = MathUtils.toRad((float) z) - (transform != null ? transform.rotate.z : 0F);

            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                poseT.rotate.x += dx;
                poseT.rotate.y += dy;
                poseT.rotate.z += dz;
            });
        }

        @Override
        public void setRQuat(Quaternionf quat)
        {
            this.checkRealtimeKeyframe();
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                poseT.quat.set(quat);
                poseT.rotationMode = Transform.RotationMode.QUATERNION;
            });
        }

        @Override
        protected void applyRotationMode(boolean quaternion)
        {
            UIPoseFactoryEditor.apply(this.editor.editor, this.editor.keyframe, this.editor.groups.getCurrent(), (poseT) ->
            {
                if (quaternion)
                {
                    poseT.setModeQuaternion();
                }
                else
                {
                    poseT.setModeEuler();
                }
            });
        }
    }
}
