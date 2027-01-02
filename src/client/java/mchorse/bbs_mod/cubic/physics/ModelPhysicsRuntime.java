package mchorse.bbs_mod.cubic.physics;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.ik.JointDoF;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.cubic.render.ModelRotationBlender;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.step.StepAgeShift;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.world.level.Level;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Orchestrates bone physics: owns the simulation state per entity and feeds each chain to the ChainSolver.
 */
public final class ModelPhysicsRuntime
{
    static final class InstanceState
    {
        public final Map<String, ChainState> chains = new HashMap<>();
        public String modelId;

        public InstanceState copy()
        {
            InstanceState copy = new InstanceState();

            copy.modelId = this.modelId;

            for (Map.Entry<String, ChainState> entry : this.chains.entrySet())
            {
                copy.chains.put(entry.getKey(), entry.getValue().copy());
            }

            return copy;
        }
    }

    private static final WeakHashMap<Object, Map<String, InstanceState>> STATES = new WeakHashMap<>();
    private static WeakHashMap<Object, Map<String, InstanceState>> CHECKPOINT;
    private static final Object STATIC_KEY = new Object();

    private ModelPhysicsRuntime()
    {
    }

    /** Whether the physics move some of the bones. */
    public static boolean isMoving(IModel model, ModelForm form, Collection<String> bones)
    {
        ModelPhysicsCache.Compiled compiled = ModelPhysicsCache.compile(model, form);

        return compiled != null && compiled.chains().stream().anyMatch((chain) -> !Collections.disjoint(bones, chain.chainRootToEnd()));
    }

    public static void clearCache()
    {
        STATES.clear();
        CHECKPOINT = null;
    }

    public static void checkpoint()
    {
        WeakHashMap<Object, Map<String, InstanceState>> snapshot = new WeakHashMap<>();

        for (Map.Entry<Object, Map<String, InstanceState>> entry : STATES.entrySet())
        {
            Map<String, InstanceState> byForm = entry.getValue();

            if (byForm == null)
            {
                continue;
            }

            Map<String, InstanceState> copy = new HashMap<>();

            for (Map.Entry<String, InstanceState> formEntry : byForm.entrySet())
            {
                copy.put(formEntry.getKey(), formEntry.getValue().copy());
            }

            snapshot.put(entry.getKey(), copy);
        }

        CHECKPOINT = snapshot;
    }

    public static void dropCheckpoint()
    {
        CHECKPOINT = null;
    }

    public static void rewindToCheckpoint()
    {
        WeakHashMap<Object, Map<String, InstanceState>> snapshot = CHECKPOINT;

        CHECKPOINT = null;

        if (snapshot == null)
        {
            return;
        }

        STATES.clear();
        STATES.putAll(snapshot);
    }

    public static void invalidate(String modelId)
    {
        CHECKPOINT = null;

        for (Map<String, InstanceState> byForm : STATES.values())
        {
            if (byForm != null)
            {
                byForm.values().removeIf((state) -> Objects.equals(state.modelId, modelId));
            }
        }
    }

    public static void apply(IEntity entity, ModelInstance instance, ModelForm form, float transition, Matrix4f baseTransform)
    {
        if (instance == null || instance.model == null || form == null)
        {
            return;
        }

        IModel model = instance.model;
        ModelPhysicsCache.Compiled compiled = ModelPhysicsCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return;
        }

        Map<String, JointDoF> joints = new HashMap<>();

        for (BaseValue value : form.bones.getAll())
        {
            if (value instanceof FormBone bone)
            {
                JointDoF joint = bone.joint.get();

                if (!joint.isFree())
                {
                    joints.put(bone.getId(), joint);
                }
            }
        }

        Object entityKey = entity == null ? STATIC_KEY : entity;
        Map<String, InstanceState> byForm = STATES.computeIfAbsent(entityKey, (e) -> new HashMap<>());
        String formKey = String.valueOf(System.identityHashCode(form));
        InstanceState state = byForm.computeIfAbsent(formKey, (k) -> new InstanceState());

        if (!Objects.equals(state.modelId, instance.id))
        {
            state.chains.clear();
            state.modelId = instance.id;
        }

        WindControl liveWind = form.wind.get();
        ModelPhysicsConfig.Wind wind = new ModelPhysicsConfig.Wind(liveWind.strength, liveWind.x, liveWind.y, liveWind.z, liveWind.turbulence, liveWind.turbulenceSpeed, liveWind.turbulenceScale, liveWind.local);

        wind = resolveWindDirection(wind, baseTransform);

        Level world = entity == null ? null : entity.getWorld();
        int age = entity == null ? 0 : entity.getAge();

        /* A Step Interpolation in the stack of the form makes the simulation advance on steps (only built when there is one) */
        StepSource steps = stepSource(entity, form);

        applyCompiled(world, age, transition, model, instance, form, compiled.chains(), wind, joints, state, baseTransform, steps);
    }

    /**
     * The Steps that can step the physics of a form: the ones of the form and, in a film or an animation state, the ones of the
     * context, read with the keys of that context.
     *
     * @param lookup the film tick the keys are read at ({@code NaN}: the clock of the chain)
     * @param lag    ticks the Procedural group put the clock of the entity behind
     */
    private record StepSource(ModifierTimeline timeline, float lookup, float lag)
    {}

    private static StepSource stepSource(IEntity entity, ModelForm form)
    {
        if (!ModifiersFeatures.isEnabled())
        {
            return null;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;
        boolean armed = frame.getContext() != ModifierKeyframeContext.FORM_DEFAULTS && frame.getMaps() != null;

        ModifierStackWalk.prepare(form);

        ModifierTimeline timeline = armed
            ? ModifierStackWalk.timeline(form, frame.getContextModifiers(), frame.getContext(), frame.getMaps())
            : ModifierStackWalk.timeline(form, null, ModifierKeyframeContext.FORM_DEFAULTS, null);

        return timeline.isEmpty() ? null : new StepSource(timeline, armed ? frame.getTick() : Float.NaN, StepAgeShift.of(entity));
    }

    private static ModelPhysicsConfig.Wind resolveWindDirection(ModelPhysicsConfig.Wind wind, Matrix4f baseTransform)
    {
        if (wind == null || !wind.local() || !wind.active() || baseTransform == null)
        {
            return wind;
        }

        Vector3f dir = new Vector3f(wind.x(), wind.y(), wind.z());

        baseTransform.transformDirection(dir);

        return new ModelPhysicsConfig.Wind(wind.strength(), dir.x, dir.y, dir.z, wind.turbulence(), wind.turbulenceSpeed(), wind.turbulenceScale(), false);
    }

    private static void applyCompiled(Level world, int age, float transition, IModel model, ModelInstance instance, ModelForm form, List<ModelPhysicsCache.CompiledChain> compiledChains, ModelPhysicsConfig.Wind wind, Map<String, JointDoF> constraints, InstanceState state, Matrix4f baseTransform, StepSource steps)
    {
        Set<String> wanted = new HashSet<>();
        Set<String> chainIds = new HashSet<>();

        for (ModelPhysicsCache.CompiledChain chain : compiledChains)
        {
            chainIds.add(chain.id());
            wanted.addAll(chain.chainRootToEnd());

            if (chain.targetBone() != null && !chain.targetBone().isEmpty())
            {
                wanted.add(chain.targetBone());
            }
        }

        if (!state.chains.isEmpty())
        {
            Iterator<String> it = state.chains.keySet().iterator();

            while (it.hasNext())
            {
                if (!chainIds.contains(it.next()))
                {
                    it.remove();
                }
            }
        }

        Map<String, PivotFrame> frames = new HashMap<>(wanted.size() * 2);
        ModelPivotFrames.collect(model, wanted, frames, baseTransform);

        for (ModelPhysicsCache.CompiledChain chain : compiledChains)
        {
            applyChain(world, age, transition, model, instance, form, chain, wind, constraints, frames, state, steps);
        }
    }

    private static void applyChain(Level world, int age, float transition, IModel model, ModelInstance instance, ModelForm form, ModelPhysicsCache.CompiledChain chain, ModelPhysicsConfig.Wind wind, Map<String, JointDoF> constraints, Map<String, PivotFrame> frames, InstanceState instanceState, StepSource steps)
    {
        List<String> ids = chain.chainRootToEnd();
        int pivotCount = ids.size();
        int pointCount = pivotCount + 1;

        if (pivotCount < 1)
        {
            return;
        }

        PhysicsControl control = PhysicsControl.DEFAULT;

        if (form != null)
        {
            FormBone bone = form.bones.getBone(ids.get(0));

            if (bone != null)
            {
                control = bone.physics.get();
            }
        }

        if (!control.enabled)
        {
            return;
        }

        float weight = control.weight;

        if (weight <= 0F)
        {
            return;
        }

        /* The clock of the chain: the real one, or the stepped one of the Physics group for the bone it starts at. The simulation then
         * advances by the ticks of a step at once and the drawn state holds until the next one. */
        if (steps != null)
        {
            /* What the Procedural group of a Step put behind is given back: the physics answer to their own chip */
            float clock = age + transition + steps.lag();
            float lookup = Float.isNaN(steps.lookup()) ? clock : steps.lookup();
            float stepped = clock - (lookup - steps.timeline().timeOf(TimeTarget.physics("", ids.get(0)), lookup));

            if (stepped != age + transition)
            {
                age = (int) Math.floor(stepped);
                transition = stepped - age;
            }
        }

        float gravity = control.gravity;
        float damping = control.damping;
        float stiffness = control.stiffness;

        ChainState state = instanceState.chains.computeIfAbsent(chain.id(), (k) -> new ChainState());

        if (state.pos == null || state.pos.length != pointCount)
        {
            state.pos = new Vector3f[pointCount];
            state.prev = new Vector3f[pointCount];
            state.settledLocal = new Vector3f[pointCount];
            state.settledPrevLocal = new Vector3f[pointCount];
            state.render = new Vector3f[pointCount];
            state.poseLocal = new Vector3f[pointCount];

            for (int i = 0; i < pointCount; i++)
            {
                state.pos[i] = new Vector3f();
                state.prev[i] = new Vector3f();
                state.settledLocal[i] = new Vector3f();
                state.settledPrevLocal[i] = new Vector3f();
                state.render[i] = new Vector3f();
                state.poseLocal[i] = new Vector3f();
            }

            state.lastAge = Integer.MIN_VALUE;
        }

        List<PivotFrame> chainFrames = new ArrayList<>(pivotCount);

        for (int i = 0; i < pivotCount; i++)
        {
            PivotFrame frame = frames.get(ids.get(i));

            if (frame == null)
            {
                return;
            }

            chainFrames.add(frame);
        }

        PivotFrame rootFrame = chainFrames.get(0);
        Vector3f anchor = rootFrame.position();
        Quaternionf anchorRotation = rootFrame.worldRotation();

        Vector3f target = null;

        if (form != null)
        {
            String rootBone = ids.get(0);
            Vector3f worldPos = form.physicsTargetOverrides.get(rootBone);

            if (worldPos != null)
            {
                float targetWeight = form.physicsTargetWeights.getOrDefault(rootBone, 1F);

                if (targetWeight >= 1F)
                {
                    target = new Vector3f(worldPos);
                }
                else if (targetWeight > 0F)
                {
                    Vector3f tip = state.pos[state.pos.length - 1];

                    target = state.lastAge == Integer.MIN_VALUE
                        ? new Vector3f(worldPos)
                        : new Vector3f(tip).lerp(worldPos, targetWeight);
                }
            }
        }

        if (target != null)
        {
            if (state.lastAge == Integer.MIN_VALUE)
            {
                state.pos[state.pos.length - 1].set(target);
                state.prev[state.pos.length - 1].set(target);
            }
        }
        else if (chain.targetBone() != null && !chain.targetBone().isEmpty())
        {
            PivotFrame targetFrame = frames.get(chain.targetBone());

            if (targetFrame != null)
            {
                target = targetFrame.position();

                if (state.lastAge == Integer.MIN_VALUE)
                {
                    state.pos[state.pos.length - 1].set(target);
                    state.prev[state.pos.length - 1].set(target);
                }
            }
        }

        ChainSolver.computePoseTargets(model, ids, chainFrames, chain.restLengths(), anchor, anchorRotation, target != null, state);
        ChainSolver.step(world, age, transition, model, ids, chain, gravity, damping, stiffness, wind, constraints, anchor, anchorRotation, chainFrames.get(0).parentRotation(), target, chainFrames, state);

        Vector3f[] positions = ChainSolver.renderInterpolate(state, state.renderAlpha, anchor, anchorRotation, target);
        ModelRotationBlender.applyWeightedRotations(model, chainFrames.get(0).parentRotation(), ids, positions, weight);
    }
}
