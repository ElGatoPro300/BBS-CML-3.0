package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.utils.joml.Matrices;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CubicRenderer
{
    private static final float EPS = 1.0e-6f;

    public static record PivotFrame(Vector3f position, Quaternionf parentRotation, Quaternionf worldRotation, Vector3f scale)
    {
    }

    /**
     * Process/render given model
     */
    public static boolean processRenderModel(ICubicRenderer renderProcessor, BufferBuilder builder, MatrixStack stack, Model model)
    {
        if (model instanceof ModelRenderOrder order && renderProcessor instanceof CubicCubeRenderer)
        {
            return OrderedCubicRenderer.render(renderProcessor,builder,stack,model,order);
        }

        for (ModelGroup group : model.topGroups)
        {
            if (processRenderRecursively(renderProcessor, builder, stack, model, group))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean processRenderRecursively(ICubicRenderer renderProcessor, BufferBuilder builder, MatrixStack stack, Model model, ModelGroup group)
    {
        stack.push();
        renderProcessor.applyParentBend(stack, group);
        renderProcessor.applyGroupTransformations(stack, group);

        if (group.visible || renderProcessor.takesHidden())
        {
            if (renderGroup(renderProcessor, builder, stack, group, model))
            {
                stack.pop();

                return true;
            }
        }

        for (ModelGroup childGroup : group.children)
        {
            if (processRenderRecursively(renderProcessor, builder, stack, model, childGroup))
            {
                stack.pop();

                return true;
            }
        }

        stack.pop();

        return false;
    }

    /** The shape is of the group alone: its children are placed without it. */
    private static boolean renderGroup(ICubicRenderer renderProcessor, BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
    {
        if (group.shape == null || !renderProcessor.takesShape())
        {
            return renderProcessor.renderGroup(builder, stack, group, model);
        }

        stack.push();

        try
        {
            ICubicRenderer.applyShape(stack, group.shape);

            return renderProcessor.renderGroup(builder, stack, group, model);
        }
        finally
        {
            stack.pop();
        }
    }

    public static void collectPivotFrames(Model model, Set<String> wanted, Map<String, PivotFrame> out)
    {
        collectPivotFrames(model, wanted, out, null, false);
    }

    public static void collectPivotFrames(Model model, Set<String> wanted, Map<String, PivotFrame> out, Matrix4f baseTransform)
    {
        collectPivotFrames(model, wanted, out, baseTransform, false);
    }

    public static void collectPivotFrames(Model model, Set<String> wanted, Map<String, PivotFrame> out, Matrix4f baseTransform, boolean applyStretch)
    {
        if (model == null || wanted == null || wanted.isEmpty() || out == null)
        {
            return;
        }

        MatrixStack stack = new MatrixStack();

        if (baseTransform != null)
        {
            Vector3f t = baseTransform.getTranslation(new Vector3f());
            Quaternionf r = baseTransform.getUnnormalizedRotation(new Quaternionf());
            Matrix4f rigid = new Matrix4f().rotation(r).setTranslation(t);
            stack.peek().getPositionMatrix().set(rigid);
        }

        /* Only what the wanted ones hang from places them */
        Set<ModelGroup> way = Collections.newSetFromMap(new IdentityHashMap<>());

        for (String id : wanted)
        {
            for (ModelGroup group = model.getGroup(id); group != null && way.add(group); group = group.parent)
            {}
        }

        collectPivotFramesRec(stack, model.topGroups, way, wanted, out, applyStretch);
    }

    private static void collectPivotFramesRec(MatrixStack stack, List<ModelGroup> groups, Set<ModelGroup> way, Set<String> wanted, Map<String, PivotFrame> out, boolean applyStretch)
    {
        for (ModelGroup group : groups)
        {
            if (way.contains(group))
            {
                collectPivotFramesRec(stack, group, way, wanted, out, applyStretch);
            }
        }
    }

    private static void collectPivotFramesRec(MatrixStack stack, ModelGroup group, Set<ModelGroup> way, Set<String> wanted, Map<String, PivotFrame> out, boolean applyStretch)
    {
        stack.push();
        ICubicRenderer.bendWithParent(stack, group);

        if (applyStretch)
        {
            ICubicRenderer.offsetGroup(stack, group);
        }

        ICubicRenderer.translateGroup(stack, group);
        ICubicRenderer.moveToGroupPivot(stack, group);

        boolean store = wanted.contains(group.id);
        Vector3f pos;
        Quaternionf parentRot;
        Vector3f scale;

        if (store)
        {
            Matrix4f mat = stack.peek().getPositionMatrix();
            pos = mat.getTranslation(new Vector3f());
            parentRot = mat.getUnnormalizedRotation(new Quaternionf());
            scale = mat.getScale(new Vector3f());
        }
        else
        {
            pos = null;
            parentRot = null;
            scale = null;
        }

        ICubicRenderer.rotateGroup(stack, group);

        if (store)
        {
            Matrix4f mat = stack.peek().getPositionMatrix();
            Quaternionf worldRot = mat.getUnnormalizedRotation(new Quaternionf());
            out.put(group.id, new PivotFrame(pos, parentRot, worldRot, scale));
        }

        ICubicRenderer.scaleGroup(stack, group);
        ICubicRenderer.moveBackFromGroupPivot(stack, group);

        collectPivotFramesRec(stack, group.children, way, wanted, out, applyStretch);
        stack.pop();
    }

    public static void applyRotations(Model model, Quaternionf rootParentRotation, List<String> ids, Vector3f[] positions, float weight)
    {
        if (model == null || rootParentRotation == null || ids == null || positions == null || ids.isEmpty() || positions.length < 2)
        {
            return;
        }

        Quaternionf parentWorld = new Quaternionf(rootParentRotation);
        int boneCount = ids.size();
        boolean hasTip = positions.length >= boneCount + 1;
        int rotCount = boneCount - 1 + (hasTip ? 1 : 0);

        for (int i = 0; i < rotCount; i++)
        {
            ModelGroup bone = model.getGroup(ids.get(i));
            ModelGroup child = i + 1 < boneCount ? model.getGroup(ids.get(i + 1)) : null;

            if (bone == null)
            {
                return;
            }

            Vector3f restDirLocal;

            if (child != null)
            {
                restDirLocal = new Vector3f(child.initial.translate).sub(bone.initial.translate).mul(1.0f / 16.0f);
            }
            else
            {
                if (boneCount >= 2)
                {
                    ModelGroup parent = model.getGroup(ids.get(i - 1));

                    if (parent == null)
                    {
                        return;
                    }

                    restDirLocal = new Vector3f(bone.initial.translate).sub(parent.initial.translate).mul(1.0f / 16.0f);
                }
                else if (bone.children != null && !bone.children.isEmpty())
                {
                    ModelGroup firstChild = bone.children.get(0);
                    restDirLocal = new Vector3f(firstChild.initial.translate).sub(bone.initial.translate).mul(1.0f / 16.0f);
                }
                else
                {
                    restDirLocal = new Vector3f(0F, -1F, 0F);
                }
            }

            Vector3f desiredDirWorld = new Vector3f(positions[i + 1]).sub(positions[i]);

            if (restDirLocal.lengthSquared() < EPS * EPS || desiredDirWorld.lengthSquared() < EPS * EPS)
            {
                continue;
            }

            restDirLocal.normalize();
            desiredDirWorld.normalize();

            Quaternionf invParent = new Quaternionf(parentWorld).invert();
            Vector3f desiredDirLocal = new Vector3f(desiredDirWorld);
            invParent.transform(desiredDirLocal);

            if (desiredDirLocal.lengthSquared() < EPS * EPS)
            {
                continue;
            }

            desiredDirLocal.normalize();

            Quaternionf base = bone.evaluatedRotation();
            Quaternionf localRot = Matrices.fromToMirroredX(restDirLocal, desiredDirLocal);

            localRot.mul(Matrices.twistAbout(base, restDirLocal));

            Quaternionf applied = weight >= 1F - EPS ? localRot : new Quaternionf(base).slerp(localRot, weight);

            bone.orient = applied;
            parentWorld.mul(applied);
        }
    }
}
