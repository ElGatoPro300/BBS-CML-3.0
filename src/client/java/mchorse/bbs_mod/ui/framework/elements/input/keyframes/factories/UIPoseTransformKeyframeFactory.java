package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.pose.UIBoneTexture;
import mchorse.bbs_mod.ui.utils.pose.UIPoseBend;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.function.Consumer;

public class UIPoseTransformKeyframeFactory extends UIKeyframeFactory<PoseTransform>
{
    public UITrackpad fix;
    /** Only for a bone that bends. */
    public UIPoseBend bend;
    public UIColor color;
    public UIToggle lighting;
    public UIBoneTexture texture;
    public UIToggle noShading;
    public UIToggle armorOpacity;
    public UIPropTransform transform;

    public UIPoseTransformKeyframeFactory(Keyframe<PoseTransform> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.transform = new UIPoseTransforms(this);
        this.transform.enableHotkeys();
        this.transform.setTransform(keyframe.getValue());

        this.keys().register(Keys.TRANSFORMATIONS_TOGGLE_FIX, this::toggleFix).category(UIKeys.TRANSFORMS_KEYS_CATEGORY);

        this.fix = new UITrackpad((v) ->
        {
            if (this.transform.getTransform() instanceof PoseTransform)
            {
                UIPoseTransforms.apply(editor, keyframe, (poseT) -> poseT.fix = v.floatValue());
            }
        });
        this.fix.limit(0D, 1D).increment(1D).values(0.1, 0.05D, 0.2D);
        this.fix.tooltip(UIKeys.POSE_CONTEXT_FIX_TOOLTIP);
        this.fix.setValue(keyframe.getValue().fix);

        this.color = new UIColor((c) ->
        {
            if (this.transform.getTransform() instanceof PoseTransform)
            {
                UIPoseTransforms.apply(editor, keyframe, (poseT) -> poseT.color.set(c));
            }
        });
        this.color.withAlpha();
        this.color.setColor(keyframe.getValue().color.getARGBColor());

        this.lighting = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_LIGHTING, (b) ->
        {
            if (this.transform.getTransform() instanceof PoseTransform)
            {
                UIPoseTransforms.apply(editor, keyframe, (poseT) -> poseT.lighting = b.getValue() ? 0F : 1F);
            }
        });
        this.lighting.h(UIConstants.CONTROL_HEIGHT);
        this.lighting.setValue(keyframe.getValue().lighting == 0F);

        this.texture = new UIBoneTexture((link, children) ->
            UIPoseTransforms.apply(editor, keyframe, poseT ->
            {
                poseT.texture = LinkUtils.copy(link);
                poseT.textureChildren = children;
            }));
        this.texture.setValue(keyframe.getValue());

        this.noShading = new UIToggle(UIKeys.FORMS_EDITORS_NOSHADING_SHADERS, (b) ->
        {
            if (this.transform.getTransform() instanceof PoseTransform)
            {
                UIPoseTransforms.apply(editor, keyframe, (poseT) -> poseT.noshadingOpacity = b.getValue());
            }
        });
        this.noShading.tooltip(UIKeys.FORMS_EDITORS_COLOR_NOSHADING_OPACITY_TOOLTIP);
        this.noShading.h(UIConstants.CONTROL_HEIGHT);
        this.noShading.setValue(keyframe.getValue().noshadingOpacity);

        this.armorOpacity = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_ARMOR_OPACITY, (b) ->
        {
            if (this.transform.getTransform() instanceof PoseTransform)
            {
                UIPoseTransforms.apply(editor, keyframe, (poseT) -> poseT.armorOpacity = b.getValue());
            }
        });
        this.armorOpacity.tooltip(UIKeys.POSE_ARMOR_OPACITY_TOOLTIP);
        this.armorOpacity.h(UIConstants.CONTROL_HEIGHT);
        this.armorOpacity.setValue(keyframe.getValue().armorOpacity);

        UIKeyframeSheet sheet = editor != null && editor.getGraph() != null ? editor.getGraph().getSheet(keyframe) : null;
        boolean mob = sheet != null && sheet.property != null && FormUtils.getForm(sheet.property) instanceof MobForm;

        this.scroll.add(this.transform.marginTop(4), UI.label(UIKeys.POSE_CONTEXT_FIX), this.fix);
        this.addBend(sheet);

        if (!mob)
        {
            this.scroll.add(UI.row(this.color, this.lighting), this.texture);
            this.scroll.add(this.noShading.marginTop(4));
            this.scroll.add(this.armorOpacity.marginTop(4));
        }
    }

    private void addBend(UIKeyframeSheet sheet)
    {
        PerLimbService.PoseBonePath path = sheet == null ? null : PerLimbService.parsePoseBonePath(sheet.id);
        ModelInstance model = path != null && sheet.property != null && FormUtils.getForm(sheet.property) instanceof ModelForm form
            ? ModelFormRenderer.getModel(form)
            : null;
        BoneBend joint = model == null ? null : UIPoseBend.jointOf(model.model, path.bone());

        if (joint == null)
        {
            return;
        }

        this.bend = new UIPoseBend((axis, value) -> UIPoseTransforms.apply(this.editor, this.keyframe, (poseT) -> poseT.bend.setComponent(axis, value)));
        this.bend.setValue(this.keyframe.getValue().bend, joint);
        this.scroll.add(this.bend);
    }

    private void toggleFix()
    {
        if (!(this.transform.getTransform() instanceof PoseTransform))
        {
            return;
        }
        float next = this.fix.getValue() >= 0.5F ? 0F : 1F;
        this.fix.setValue(next);
        UIPoseTransforms.apply(this.editor, this.keyframe, (poseT) -> poseT.fix = next);
    }

    public static class UIPoseTransforms extends UIPropTransform
    {
        private UIPoseTransformKeyframeFactory editor;

        public UIPoseTransforms(UIPoseTransformKeyframeFactory editor)
        {
            this.editor = editor;
        }

        public static void apply(UIKeyframes editor, Keyframe keyframe, Consumer<PoseTransform> consumer)
        {
            if (editor.posePending.edit(keyframe, consumer))
            {
                return;
            }

            boolean edited = false;

            for (UIKeyframeSheet sheet : editor.getGraph().getSheets())
            {
                if (sheet.channel.getFactory() != keyframe.getFactory())
                {
                    continue;
                }

                for (Keyframe kf : sheet.selection.getSelected())
                {
                    if (kf.getValue() instanceof PoseTransform transform)
                    {
                        edited |= kf == keyframe;
                        kf.preNotify();
                        consumer.accept(transform);
                        kf.postNotify();
                    }
                }
            }

            /* The keyframe the controls show is always edited, even when the selection holds others: the setters work on its values */
            if (!edited && keyframe.getValue() instanceof PoseTransform transform)
            {
                keyframe.preNotify();
                consumer.accept(transform);
                keyframe.postNotify();
            }
        }

        @Override
        public void pasteTranslation(Vector3d translation)
        {
            apply(this.editor.editor, this.editor.keyframe, (poseT) -> poseT.translate.set(translation));
            this.refillTransform();
        }

        @Override
        public void pasteScale(Vector3d scale)
        {
            apply(this.editor.editor, this.editor.keyframe, (poseT) -> poseT.scale.set(scale));
            this.refillTransform();
        }

        @Override
        public void pasteRotation(Vector3d rotation)
        {
            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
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
            apply(this.editor.editor, this.editor.keyframe, (poseT) -> poseT.pivot.set(pivot));
            this.refillTransform();
        }

        @Override
        public void setP(Axis axis, double x, double y, double z)
        {
            Transform transform = this.getTransform();
            float dx = (float) (x - (transform != null ? transform.pivot.x : 0F));
            float dy = (float) (y - (transform != null ? transform.pivot.y : 0F));
            float dz = (float) (z - (transform != null ? transform.pivot.z : 0F));

            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
            {
                poseT.pivot.x += dx;
                poseT.pivot.y += dy;
                poseT.pivot.z += dz;
            });
        }

        @Override
        public void setT(Axis axis, double x, double y, double z)
        {
            Transform transform = this.getTransform();
            float dx = (float) (x - (transform != null ? transform.translate.x : 0F));
            float dy = (float) (y - (transform != null ? transform.translate.y : 0F));
            float dz = (float) (z - (transform != null ? transform.translate.z : 0F));

            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
            {
                poseT.translate.x += dx;
                poseT.translate.y += dy;
                poseT.translate.z += dz;
            });
        }

        @Override
        public void setS(Axis axis, double x, double y, double z)
        {
            Transform transform = this.getTransform();
            float dx = (float) (x - (transform != null ? transform.scale.x : 1F));
            float dy = (float) (y - (transform != null ? transform.scale.y : 1F));
            float dz = (float) (z - (transform != null ? transform.scale.z : 1F));

            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
            {
                poseT.scale.x += dx;
                poseT.scale.y += dy;
                poseT.scale.z += dz;
            });
        }

        @Override
        protected void editSecondaryRotation(Consumer<Transform> edit)
        {
            apply(this.editor.editor, this.editor.keyframe, edit::accept);
        }

        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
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

            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
            {
                poseT.rotate.x += dx;
                poseT.rotate.y += dy;
                poseT.rotate.z += dz;
            });
        }

        @Override
        public void setRQuat(Quaternionf quat)
        {
            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
            {
                poseT.quat.set(quat);
                poseT.rotationMode = Transform.RotationMode.QUATERNION;
            });
        }

        @Override
        protected void applyRotationMode(boolean quaternion)
        {
            apply(this.editor.editor, this.editor.keyframe, (poseT) ->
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
