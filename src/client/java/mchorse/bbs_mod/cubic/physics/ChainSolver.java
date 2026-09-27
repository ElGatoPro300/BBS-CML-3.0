package mchorse.bbs_mod.cubic.physics;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ik.JointDoF;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.utils.joml.Matrices;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

/**
 * The per-chain bone-physics solver.
 */
final class ChainSolver
{
    static final float EPS = 1.0e-6f;

    private static final float BASE_GRAVITY = 0.08F;
    private static final float TIP_STIFFNESS_SCALE = 0.4F;
    private static final float COLLISION_FRICTION = 0.5F;
    private static final float COLLISION_MAX_ANCHOR_STEP = 0.25F;
    private static final int SUBSTEPS_PER_TICK = 3;
    private static final float PHYSICS_STEP = 1F / SUBSTEPS_PER_TICK;
    private static final int PHYSICS_MAX_STEPS = 30;
    private static final int MAX_TICK_CATCHUP = 4;
    private static final int SETTLE_MAX_SUBSTEPS = 180;
    private static final float SETTLE_EPS = 1.0e-4F;
    private static final float SETTLE_DAMPING = 0.5F;

    private ChainSolver()
    {
    }

    static void computePoseTargets(IModel model, List<String> ids, List<PivotFrame> chainFrames, float[] lengths, Vector3f anchor, Quaternionf anchorRotation, boolean hardTarget, ChainState state)
    {
        Vector3f[] poseLocal = state.poseLocal;
        int pivotCount = chainFrames.size();

        if (poseLocal == null || poseLocal.length != pivotCount + 1)
        {
            return;
        }

        Quaternionf invAnchor = new Quaternionf(anchorRotation).invert();
        Vector3f tmp = new Vector3f();

        poseLocal[0].set(0F, 0F, 0F);

        for (int i = 1; i < pivotCount; i++)
        {
            tmp.set(chainFrames.get(i).position()).sub(anchor);
            poseLocal[i].set(invAnchor.transform(tmp));
        }

        int tip = poseLocal.length - 1;

        if (hardTarget)
        {
            poseLocal[tip].set(poseLocal[pivotCount - 1]);
            return;
        }

        Vector3f tipDir = lengths != null && lengths.length >= pivotCount ? tipRestDirection(model, ids) : null;

        if (tipDir == null || tipDir.lengthSquared() < EPS * EPS)
        {
            poseLocal[tip].set(poseLocal[pivotCount - 1]);
            return;
        }

        PivotFrame lastFrame = chainFrames.get(pivotCount - 1);
        new Quaternionf(lastFrame.worldRotation()).transform(tipDir.normalize()).mul(lengths[pivotCount - 1]);
        tmp.set(lastFrame.position()).add(tipDir).sub(anchor);
        poseLocal[tip].set(invAnchor.transform(tmp));
    }

    static Vector3f[] renderInterpolate(ChainState state, float transition, Vector3f liveAnchor, Quaternionf liveAnchorRotation, Vector3f target)
    {
        Vector3f[] render = state.render;
        Vector3f[] settled = state.settledLocal;
        Vector3f[] settledPrev = state.settledPrevLocal;

        if (render == null || settled == null || settledPrev == null || render.length != settled.length || settledPrev.length != settled.length)
        {
            return state.pos;
        }

        float alpha = clamp01(transition);

        Vector3f dir = new Vector3f();
        Vector3f dirCurr = new Vector3f();
        Quaternionf segRot = new Quaternionf();
        Quaternionf frac = new Quaternionf();

        render[0].set(liveAnchor);

        for (int i = 0; i + 1 < render.length; i++)
        {
            dir.set(settledPrev[i + 1]).sub(settledPrev[i]);
            dirCurr.set(settled[i + 1]).sub(settled[i]);

            float lenPrev = dir.length();
            float lenCurr = dirCurr.length();
            float len = lenPrev + (lenCurr - lenPrev) * alpha;

            boolean okPrev = lenPrev > EPS;
            boolean okCurr = lenCurr > EPS;

            if (okPrev && okCurr)
            {
                dir.div(lenPrev);
                dirCurr.div(lenCurr);
                segRot.rotationTo(dir, dirCurr);
                frac.identity().slerp(segRot, alpha).transform(dir);
            }
            else if (okCurr)
            {
                dir.set(dirCurr).div(lenCurr);
            }
            else if (okPrev)
            {
                dir.div(lenPrev);
            }
            else
            {
                render[i + 1].set(render[i]);
                continue;
            }

            liveAnchorRotation.transform(dir);
            render[i + 1].set(render[i]).add(dir.mul(len));
        }

        if (target != null)
        {
            render[render.length - 1].set(target);
        }

        return render;
    }

    private static void copyPositions(Vector3f[] src, Vector3f[] dst)
    {
        for (int i = 0; i < src.length; i++)
        {
            dst[i].set(src[i]);
        }
    }

    private static void snapshotLocal(Vector3f[] pos, Vector3f anchor, Quaternionf anchorRotation, Vector3f[] out)
    {
        Quaternionf inv = new Quaternionf(anchorRotation).invert();

        for (int i = 0; i < pos.length; i++)
        {
            out[i].set(pos[i]).sub(anchor);
            inv.transform(out[i]);
        }
    }

    static void step(World world, int age, float transition, IModel model, List<String> ids, ModelPhysicsCache.CompiledChain chain, float gravityMul, float dampingValue, float stiffnessValue, ModelPhysicsConfig.Wind wind, Map<String, JointDoF> constraints, Vector3f anchorPosition, Quaternionf anchorRotation, Quaternionf parentRotation, Vector3f targetPosition, List<PivotFrame> chainFrames, ChainState state)
    {
        Vector3f newAnchor = anchorPosition;
        Quaternionf newAnchorRotation = anchorRotation;
        float[] lengths = chain.restLengths();

        if (lengths == null || lengths.length != state.pos.length - 1)
        {
            return;
        }

        boolean firstSight = state.lastAge == Integer.MIN_VALUE;
        int delta = firstSight ? 0 : age - state.lastAge;

        if (!firstSight && delta == 0)
        {
            state.renderAlpha = clamp01(transition);
            return;
        }

        boolean settle = firstSight || delta < 0 || delta > MAX_TICK_CATCHUP;

        if (settle)
        {
            seedFromPose(state, chainFrames, lengths, newAnchor, newAnchorRotation);
        }

        float gravity = BASE_GRAVITY * gravityMul;
        float damping = settle ? Math.max(clamp01(dampingValue), SETTLE_DAMPING) : clamp01(dampingValue);
        int iterations = chain.iterations();
        boolean collisions = chain.collisions() && world != null && chain.radius() > 0F;
        float radius = chain.radius();
        boolean hardTarget = targetPosition != null;
        int last = state.pos.length - 1;

        int steps = settle ? SETTLE_MAX_SUBSTEPS : delta * SUBSTEPS_PER_TICK;

        if (!settle && steps > PHYSICS_MAX_STEPS)
        {
            steps = PHYSICS_MAX_STEPS;
        }

        state.renderAlpha = clamp01(transition);

        float h = PHYSICS_STEP;
        float dampMul = (float) Math.pow(1F - damping, h);
        float gravityScale = h * h;

        Vector3f gravityVec = new Vector3f();
        PhysicsForces.computeGravityDirection(chain, parentRotation, gravity, gravityVec);
        float gravityX = gravityVec.x * gravityScale;
        float gravityY = gravityVec.y * gravityScale;
        float gravityZ = gravityVec.z * gravityScale;

        Vector3f windDir = new Vector3f();
        float windMagnitude = PhysicsForces.prepareWind(wind, BASE_GRAVITY, windDir);
        boolean hasWind = windMagnitude > 0F;
        Vector3f windVec = hasWind ? new Vector3f() : null;
        int startAge = settle ? age : state.lastAge;

        float[] stiffStep = computeStiffnessSteps(clamp01(stiffnessValue), state.pos.length, h);

        boolean limits = constraints != null && !constraints.isEmpty();
        PhysicsRig rig = limits ? PhysicsRig.of(model) : null;

        if (rig == null)
        {
            limits = false;
        }

        Vector3f startAnchor = new Vector3f(state.anchor);
        Quaternionf startAnchorRotation = new Quaternionf(state.anchorRotation);
        Vector3f stepAnchor = new Vector3f();
        Quaternionf stepAnchorRotation = new Quaternionf();
        Vector3f vel = new Vector3f();

        Vector3f poseDir = new Vector3f();
        Vector3f curDir = new Vector3f();

        BlockPos.Mutable mutable = collisions ? new BlockPos.Mutable() : null;

        copyPositions(state.settledLocal, state.settledPrevLocal);

        for (int s = 0; s < steps; s++)
        {
            float progress = (s + 1) / (float) steps;
            float filmTime = settle ? age : startAge + (s + 1) * h;
            stepAnchor.set(startAnchor).lerp(newAnchor, progress);
            stepAnchorRotation.set(startAnchorRotation).slerp(newAnchorRotation, progress);

            state.anchor.set(stepAnchor);
            state.anchorRotation.set(stepAnchorRotation);
            state.pos[0].set(stepAnchor);
            state.prev[0].set(stepAnchor);

            for (int i = 1; i < state.pos.length; i++)
            {
                Vector3f p = state.pos[i];
                Vector3f prev = state.prev[i];

                vel.set(p).sub(prev).mul(dampMul);
                prev.set(p);
                p.add(vel);
                p.x += gravityX;
                p.y += gravityY;
                p.z += gravityZ;

                if (hasWind)
                {
                    PhysicsForces.windForceAt(windDir, windMagnitude, wind, filmTime, p, windVec);
                    p.x += windVec.x * gravityScale;
                    p.y += windVec.y * gravityScale;
                    p.z += windVec.z * gravityScale;
                }

                if (collisions)
                {
                    clampTunnelStep(world, mutable, p, prev, radius);
                }
            }

            solveSpring(state.pos, stepAnchorRotation, state.poseLocal, stiffStep, poseDir, curDir);

            for (int iter = 0; iter < iterations; iter++)
            {
                if (hardTarget)
                {
                    state.pos[last].set(targetPosition);
                }

                lengthBackward(state.pos, lengths, last);
                state.pos[0].set(state.anchor);
                lengthForward(state.pos, lengths);

                if (hardTarget)
                {
                    state.pos[last].set(targetPosition);
                }
            }

            if (limits)
            {
                applyAngleConstraints(rig, ids, state.pos, lengths, constraints, parentRotation);

                if (!collisions)
                {
                    lengthForward(state.pos, lengths);
                    pinEnds(state.pos, state.anchor, targetPosition, last);
                }
            }

            if (collisions)
            {
                resolveCollisions(world, state.pos, state.prev, state.anchor, targetPosition, last, radius);
                lengthForward(state.pos, lengths);
                pinEnds(state.pos, state.anchor, targetPosition, last);
            }

            if (settle && stopped(state.pos, state.prev))
            {
                break;
            }
        }

        snapshotLocal(state.pos, state.anchor, state.anchorRotation, state.settledLocal);

        if (settle)
        {
            copyPositions(state.settledLocal, state.settledPrevLocal);
        }

        state.lastAge = age;
    }

    private static boolean stopped(Vector3f[] pos, Vector3f[] prev)
    {
        for (int i = 1; i < pos.length; i++)
        {
            if (pos[i].distanceSquared(prev[i]) > SETTLE_EPS * SETTLE_EPS)
            {
                return false;
            }
        }

        return true;
    }

    private static void seedFromPose(ChainState state, List<PivotFrame> chainFrames, float[] lengths, Vector3f anchor, Quaternionf anchorRotation)
    {
        state.anchor.set(anchor);
        state.anchorRotation.set(anchorRotation);

        state.pos[0].set(anchor);
        state.prev[0].set(anchor);

        for (int i = 1; i < chainFrames.size(); i++)
        {
            Vector3f p = chainFrames.get(i).position();
            state.pos[i].set(p);
            state.prev[i].set(p);
        }

        Vector3f tipDir = new Vector3f();

        if (chainFrames.size() >= 2)
        {
            tipDir.set(state.pos[chainFrames.size() - 1]).sub(state.pos[chainFrames.size() - 2]);

            if (tipDir.lengthSquared() < EPS * EPS)
            {
                tipDir.set(0F, -1F, 0F);
            }
            else
            {
                tipDir.normalize();
            }
        }
        else
        {
            tipDir.set(0F, -1F, 0F);
        }

        state.pos[state.pos.length - 1].set(state.pos[chainFrames.size() - 1]).add(tipDir.mul(lengths[lengths.length - 1]));
        state.prev[state.prev.length - 1].set(state.pos[state.pos.length - 1]);

        snapshotLocal(state.pos, anchor, anchorRotation, state.settledLocal);
        copyPositions(state.settledLocal, state.settledPrevLocal);
    }

    private static void pinEnds(Vector3f[] pos, Vector3f anchor, Vector3f target, int last)
    {
        pos[0].set(anchor);

        if (target != null)
        {
            pos[last].set(target);
        }
    }

    private static void resolveCollisions(World world, Vector3f[] pos, Vector3f[] prev, Vector3f anchor, Vector3f target, int last, float radius)
    {
        int to = target != null ? last : pos.length;

        ModelPhysicsWorldCollisions.resolve(world, pos, prev, 1, to, radius, COLLISION_FRICTION);
        pinEnds(pos, anchor, target, last);
    }

    private static float[] computeStiffnessSteps(float baseStiffness, int pointCount, float h)
    {
        float[] out = new float[pointCount];

        if (baseStiffness <= 0F || pointCount <= 1)
        {
            return out;
        }

        int freeCount = pointCount - 1;

        for (int i = 1; i < pointCount; i++)
        {
            float t = freeCount <= 1 ? 0F : (i - 1) / (float) (freeCount - 1);
            float falloff = 1F - (1F - TIP_STIFFNESS_SCALE) * t;
            float perTick = baseStiffness * falloff;

            out[i] = 1F - (float) Math.pow(1F - perTick, h);
        }

        return out;
    }

    private static void clampTunnelStep(World world, BlockPos.Mutable mutable, Vector3f p, Vector3f prev, float radius)
    {
        float dx = p.x - prev.x;
        float dy = p.y - prev.y;
        float dz = p.z - prev.z;

        float maxStep = Math.max(COLLISION_MAX_ANCHOR_STEP, radius * 2F);
        float lenSq = dx * dx + dy * dy + dz * dz;

        if (lenSq <= maxStep * maxStep)
        {
            return;
        }

        int minBX = MathHelper.floor(Math.min(prev.x, p.x) - radius);
        int minBY = MathHelper.floor(Math.min(prev.y, p.y) - radius);
        int minBZ = MathHelper.floor(Math.min(prev.z, p.z) - radius);
        int maxBX = MathHelper.floor(Math.max(prev.x, p.x) + radius);
        int maxBY = MathHelper.floor(Math.max(prev.y, p.y) + radius);
        int maxBZ = MathHelper.floor(Math.max(prev.z, p.z) + radius);

        if (!ModelPhysicsWorldCollisions.hasFullCubeInAabb(world, mutable, minBX, minBY, minBZ, maxBX, maxBY, maxBZ))
        {
            return;
        }

        float inv = maxStep / (float) Math.sqrt(lenSq);
        p.x = prev.x + dx * inv;
        p.y = prev.y + dy * inv;
        p.z = prev.z + dz * inv;
    }

    private static void solveSpring(Vector3f[] pos, Quaternionf anchorRotation, Vector3f[] poseLocal, float[] stiffStep, Vector3f poseDir, Vector3f curDir)
    {
        int last = pos.length - 1;

        for (int i = 1; i <= last; i++)
        {
            float k = stiffStep[i];

            if (k <= 0F)
            {
                continue;
            }

            curDir.set(pos[i]).sub(pos[i - 1]);

            float curLen = curDir.length();

            if (curLen < EPS)
            {
                continue;
            }

            poseDir.set(poseLocal[i]).sub(poseLocal[i - 1]);
            anchorRotation.transform(poseDir);

            float poseLen = poseDir.length();

            if (poseLen < EPS)
            {
                continue;
            }

            poseDir.div(poseLen);
            curDir.div(curLen);
            curDir.lerp(poseDir, k);

            float blendLen = curDir.length();

            if (blendLen < EPS)
            {
                curDir.set(poseDir);
            }
            else
            {
                curDir.div(blendLen);
            }

            pos[i].set(pos[i - 1]).add(curDir.mul(curLen));
        }
    }

    private static void lengthBackward(Vector3f[] pos, float[] lengths, int last)
    {
        Vector3f dir = new Vector3f();

        for (int i = last - 1; i >= 0; i--)
        {
            Vector3f a = pos[i];
            Vector3f b = pos[i + 1];

            dir.set(a).sub(b);

            float lenSq = dir.lengthSquared();

            if (lenSq < EPS * EPS)
            {
                continue;
            }

            dir.mul((float) (lengths[i] / Math.sqrt(lenSq)));
            a.set(b).add(dir);
        }
    }

    private static void lengthForward(Vector3f[] pos, float[] lengths)
    {
        Vector3f dir = new Vector3f();

        for (int i = 1; i < pos.length; i++)
        {
            Vector3f a = pos[i - 1];
            Vector3f b = pos[i];

            dir.set(b).sub(a);

            float lenSq = dir.lengthSquared();

            if (lenSq < EPS * EPS)
            {
                continue;
            }

            dir.mul((float) (lengths[i - 1] / Math.sqrt(lenSq)));
            b.set(a).add(dir);
        }
    }

    private static void applyAngleConstraints(PhysicsRig rig, List<String> ids, Vector3f[] pos, float[] lengths, Map<String, JointDoF> constraints, Quaternionf rootParentRotation)
    {
        int boneCount = ids.size();

        if (boneCount == 0 || pos == null || pos.length < 2 || lengths == null || lengths.length < 1 || rootParentRotation == null)
        {
            return;
        }

        Quaternionf parentWorld = new Quaternionf(rootParentRotation);

        for (int i = 0; i < boneCount; i++)
        {
            String boneId = ids.get(i);
            String childId = i + 1 < boneCount ? ids.get(i + 1) : null;
            JointDoF c = boneId == null ? null : constraints.get(boneId);

            Vector3f restDirLocal = rig.restDirectionLocal(boneId, childId);

            if (restDirLocal == null)
            {
                return;
            }

            Vector3f desiredDirWorld = new Vector3f(pos[i + 1]).sub(pos[i]);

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

            Quaternionf localRot = Matrices.fromToMirroredX(restDirLocal, desiredDirLocal);
            Quaternionf applied = localRot;

            if (c != null && (c.limitX || c.limitY || c.limitZ))
            {
                Vector3f eulerDeg = Matrices.toEulerZYXDegrees(localRot);

                float minX = c.minX;
                float minY = c.minY;
                float minZ = c.minZ;
                float maxX = c.maxX;
                float maxY = c.maxY;
                float maxZ = c.maxZ;

                if (minX > maxX) { float t = minX; minX = maxX; maxX = t; }
                if (minY > maxY) { float t = minY; minY = maxY; maxY = t; }
                if (minZ > maxZ) { float t = minZ; minZ = maxZ; maxZ = t; }

                eulerDeg.x = c.limitX ? clampAngleArc(eulerDeg.x, minX, maxX) : eulerDeg.x;
                eulerDeg.y = c.limitY ? clampAngleArc(eulerDeg.y, minY, maxY) : eulerDeg.y;
                eulerDeg.z = c.limitZ ? clampAngleArc(eulerDeg.z, minZ, maxZ) : eulerDeg.z;

                applied = Matrices.toQuaternionZYXDegrees(eulerDeg.x, eulerDeg.y, eulerDeg.z);
                Vector3f dirLocal = new Vector3f(restDirLocal);
                applied.transform(dirLocal);
                parentWorld.transform(dirLocal);

                if (dirLocal.lengthSquared() >= EPS * EPS)
                {
                    dirLocal.normalize().mul(lengths[i]);
                    pos[i + 1].set(pos[i]).add(dirLocal);
                }
            }

            parentWorld.mul(applied);
        }
    }

    private static float clampAngleArc(float angle, float min, float max)
    {
        if (angle >= min && angle <= max)
        {
            return angle;
        }

        return circularDistance(angle, min) <= circularDistance(angle, max) ? min : max;
    }

    private static float circularDistance(float a, float b)
    {
        float d = Math.abs(a - b) % 360F;

        return d > 180F ? 360F - d : d;
    }

    private static float clamp01(float v)
    {
        if (v < 0F)
        {
            return 0F;
        }

        return v > 1F ? 1F : v;
    }

    private static Vector3f tipRestDirection(IModel model, List<String> ids)
    {
        PhysicsRig rig = PhysicsRig.of(model);

        return rig == null ? null : rig.tipRestDirectionLocal(ids);
    }
}
