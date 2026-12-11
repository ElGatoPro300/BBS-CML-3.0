package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.texture.PoseSnapshot;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the forms of a replay stand at the ticks a wave takes its layout from, in the space the rest layout of
 * {@link TextureWaveSpaces} uses, and how the bones of each model are posed there: the film is evaluated at the tick on private
 * copies, once, and kept until the film is edited.
 */
final class TexturePoseSnapshots
{
    private static final int KEPT = 32;

    /**
     * @param spaces where the model space of each form stands in the one of the owner, by chain of body parts
     * @param bones  by chain of body parts, and by bone of a model of cubes, what takes a position of the model at rest to
     *               where the pose of the snapshot puts it, in the model space of that form
     */
    record Pose(Map<String, Matrix4f> spaces, Map<String, Map<String, Matrix4f>> bones)
    {
        static final Pose EMPTY = new Pose(Map.of(), Map.of());
    }

    private record Key(Replay replay, Form form, float tick)
    {
        /* By identity: the values of a film compare their whole data */
        @Override
        public boolean equals(Object other)
        {
            return other instanceof Key key && key.replay == this.replay && key.form == this.form && key.tick == this.tick;
        }

        @Override
        public int hashCode()
        {
            return 31 * (31 * System.identityHashCode(this.replay) + System.identityHashCode(this.form)) + Float.hashCode(this.tick);
        }
    }

    private final Map<Key, Pose> layouts = new LinkedHashMap<>(KEPT, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Pose> eldest)
        {
            return this.size() > KEPT;
        }
    };

    private final IValueListener edited = (value, flag) -> this.layouts.clear();
    private Film watched;
    private boolean sampling;

    void clear()
    {
        this.layouts.clear();
    }

    /**
     * @return where the model space of each form below {@code root} stands in the one of {@code root} at the snapshot, by chain of
     * body parts, and how the bones of its models are posed; empty when it cannot be told, which is the case of the passes the
     * sampling itself makes
     */
    Pose layout(Form root, PoseSnapshot snapshot, MobGeometries mobs)
    {
        if (this.sampling)
        {
            return Pose.EMPTY;
        }

        Replay replay = snapshot.replay();

        this.watch(replay);

        Key key = new Key(replay, root, snapshot.tick());
        Pose layout = this.layouts.get(key);

        if (layout == null)
        {
            layout = this.sample(root, replay, snapshot.tick(), mobs);
            this.layouts.put(key, layout);
        }

        return layout;
    }

    private void watch(Replay replay)
    {
        Film film = replay.getParent() instanceof Replays replays && replays.getParent() instanceof Film found ? found : null;

        if (film == this.watched)
        {
            return;
        }

        if (this.watched != null)
        {
            this.watched.removePostCallback(this.edited);
        }

        this.layouts.clear();
        this.watched = film;

        if (film != null)
        {
            film.postCallback(this.edited);
        }
    }

    private Pose sample(Form root, Replay replay, float tick, MobGeometries mobs)
    {
        Form top = root;

        while (top.getParentForm() != null)
        {
            top = top.getParentForm();
        }

        String[] own = chainOf(top, root, "", "");

        if (own == null)
        {
            return Pose.EMPTY;
        }

        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        /* The pass that asks is in the middle of its stack: the rules of the tick it is at are put back */
        ModifierOverrides rules = maps.getEvaluationOverrides();

        this.sampling = true;

        try
        {
            MatrixCache matrices = FilmAnchorSampler.posedMatrices(replay, tick, MinecraftClient.getInstance().world);
            Map<String, Matrix4f> layout = new HashMap<>();
            Map<String, Map<String, Matrix4f>> bones = new HashMap<>();
            Matrix4f owner = space(matrices, root, own[1]);

            if (owner != null)
            {
                place(layout, bones, matrices, root, "", own[1], owner.invert(), mobs);
            }

            return new Pose(layout, bones);
        }
        catch (RuntimeException e)
        {
            /* A tick that cannot be evaluated leaves the wave on the rest layout */
            e.printStackTrace();

            return Pose.EMPTY;
        }
        finally
        {
            this.sampling = false;
            maps.setEvaluationOverrides(rules);
        }
    }

    /** The chain of uids and the path of indices from {@code form} to {@code wanted}, or {@code null}. */
    static String[] chainOf(Form form, Form wanted, String chain, String path)
    {
        if (form == wanted)
        {
            return new String[] {chain, path};
        }

        int i = 0;

        for (BodyPart part : form.parts.getAllTyped())
        {
            String[] found = part.getForm() == null ? null
                : chainOf(part.getForm(), wanted, LimbTarget.childPrefix(chain, part.getUid()), StringUtils.combinePaths(path, String.valueOf(i)));

            if (found != null)
            {
                return found;
            }

            i += 1;
        }

        return null;
    }

    /** The model space of the form at a path of the matrices: a model is drawn a half turn away from its form. */
    private static Matrix4f space(MatrixCache matrices, Form form, String path)
    {
        Matrix4f matrix = matrices.get(path).matrix();

        if (matrix == null)
        {
            return null;
        }

        Matrix4f space = new Matrix4f(matrix);

        return form instanceof ModelForm ? space.rotateY((float) Math.PI) : space;
    }

    private static void place(Map<String, Matrix4f> layout, Map<String, Map<String, Matrix4f>> bones, MatrixCache matrices, Form form, String chain, String path, Matrix4f toOwner, MobGeometries mobs)
    {
        Matrix4f space = space(matrices, form, path);

        if (space == null)
        {
            return;
        }

        layout.put(chain, new Matrix4f(toOwner).mul(space));

        if (form instanceof ModelForm || form instanceof MobForm)
        {
            Map<String, Matrix4f> moves = moves(matrices, form, path, space, mobs);

            if (!moves.isEmpty())
            {
                bones.put(chain, moves);
            }
        }

        if (form instanceof FramebufferForm)
        {
            return;
        }

        int i = 0;

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                place(layout, bones, matrices, part.getForm(), LimbTarget.childPrefix(chain, part.getUid()), StringUtils.combinePaths(path, String.valueOf(i)), toOwner, mobs);
            }

            i += 1;
        }
    }

    /**
     * What each bone of a model of cubes or of a BOBJ has moved from its rest frame by the pose the matrices were taken with, in
     * the model space of the form: the bone as it is posed, taken back through the space of the form, over the bone at rest.
     */
    private static Map<String, Matrix4f> moves(MatrixCache matrices, Form form, String path, Matrix4f space, MobGeometries mobs)
    {
        ModelInstance instance = form instanceof ModelForm modelForm ? BBSModClient.getModels().getModel(modelForm.model.get()) : null;
        List<String> names = new ArrayList<>();
        Map<String, Matrix4f> rest = Map.of();

        if (form instanceof MobForm mob)
        {
            /* The parts of a mob: where each stood when its faces were taken, and the ones the pose of the form moves */
            mobs.of(mob);
            rest = mobs.frames(mob);
            names.addAll(rest.keySet());
        }
        else if (instance != null && instance.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                names.add(group.id);
            }
        }
        else if (instance != null && instance.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getArmature().orderedBones)
            {
                names.add(bone.name);
            }
        }
        else
        {
            return Map.of();
        }

        if (instance != null)
        {
            rest = ModelBindingGeometry.restBones(instance);
        }

        Matrix4f back = new Matrix4f(space).invert();
        Map<String, Matrix4f> moves = new HashMap<>();

        for (String name : names)
        {
            String key = StringUtils.combinePaths(path, name);
            Matrix4f frame = rest.get(name);

            if (frame == null || !matrices.has(key) || matrices.get(key).matrix() == null)
            {
                continue;
            }

            moves.put(name, new Matrix4f(back).mul(matrices.get(key).matrix()).mul(new Matrix4f(frame).invert()));
        }

        return moves;
    }
}
