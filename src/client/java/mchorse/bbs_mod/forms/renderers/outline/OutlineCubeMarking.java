package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.modifiers.outlinepercube.ModelCubeMarks;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlineCubeLines;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntUnaryOperator;

/**
 * The marks a model is drawn into the mask of the Visual outline with when the outline goes around every cube: the draws of the model ask it, between
 * {@link #during} and its end, which mark each cube (or each bone, for a model with weights) has. Outside of it nothing is asked and a model is drawn
 * as always. Render thread only.
 */
public final class OutlineCubeMarking
{
    /** The marks of each model, made once for each of the four ways to tell its cubes apart (see {@link #marksOf}): the cubes of a loaded model do not change. */
    private static final Map<Model, ModelCubeMarks[]> MODELS = new WeakHashMap<>();

    private static GlUniform uniform;
    private static IntUnaryOperator reserve;
    private static OutlineCubeLines lines = OutlineCubeLines.NONE;
    /** The number each model (or armature) that is drawn in this capture begins at, so two of them never share a mark. */
    private static final Map<Object, Integer> BASES = new IdentityHashMap<>();

    /** Draws a run of vertices of a limb. */
    public interface Run
    {
        void draw(int first, int count);
    }

    private OutlineCubeMarking()
    {}

    /** @return whether the model that is drawn now has to be drawn with its marks */
    public static boolean active()
    {
        return uniform != null;
    }

    /**
     * Runs the draw of a model into the mask with its cubes marked.
     *
     * @param marks reserves as many marks as it is given in the view, and says the number they begin after
     * @param cubes the lines between the cubes
     */
    static void during(ShaderProgram mask, IntUnaryOperator marks, OutlineCubeLines cubes, Runnable draw)
    {
        uniform = mask.getUniform("OutlineCube");
        reserve = marks;
        lines = cubes;

        try
        {
            draw.run();
        }
        finally
        {
            if (uniform != null)
            {
                uniform.set(0F, 0F);
            }

            uniform = null;
            reserve = null;
            BASES.clear();
        }
    }

    /** Draws a limb in runs of vertices, one per mark. @return whether it did: a limb whose buffer is not made of the pieces of its group is drawn whole, with one mark */
    public static boolean limb(ModelGroup group, ModelVAO vao, Run run)
    {
        ModelCubeMarks marks = marksOf(group.owner);
        int[] pieces = marks.of(group.id);

        if (pieces == null || pieces.length == 0 || pieces.length != vao.getPieceCount() || group.piece >= 0)
        {
            limb(group);

            return false;
        }

        int first = 0;

        for (int i = 0; i < pieces.length; i++)
        {
            /* The pieces that follow with the same mark are one draw */
            if (i + 1 < pieces.length && pieces[i + 1] == pieces[i])
            {
                continue;
            }

            int end = vao.getPieceEnd(i);

            set(group.owner, marks.count(), pieces[i]);
            run.draw(first, end - first);
            first = end;
        }

        return true;
    }

    /** Marks what is drawn next as one limb, for a model whose cubes are not apart in what is drawn. */
    public static void limb(ModelGroup group)
    {
        if (!active())
        {
            return;
        }

        ModelCubeMarks marks = marksOf(group.owner);
        int[] pieces = marks.of(group.id);

        set(group.owner, marks.count(), pieces == null || pieces.length == 0 ? 0 : pieces[Math.max(0, Math.min(group.piece, pieces.length - 1))]);
    }

    /** Marks what is drawn next as a bone of a model with weights. */
    public static void bone(BOBJArmature armature, String name)
    {
        if (!active())
        {
            return;
        }

        BOBJBone bone = armature.bones.get(name);

        set(armature, armature.orderedBones.size(), bone == null ? 0 : bone.index + 1);
    }

    private static ModelCubeMarks marksOf(Model model)
    {
        ModelCubeMarks[] ways = MODELS.computeIfAbsent(model, (key) -> new ModelCubeMarks[4]);
        int way = (lines.layers() ? 1 : 0) | (lines.fillers() ? 2 : 0);

        if (ways[way] == null)
        {
            ways[way] = new ModelCubeMarks(model, lines.layers(), lines.fillers());
        }

        return ways[way];
    }

    /** @param mark the mark in the model, from 1, or 0 for what has none (no line is drawn around it) */
    private static void set(Object owner, int count, int mark)
    {
        if (mark <= 0)
        {
            uniform.set(0F, 0F);

            return;
        }

        int base = BASES.computeIfAbsent(owner, (key) -> reserve.applyAsInt(count));

        /* The target holds two bytes of it; 0 is what has no mark */
        uniform.set((float) ((base + mark - 1) % 0xFFFF + 1), lines.opacity());
    }
}
