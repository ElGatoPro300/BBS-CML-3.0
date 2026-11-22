package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.pov.PovArmRenderer;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovVanillaArmMesh;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.LinkedHashMap;
import java.util.Map;

/** View-space arm placements from the playback pass, projected into either Film viewport. */
public final class PovHandEditScene
{
    public record Target(boolean right, String formPath, String bone)
    {
        public static Target arm(boolean right)
        {
            return new Target(right, "", "");
        }

        String matrixKey()
        {
            return this.formPath.isEmpty() ? this.bone : this.bone.isEmpty() ? this.formPath : this.formPath + "/" + this.bone;
        }

        KeyframeChannel<?> channel(PovPlaybackFrame frame, boolean create)
        {
            PovHandTracks hand = frame.replay().pov.hand;

            if (this.formPath.isEmpty() && this.bone.isEmpty())
            {
                return this.right ? hand.rightPose : hand.leftPose;
            }

            String id = this.bone.isEmpty() ? this.formPath + "/transform" : PerLimbService.toPoseBoneKey(this.formPath, this.bone);
            if (this.bone.isEmpty())
            {
                return hand.bodyPartTracks.get(id) instanceof KeyframeChannel<?> track ? track : null;
            }
            return create ? hand.poseTracks.getOrCreate(PovArmRenderer.form(frame), id)
                : hand.poseTracks.get(id) instanceof KeyframeChannel<?> track ? track : null;
        }

        public String label()
        {
            IKey arm = this.right ? UIKeys.MODELS_RIGHT_ARM : UIKeys.MODELS_LEFT_ARM;
            return this.bone.isEmpty() ? arm.get() : this.bone;
        }
    }

    private record Arm(Matrix4f base, int light, PovVanillaArmMesh vanilla, Form morph)
    {}

    private final Camera source = new Camera();
    private final PovPlaybackFrame frame;
    private final int cursor;
    private final Map<Boolean, Arm> arms = new LinkedHashMap<>(2);

    PovHandEditScene(PovPlaybackFrame frame, int cursor, Camera camera)
    {
        this.frame = frame;
        this.cursor = cursor;
        this.source.copy(camera);
    }

    public PovPlaybackFrame frame()
    {
        return this.frame;
    }

    int cursor()
    {
        return this.cursor;
    }

    Matrix4f projection()
    {
        return this.source.projection;
    }

    void copySourceCamera(Camera camera)
    {
        camera.copy(this.source);
    }

    void capture(boolean right, Matrix4f base, int light, PovVanillaArmMesh vanilla, Form morph)
    {
        this.arms.put(right, new Arm(base, light, vanilla, morph));
    }

    void draw(Camera camera, StencilMap stencil, Map<Integer, Target> targets, Form vanillaToken)
    {
        for (Map.Entry<Boolean, Arm> entry : this.arms.entrySet())
        {
            boolean right = entry.getKey();
            Arm arm = entry.getValue();
            MatrixStack stack = this.stack(camera, arm, right, null);
            if (arm.vanilla != null)
            {
                if (stencil == null)
                {
                    arm.vanilla.draw(stack, arm.light);
                }
                else
                {
                    targets.put(stencil.objectIndex, Target.arm(right));
                    arm.vanilla.drawStencil(stack, stencil.objectIndex);
                    stencil.addPicking(vanillaToken);
                }
                continue;
            }

            int start = stencil == null ? 0 : stencil.objectIndex;
            PovArmRenderer.render(this.frame, new FormRenderingContext().set(FormRenderType.ITEM_FP, this.frame.entity(),
                stack, arm.light, OverlayTexture.DEFAULT_UV, 0F).stencilMap(stencil), right, arm.morph);
            if (stencil != null)
            {
                this.mapBones(camera, stencil, targets, start, right);
            }
        }
    }

    private void mapBones(Camera camera, StencilMap stencil, Map<Integer, Target> targets, int start, boolean right)
    {
        MatrixCache matrices = new MatrixCache();
        Arm arm = this.arms.get(right);
        String root = PovArmRenderer.collectMatrices(this.frame, this.stack(camera, arm, right, null), right, matrices, arm.morph, null, null);
        for (int id = start; id < stencil.objectIndex; id++)
        {
            Pair<Form, String> pair = stencil.indexMap.get(id);
            if (pair == null || pair.a == null)
            {
                continue;
            }
            String path = FormUtils.getPath(pair.a);
            String bone = pair.b == null ? "" : pair.b;
            Target target = arm.morph != null || path.isEmpty() && (bone.isEmpty() || bone.equals(root))
                ? Target.arm(right) : new Target(right, path, bone);
            if (target.matrixKey().isEmpty() || matrices.has(target.matrixKey()))
            {
                targets.put(id, target);
            }
        }
    }

    Matrix4f placement(Camera camera, Target target, boolean local)
    {
        return this.placement(camera, target, local, null);
    }

    Matrix4f placement(Camera camera, Target target, boolean local, Transform preview)
    {
        Arm arm = this.arms.get(target.right);
        if (arm == null)
        {
            return null;
        }
        boolean whole = target.matrixKey().isEmpty();
        MatrixStack stack = this.stack(camera, arm, target.right, whole ? preview : null);
        if (arm.vanilla != null)
        {
            if (!target.matrixKey().isEmpty())
            {
                return null;
            }
            /* The arm pivot is off-screen at rest. Place the handle on the visible forearm. */
            return new Matrix4f(stack.peek().getPositionMatrix()).translate(0F, 0.48F, 0F);
        }
        MatrixCache matrices = new MatrixCache();
        String root = PovArmRenderer.collectMatrices(this.frame, stack, target.right, matrices,
            arm.morph, preview == null || whole ? null : target.channel(this.frame, false), preview);
        String key = target.matrixKey().isEmpty() ? root : target.matrixKey();
        if (key == null)
        {
            return null;
        }
        MatrixCacheEntry entry = matrices.get(key);
        return local ? entry.matrix() : entry.origin();
    }

    private MatrixStack stack(Camera camera, Arm arm, boolean right, Transform preview)
    {
        MatrixStack stack = new MatrixStack();
        if (camera != null)
        {
            Vector3d offset = new Vector3d(this.source.position).sub(camera.position);
            Matrix4f world = new Matrix4f(camera.view).translate((float) offset.x, (float) offset.y, (float) offset.z)
                .mul(new Matrix4f(this.source.view).invert());
            MatrixStackUtils.multiply(stack, world);
        }
        MatrixStackUtils.multiply(stack, arm.base);
        if (preview == null)
        {
            PovArmRenderer.applyArmPose(this.frame, stack, right);
        }
        else
        {
            MatrixStackUtils.applyTransform(stack, preview);
        }
        return stack;
    }
}
