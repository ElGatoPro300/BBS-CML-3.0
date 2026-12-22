package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidImpact;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidRipple;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.utils.Pair;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The realistic interaction of a model with a fluid: the ripples come from the bones (and the cubes) of the pose an actor has now, and not
 * from a box around it. The points are few on purpose (bounded per actor), and a ripple is kept for as long as the surface lets it travel.
 */
public final class FluidBoneContacts
{
    private static final int MAX_POINTS = 48;
    private static final int MAX_NEW_PER_FRAME = 24;
    private static final int MAX_RIPPLES = 128;
    private static final float HISTORY = 70F;
    private static final float POINT_HALF = 0.08F;

    private static final Map<IEntity, State> STATES = new WeakHashMap<>();

    /** The ripples to add, and the actors whose body they replace. */
    public record Result(List<FluidRipple> ripples, Set<IEntity> actors)
    {}

    private static final class State
    {
        private float tick = Float.NaN;
        private final List<FluidRipple> ripples = new ArrayList<>();
        private final Map<String, Vector3f> last = new HashMap<>();
    }

    private FluidBoneContacts()
    {}

    public static void forget(IEntity fluid)
    {
        STATES.remove(fluid);
    }

    public static Result collect(FluidForm fluid, IEntity self, BaseFilmController owner, Matrix4f surface, float tick)
    {
        State state = STATES.computeIfAbsent(self, (key) -> new State());
        Set<IEntity> actors = new HashSet<>();

        /* The history only makes sense in the order of playing: going back, or jumping, starts it again */
        if (Float.isNaN(state.tick) || tick < state.tick || tick - state.tick > 40F)
        {
            state.ripples.clear();
            state.last.clear();
            state.tick = Float.NaN;
        }

        state.ripples.removeIf((ripple) -> tick - ripple.tick() > HISTORY);

        boolean advance = Float.isNaN(state.tick) || tick > state.tick;
        Matrix4f inverse = new Matrix4f(surface).invert();
        FluidParameters p = fluid.parameters();
        List<Replay> replays = owner.film.replays.getList();
        Map<String, Vector3f> now = new HashMap<>();
        int added = 0;
        int budget = 0;

        for (int i = 0; i < replays.size() && budget < 16; i++)
        {
            IEntity actor = owner.getEntities().get(i);

            if (actor == self || actor == null || actor.getForm() == null || !replays.get(i).enabled.get())
            {
                continue;
            }

            List<Pair<String, Vector3f>> points = points(owner, actor);

            if (points.isEmpty())
            {
                continue;
            }

            budget++;
            actors.add(actor);

            for (Pair<String, Vector3f> point : points)
            {
                String key = i + ":" + point.a;
                Vector3f local = inverse.transformPosition(point.b, new Vector3f());
                Vector3f before = state.last.get(key);

                now.put(key, local);

                if (!advance || before == null || added >= MAX_NEW_PER_FRAME)
                {
                    continue;
                }

                FluidImpact impact = FluidImpact.intersect(before.x, before.y, before.z, local.x, local.y, local.z,
                    POINT_HALF, POINT_HALF, POINT_HALF, 0F, p, fluid.sensitivity.get());

                if (impact != null)
                {
                    state.ripples.add(new FluidRipple(impact.x(), impact.z(), tick, impact.radius(), impact.strength()));
                    added += 1;
                }
            }
        }

        if (advance)
        {
            state.last.clear();
            state.last.putAll(now);
            state.tick = tick;
        }

        while (state.ripples.size() > MAX_RIPPLES)
        {
            state.ripples.remove(0);
        }

        return new Result(new ArrayList<>(state.ripples), actors);
    }

    /** The world positions of the bones of the pose an actor has now, with the centre of each cube of a model, at most {@link #MAX_POINTS}. */
    private static List<Pair<String, Vector3f>> points(BaseFilmController owner, IEntity actor)
    {
        Form form = actor.getForm();
        MatrixCache cache = FormUtilsClient.collectMatrices(form, actor, 1F);
        Matrix4f base = BaseFilmController.getMatrixForRenderWithRotation(actor, 0D, 0D, 0D, 1F);
        Pair<Matrix4f, Float> anchored = BaseFilmController.getTotalMatrix(owner.getEntities(), form.anchor.get(), base, 0D, 0D, 0D, 1F, 0);
        Matrix4f entity = anchored != null && anchored.a != null ? anchored.a : base;
        List<Pair<String, Vector3f>> all = new ArrayList<>();

        for (String bone : cache.keySet())
        {
            MatrixCacheEntry entry = cache.get(bone);

            if (entry.matrix() != null)
            {
                all.add(new Pair<>(bone, new Matrix4f(entity).mul(entry.matrix()).getTranslation(new Vector3f())));
            }
        }

        if (form instanceof ModelForm modelForm)
        {
            addCubes(all, modelForm, cache, entity);
        }

        return thin(all);
    }

    private static void addCubes(List<Pair<String, Vector3f>> all, ModelForm form, MatrixCache cache, Matrix4f entity)
    {
        ModelInstance instance = ModelFormRenderer.getModel(form);

        if (instance == null || !(instance.getModel() instanceof Model model))
        {
            return;
        }

        for (ModelGroup group : model.getOrderedGroups())
        {
            MatrixCacheEntry entry = cache.get(group.id);

            if (entry.matrix() == null)
            {
                continue;
            }

            Matrix4f matrix = new Matrix4f(entity).mul(entry.matrix());
            Vector3f limb = group.getLimb().initial.pivot;
            Vector3f pivot = group.current.pivot;
            BendDeformer deformer = group.createDeformer();
            int index = 0;

            for (ModelCube cube : group.cubes)
            {
                Vector3f center = new Vector3f(cube.size).mul(0.5F).add(cube.origin);

                if (deformer != null && !cube.rigid)
                {
                    deformer.transform(center.sub(limb)).add(limb);
                }

                /* The matrix of a bone is at its pivot, in blocks, half a turn away from the vertices */
                center.sub(pivot).div(16F).mul(-1F, 1F, -1F);

                all.add(new Pair<>(group.id + "#" + index, matrix.transformPosition(center)));
                index += 1;
            }
        }
    }

    /** Keeps an even share of the points when there are more than the limit. */
    private static List<Pair<String, Vector3f>> thin(List<Pair<String, Vector3f>> all)
    {
        if (all.size() <= MAX_POINTS)
        {
            return all;
        }

        List<Pair<String, Vector3f>> kept = new ArrayList<>(MAX_POINTS);

        for (int i = 0; i < MAX_POINTS; i++)
        {
            kept.add(all.get((int) ((long) i * all.size() / MAX_POINTS)));
        }

        return kept;
    }
}
