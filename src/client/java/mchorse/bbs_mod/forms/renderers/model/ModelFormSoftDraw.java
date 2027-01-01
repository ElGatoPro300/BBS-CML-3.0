package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawGate;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawQueue;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftOwnerStamp;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.LimbMesh;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.rendering.soft.NoshadingPolicy;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftInside;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.renderer.CompiledShaderProgram;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Sends the mesh of a model form to a queue instead of drawing it in the
 * middle of the entity pass. Two queues, two reasons:
 * <ul>
 *     <li><b>Soft queue</b> (translucent): drawn later, back to front, so a soft
 *     form no longer writes depth over opaque geometry drawn after it. A soft
 *     form is one entry; an opaque form with soft bones sends each soft bone as
 *     its own entry, with a depth-only stamp when there are several.</li>
 *     <li><b>Post-composite queue</b> (No shading, Iris only): the form, or only
 *     the limbs that ask for it, is withheld from the shader pack pass and drawn
 *     after the pack composed the frame with the BBS model shader, so the pack
 *     lighting and shadows do not touch it. Opaque limbs go in one entry, soft
 *     limbs one each.</li>
 * </ul>
 * Limbs that are in neither queue stay on the live path. Cubic and BOBJ models are
 * deferred: they can be put back into the exact pose of the moment (several
 * forms share one model instance, see {@link ModelPoseSnapshot} and
 * {@link BobjPoseSnapshot}). A BOBJ is one skinned mesh and goes as one entry
 * ({@link BobjSoftDraw}). Other model kinds keep drawing live.
 */
public final class ModelFormSoftDraw
{
    /** The most pieces one limb may be split into; one with more is sorted as a whole and drawn at once, with its pieces in order. The others are not affected. */
    private static final int MAX_PIECES_PER_LIMB = 8;

    /** How much nearer than the nearest limb piece the depth stamp sorts, in blocks: enough for the armor of the form to come before it. */
    private static final double STAMP_LEAD = 0.6D;

    /** How far outside the box of a limb the camera still counts as inside it, in blocks. */
    private static final float INSIDE_MARGIN = 0.02F;

    /** A mesh draw whose geometry step can be wrapped (to draw it once per face pass) without repeating the effects around it. */
    @FunctionalInterface
    public interface MeshDraw
    {
        Runnable wrap(UnaryOperator<Runnable> geometry);
    }

    /**
     * What the pipeline asks the queues to draw. The two factories build the draw for the shader program
     * they are given and are called when a draw is queued (or drawn live), so they can snapshot what the
     * form states change.
     *
     * @param formNoshading whether the form asks for no shading (its limbs may ask on their own too)
     * @param pieceSort     whether a limb with several cubes may be sorted cube by cube (off when the colour effects are not neutral: they repeat per entry)
     * @param glows         whether the colour effects have a glow, which a form drawn in pieces adds once after the depth stamp, on its nearest surface
     * @param program       the program of the live path (the pack entity program under Iris)
     * @param bbsProgram    the BBS model shader, used by the no shading draws
     * @param mesh          builds the mesh draw (with the colour effects) for a program
     * @param stamp         builds a draw of the whole mesh without effects, the depth-only stamp
     * @param shell         draws the outline (Geometry) of the visible limbs, or {@code null} when the form has none or draws it with its
     *                      color effects; it runs once, right after the depth stamp, when the colour of the limbs leaves depth alone
     * @param bodyHidden    whether the body has no opacity but something of the form still shows (the shells of an outline that an alpha does not reach): the form is drawn with no body, as one entry
     *                      when its shells are soft or ask for no shading, else live
     * @param shellAlpha    the highest opacity a group of shells has, which decides the queue of a form with {@code bodyHidden}
     */
    public record Request(
        ModelInstance model,
        PoseStack stack,
        float alpha,
        boolean ui,
        boolean picking,
        boolean formNoshading,
        boolean pieceSort,
        boolean glows,
        boolean glints,
        Supplier<CompiledShaderProgram> program,
        Supplier<CompiledShaderProgram> bbsProgram,
        Function<Supplier<CompiledShaderProgram>, MeshDraw> mesh,
        Function<Supplier<CompiledShaderProgram>, Runnable> stamp,
        Runnable shell,
        boolean bodyHidden,
        float shellAlpha
    )
    {}

    /**
     * @return {@code true} if the mesh was handled here (queued, plus the live part drawn) and the caller
     *         must not draw it
     */
    public boolean submit(Request request)
    {
        this.boneLimbs.clear();

        /* An invisible body with shells to show is not discarded: the pipeline draws it at once, leaving the body out (the shells are not sorted, as an outline is never deferred) */
        if (request.bodyHidden())
        {
            return this.submitHidden(request);
        }

        /* A fully transparent form draws nothing: its invisible fragments would still write depth and erase what is
         * drawn after them. Previews and picking keep the mesh, so the form can still be seen and picked there. */
        if (!request.ui() && !request.picking() && SoftOpacityPolicy.classify(request.alpha()) == SoftClass.HIDDEN)
        {
            return true;
        }

        if (request.model().model instanceof BOBJModel bobj)
        {
            return this.bobjDraw.submit(request, bobj);
        }

        if (!(request.model().model instanceof Model cubic))
        {
            return false;
        }

        SoftTransparency soft = BBSModClient.getSoftTransparency();
        SoftDrawGate gate = soft.getGate();
        boolean softPossible = gate.canDefer(request.ui(), request.picking());
        boolean noshadingPossible = gate.canDeferPostComposite(request.ui(), request.picking());

        if (!softPossible && !noshadingPossible)
        {
            return false;
        }

        /* Models with an explicit layer order (such as Mine-imator rigs with depth-mask eye/mouth cutouts)
         * must preserve their sequential OrderedCubicRenderer pass rather than splitting bones into distance-sorted units. */
        if (cubic instanceof ModelRenderOrder order)
        {
            if (noshadingPossible && request.formNoshading() && gate.shouldDeferPostComposite(request.alpha(), true, request.ui(), request.picking()))
            {
                this.deferOrderedForm(soft.getPostComposite(), request, cubic, request.bbsProgram());

                return true;
            }

            if (softPossible && SoftOpacityPolicy.isSoft(request.alpha()))
            {
                this.deferOrderedForm(soft.getQueue(), request, cubic, request.program());

                return true;
            }

            return softPossible && this.deferOrderedLimbs(soft.getQueue(), request, cubic, order);
        }

        /* A nearly opaque soft form is one entry that writes depth (the nearest surface wins in any order); a more
         * translucent one is sorted limb by limb below, so its inner surfaces stay visible. */
        if (SoftOpacityPolicy.isSoft(request.alpha()) && SoftOpacityPolicy.isNearlyOpaque(request.alpha()))
        {
            if (noshadingPossible && request.formNoshading() && gate.shouldDeferPostComposite(request.alpha(), true, request.ui(), request.picking()))
            {
                this.deferForm(soft.getPostComposite(), request, cubic, request.bbsProgram(), true, true);

                return true;
            }

            if (softPossible)
            {
                this.deferForm(soft.getQueue(), request, cubic, request.program(), true, false);

                return true;
            }

            return false;
        }

        return this.deferBones(soft, request, cubic, softPossible, noshadingPossible);
    }

    /**
     * A form with no body and shells that show: one entry, with the opacity of the shells instead of the one of the body, so the shells are sorted with the other soft forms (they are soft) or drawn
     * after the pack composed the frame (the form asks for no shading). Opaque shells, or a model that is not made of cubes, are drawn live.
     */
    private boolean submitHidden(Request request)
    {
        if (request.model().model instanceof BOBJModel bobj)
        {
            return this.bobjDraw.submitShells(request, bobj);
        }

        if (!(request.model().model instanceof Model cubic))
        {
            return false;
        }

        SoftTransparency soft = BBSModClient.getSoftTransparency();
        SoftDrawGate gate = soft.getGate();
        Request shells = new Request(request.model(), request.stack(), request.shellAlpha(), request.ui(), request.picking(), request.formNoshading(), request.pieceSort(), request.glows(), request.glints(),
            request.program(), request.bbsProgram(), request.mesh(), request.stamp(), request.shell(), true, request.shellAlpha());

        if (gate.canDeferPostComposite(request.ui(), request.picking()) && request.formNoshading() && gate.shouldDeferPostComposite(request.shellAlpha(), true, request.ui(), request.picking()))
        {
            this.deferForm(soft.getPostComposite(), shells, cubic, request.bbsProgram(), true, true);

            return true;
        }

        if (gate.canDefer(request.ui(), request.picking()) && SoftOpacityPolicy.isSoft(request.shellAlpha()))
        {
            this.deferForm(soft.getQueue(), shells, cubic, request.program(), true, false);

            return true;
        }

        return false;
    }

    /**
     * An opaque form with an explicit layer order and translucent limbs: the ones after its depth masks go in one entry, in their
     * order, so they do not hide with their depth what is drawn after the form. The others are drawn now, as the masks need them.
     */
    private boolean deferOrderedLimbs(SoftDrawQueue queue, Request request, Model cubic, ModelRenderOrder order)
    {
        Set<ModelGroup> limbs = new HashSet<>();

        for (ModelGroup group : order.getGroupsAfterMasks())
        {
            if (!(group.cubes.isEmpty() && group.meshes.isEmpty()) && SoftOpacityPolicy.classifyBone(request.alpha(), group.color.a) == SoftClass.SOFT)
            {
                limbs.add(group);
            }
        }

        if (limbs.isEmpty())
        {
            return false;
        }

        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());

        pose.restrictVisible((group) -> !limbs.contains(group)).during(request.mesh().apply(request.program()).wrap(UnaryOperator.identity()));
        this.deferOrdered(queue, request, pose.restrictVisible(limbs::contains), request.program());

        return true;
    }

    private void deferOrderedForm(SoftDrawQueue queue, Request request, Model cubic, Supplier<CompiledShaderProgram> program)
    {
        this.deferOrdered(queue, request, ModelPoseSnapshot.capture(cubic.getAllGroups()), program);
    }

    private void deferOrdered(SoftDrawQueue queue, Request request, ModelPoseSnapshot pose, Supplier<CompiledShaderProgram> program)
    {
        SoftReplay replay = SoftReplay.of(request.model(), request.stack(), false);
        SoftSortKey key = SoftSortKey.of(0D, SoftFlatDraw.eyeDistanceSq(request.stack()));
        MeshDraw draw = request.mesh().apply(program);

        queue.submit(new SoftDrawSpec(key, true).withAlpha(request.alpha()), () -> pose.during(() -> replay.run(draw)));
    }

    private void deferForm(SoftDrawQueue queue, Request request, Model cubic, Supplier<CompiledShaderProgram> program, boolean soft, boolean postComposite)
    {
        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());
        /* One entry that writes depth with its body, as a BOBJ model is: the draw does what the live path does (the glow of the outline before the body, its depth after it) */
        SoftReplay replay = SoftReplay.of(request.model(), request.stack(), soft).post(postComposite).asWhole();
        SoftSortKey key = SoftSortKey.of(0D, SoftFlatDraw.eyeDistanceSq(request.stack()));
        MeshDraw draw = request.mesh().apply(program);

        queue.submit(SoftDrawSpec.forAlpha(request.alpha(), key), () -> pose.during(() -> replay.run(draw)));
    }

    /** The bones of an opaque form, sorted into the live path, the soft queue and the post-composite queue. */
    private boolean deferBones(SoftTransparency queues, Request request, Model cubic, boolean softPossible, boolean noshadingPossible)
    {
        SoftDrawGate gate = queues.getGate();
        List<ModelGroup> softBones = new ArrayList<>();
        List<ModelGroup> noshadingSoft = new ArrayList<>();
        List<ModelGroup> noshadingOpaque = new ArrayList<>();
        Set<ModelGroup> hidden = new HashSet<>();
        Set<ModelGroup> live = new HashSet<>();

        for (ModelGroup group : cubic.getAllGroups())
        {
            if (!group.visible || (group.cubes.isEmpty() && group.meshes.isEmpty()))
            {
                continue;
            }

            float boneAlpha = SoftOpacityPolicy.effectiveAlpha(request.alpha(), group.color.a);
            SoftClass bone = SoftOpacityPolicy.classifyBone(request.alpha(), group.color.a);

            if (bone == SoftClass.HIDDEN)
            {
                hidden.add(group);
            }
            else if (noshadingPossible && gate.shouldDeferPostComposite(boneAlpha, NoshadingPolicy.effectiveFlag(request.formNoshading(), group.noshadingOpacity), request.ui(), request.picking()))
            {
                (bone == SoftClass.SOFT ? noshadingSoft : noshadingOpaque).add(group);
            }
            else if (softPossible && bone == SoftClass.SOFT)
            {
                softBones.add(group);
            }
            else
            {
                live.add(group);
            }
        }

        if (softBones.isEmpty() && noshadingSoft.isEmpty() && noshadingOpaque.isEmpty())
        {
            if (hidden.isEmpty())
            {
                return false;
            }

            /* Some bones are hidden and the others are opaque: only the opaque ones are drawn, at once. Drawn with the whole model, the hidden bones wrote their depth with no color and erased
             * what is behind them; with every bone hidden nothing is drawn */
            if (!live.isEmpty())
            {
                ModelPoseSnapshot.capture(cubic.getAllGroups()).restrictVisible(live::contains).during(request.mesh().apply(request.program()).wrap(UnaryOperator.identity()));
            }

            return true;
        }

        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());

        /* The bones that stay on the live path are drawn now; the others leave it. */
        if (!live.isEmpty())
        {
            pose.restrictVisible(live::contains).during(request.mesh().apply(request.program()).wrap(UnaryOperator.identity()));
        }

        this.submitSoftBones(queues.getQueue(), request, cubic, pose, softBones, request.program(), true);
        this.submitSoftBones(queues.getPostComposite(), request, cubic, pose, noshadingSoft, request.bbsProgram(), false);

        if (!noshadingOpaque.isEmpty())
        {
            Set<ModelGroup> only = new HashSet<>(noshadingOpaque);
            ModelPoseSnapshot snapshot = pose.restrictVisible(only::contains);
            SoftReplay replay = SoftReplay.of(request.model(), request.stack(), false).post(true);
            MeshDraw draw = request.mesh().apply(request.bbsProgram());

            /* Opaque no shading limbs first (lower render depth), so the soft ones are drawn over them. */
            queues.getPostComposite().submit(
                new SoftDrawSpec(new SoftSortKey(-1D, SoftFlatDraw.eyeDistanceSq(request.stack()), 0), true),
                () -> snapshot.during(() -> replay.run(draw))
            );
        }

        return true;
    }

    /** The centers (eye space) of the soft limb pieces drawn for each bone of the last form submitted, for the armor that dresses it. */
    private final BobjSoftDraw bobjDraw = new BobjSoftDraw();
    private final Map<String, List<SoftArmorPolicy.LimbPoint>> boneLimbs = new HashMap<>();

    /** @return the soft limb pieces of the last submit (every bone), flagged as own for {@code bone}; empty when it was not queued by pieces */
    public List<SoftArmorPolicy.LimbPoint> limbsOf(String bone)
    {
        List<SoftArmorPolicy.LimbPoint> points = new ArrayList<>();

        for (Map.Entry<String, List<SoftArmorPolicy.LimbPoint>> entry : this.boneLimbs.entrySet())
        {
            boolean own = entry.getKey().equals(bone);

            for (SoftArmorPolicy.LimbPoint point : entry.getValue())
            {
                points.add(new SoftArmorPolicy.LimbPoint(point.bone(), point.x(), point.y(), point.z(), own));
            }
        }

        return points;
    }

    /**
     * One sorted unit of a soft limb: the whole limb (piece -1) or one piece of it, with its eye-space distance.
     *
     * @param order  the pieces of a whole limb from the farthest to the nearest, or {@code null} for the order they have
     * @param inside whether the camera is inside the box of the limb, which then shows its faces from within
     */
    private record Unit(ModelGroup bone, int piece, int[] order, Vector3f position, boolean inside, double radius)
    {
        private double distance()
        {
            return SoftSortKey.lengthSq(this.position.x, this.position.y, this.position.z);
        }
    }

    /**
     * One entry per soft unit, sorted by the unit. A limb with several cubes is split into one unit per cube (and
     * one for its meshes) when the effects allow it, the limb has at most {@link #MAX_PIECES_PER_LIMB} pieces and the form
     * budget (the setting {@code soft_sort_pieces}, so a very detailed model cannot flood the queue) is not spent; otherwise the
     * limb is one unit, whose pieces go from the farthest to the nearest in one draw: one for each of them would take longer than all the rest. With several units the colour leaves depth alone and a depth-only stamp follows the nearest.
     */
    private void submitSoftBones(SoftDrawQueue queue, Request request, Model cubic, ModelPoseSnapshot pose, List<ModelGroup> bones, Supplier<CompiledShaderProgram> program, boolean trackRanges)
    {
        if (bones.isEmpty())
        {
            return;
        }

        Set<ModelGroup> soft = new HashSet<>(bones);
        SoftReplay stampReplay = SoftReplay.of(request.model(), request.stack(), true);
        List<Unit> units = this.units(request, cubic, bones);
        boolean writesDepth = SoftOpacityPolicy.boneColorWritesDepth(units.size());
        SoftSortKey nearest = null;
        float faintest = request.alpha();
        /* The pieces of a form with a glow leave depth alone, so the glow waits for the entry after the depth stamp: it reaches the nearest surface only */
        boolean deferGlow = trackRanges && request.glows() && SoftOpacityPolicy.needsDepthStamp(units.size());
        /* The glint over the outline of the pieces waits for the entry after the outline: it is on its rim, and the depth stamp hides what is behind the nearest surface */
        boolean deferGlint = trackRanges && request.glints() && SoftOpacityPolicy.needsDepthStamp(units.size());

        for (Unit unit : units)
        {
            float boneAlpha = SoftOpacityPolicy.effectiveAlpha(request.alpha(), unit.bone().color.a);

            faintest = Math.min(faintest, boneAlpha);
            SoftSortKey key = SoftSortKey.of(0D, unit.distance());

            if (trackRanges)
            {
                this.boneLimbs.computeIfAbsent(unit.bone().id, (id) -> new ArrayList<>()).add(new SoftArmorPolicy.LimbPoint(unit.bone().id, unit.position().x, unit.position().y, unit.position().z, false));
            }

            ModelPoseSnapshot only = unit.piece() < 0 ? pose.onlyOrdered(unit.bone(), unit.order()) : pose.onlyPiece(unit.bone(), unit.piece());
            MeshDraw draw = request.mesh().apply(program);
            boolean writes = writesDepth && SoftOpacityPolicy.writesDepth(boneAlpha);

            SoftReplay replay = SoftReplay.of(request.model(), request.stack(), true, unit.inside()).depth(writes).post(!trackRanges);

            if (nearest == null || key.distanceSq() < nearest.distanceSq())
            {
                nearest = key;
            }

            queue.submit(
                new SoftDrawSpec(key, writes).withAlpha(boneAlpha),
                () -> only.during(() -> SoftTransparencyBrightness.without(deferGlow, () -> replay.run(draw)))
            );
        }

        /* A form with the brightness of the transparency gets the depth stamp too: the brightness is drawn after it, on the nearest surface only */
        boolean brighten = trackRanges && nearest != null && SoftTransparencyBrightness.applies(request.alpha());

        if (nearest == null || (!SoftOpacityPolicy.needsDepthStamp(units.size()) && !brighten))
        {
            return;
        }

        ModelPoseSnapshot all = pose.restrictVisible(soft::contains);
        Runnable draw = request.stamp().apply(program);
        double stampDistance = SoftOpacityPolicy.stampDistanceSq(nearest.distanceSq(), STAMP_LEAD);

        /* A little nearer than the nearest unit, with the armor of the form before it: the stamp is the last soft draw of the actor. */
        queue.submit(new SoftDrawSpec(new SoftSortKey(nearest.renderDepth(), stampDistance, 1), true).withAlpha(faintest), () -> all.during(() -> stampReplay.runStamp(draw)));

        if (trackRanges)
        {
            double[][] reach = new double[units.size()][];

            for (int i = 0; i < reach.length; i++)
            {
                double near = Math.max(0D, Math.sqrt(units.get(i).distance()) - units.get(i).radius());

                reach[i] = new double[] {units.get(i).distance(), near * near};
            }

            SoftOwnerStamp.record(reach);
        }

        /* Several units leave depth alone, so the outline of the soft limbs waits for the stamp: with the front surfaces of the form in the
         * depth buffer only the rim of the shell shows, and what the translucent limbs show of the inside stays untouched */
        if (request.shell() != null && SoftOpacityPolicy.needsDepthStamp(units.size()))
        {
            SoftReplay outline = SoftReplay.of(request.model(), request.stack(), true).post(!trackRanges);
            Runnable shell = trackRanges ? request.shell() : () -> VanillaFormColorPass.forcingNativePrograms(request.shell());

            queue.submit(new SoftDrawSpec(new SoftSortKey(nearest.renderDepth(), stampDistance, 2), false).withAlpha(faintest), () -> all.during(() -> outline.runPlain(shell)));
        }

        if (deferGlint)
        {
            SoftReplay glint = SoftReplay.of(request.model(), request.stack(), true);
            MeshDraw glintDraw = request.mesh().apply(program);

            /* After the outline, so the glint over its rim goes on top of it: the faces behind the nearest surface fail the depth of the stamp */
            queue.submit(new SoftDrawSpec(new SoftSortKey(nearest.renderDepth(), stampDistance, 4), false).withAlpha(faintest), () -> all.during(() -> SoftGlintDefer.only(() -> glint.run(glintDraw))));
        }

        if (brighten || deferGlow)
        {
            SoftReplay lit = SoftReplay.of(request.model(), request.stack(), true);
            MeshDraw brightDraw = request.mesh().apply(program);

            queue.submit(new SoftDrawSpec(new SoftSortKey(nearest.renderDepth(), stampDistance, 3), false).withAlpha(faintest),
                () -> all.during(() -> SoftTransparencyBrightness.only(deferGlow, () -> lit.run(brightDraw))));
        }
    }

    /**
     * The units to sort. A unit's key is the eye-space squared distance of the center of its geometry, not of a
     * pivot: a head pivots at the neck and a torso near it, so their pivots tie or swap with the viewing angle,
     * while their centers do not. A limb without cubes or meshes falls back to its pivot.
     */
    private List<Unit> units(Request request, Model cubic, List<ModelGroup> bones)
    {
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(request.stack().last().pose());
        CubicMatrixRenderer matrices = new CubicMatrixRenderer(cubic);
        Map<String, CubicRenderer.PivotFrame> frames = new HashMap<>();
        Set<String> wanted = new HashSet<>();
        int budget = request.pieceSort() && BBSSettings.softSortPieces != null ? BBSSettings.softSortPieces.get() : 0;
        boolean sorts = budget > 0;
        List<Unit> units = new ArrayList<>();

        for (ModelGroup bone : bones)
        {
            wanted.add(bone.id);
        }

        CubicRenderer.collectPivotFrames(cubic, wanted, frames, null);
        CubicRenderer.processRenderModel(matrices, null, new PoseStack(), cubic);

        for (ModelGroup bone : bones)
        {
            ModelVAO vao = request.model().getDrawVao(bone);
            Matrix4f boneMatrix = bone.index >= 0 && bone.index < matrices.matrices.size() ? matrices.matrices.get(bone.index) : null;

            if (boneMatrix != null && bone.shape != null)
            {
                boneMatrix = new Matrix4f(boneMatrix).mul(bone.shape.position());
            }

            int count = vao == null ? 0 : vao.getPieceCount();
            float[] box = this.geometryBox(request.model(), bone);
            boolean inside = this.cameraInside(eye, boneMatrix, box);

            if (count > 1 && count <= MAX_PIECES_PER_LIMB && count <= budget && boneMatrix != null)
            {
                budget -= count;

                for (int i = 0; i < count; i++)
                {
                    units.add(new Unit(bone, i, null, this.position(eye, boneMatrix, vao.getPieceCenter(i, new Vector3f())), inside, 0D));
                }

                continue;
            }

            int[] order = sorts && count > 1 && boneMatrix != null ? this.farToNear(eye, boneMatrix, vao) : null;
            Vector3f center = this.geometryCenter(box);
            CubicRenderer.PivotFrame frame = frames.get(bone.id);

            if (center != null && boneMatrix != null)
            {
                units.add(new Unit(bone, -1, order, this.position(eye, boneMatrix, center), inside, this.radius(eye, boneMatrix, box)));
            }
            else if (frame != null)
            {
                units.add(new Unit(bone, -1, order, eye.transformPosition(new Vector3f(frame.position())), inside, 0D));
            }
            else
            {
                units.add(new Unit(bone, -1, order, eye.getTranslation(new Vector3f()), inside, 0D));
            }
        }

        return units;
    }

    private int[] farToNear(Matrix4f eye, Matrix4f boneMatrix, ModelVAO vao)
    {
        long[] keys = new long[vao.getPieceCount()];
        Vector3f center = new Vector3f();

        for (int i = 0; i < keys.length; i++)
        {
            /* The bits of a positive number are in the order of the numbers */
            keys[i] = (long) (Integer.MAX_VALUE - Float.floatToIntBits(this.position(eye, boneMatrix, vao.getPieceCenter(i, center)).lengthSquared())) << 32 | i;
        }

        Arrays.sort(keys);

        return Arrays.stream(keys).mapToInt((key) -> (int) key).toArray();
    }

    /** Half the diagonal of the box around the cubes of a bone, in eye space: how far its surface reaches from its center. */
    private double radius(Matrix4f eye, Matrix4f boneMatrix, float[] box)
    {
        if (box == null)
        {
            return 0D;
        }

        Vector3f min = this.position(eye, boneMatrix, new Vector3f(box[0], box[1], box[2]));
        Vector3f max = this.position(eye, boneMatrix, new Vector3f(box[3], box[4], box[5]));

        return min.distance(max) * 0.5D;
    }

    /** The eye-space position of a point given in the space of a limb, moved by the matrix of that limb. */
    private Vector3f position(Matrix4f eye, Matrix4f boneMatrix, Vector3f point)
    {
        return eye.transformPosition(boneMatrix.transformPosition(point));
    }

    /** The center of the box around the cubes of a bone, in the units the cubes are drawn in; {@code null} without cubes. */
    private Vector3f geometryCenter(float[] box)
    {
        return box == null ? null : new Vector3f((box[0] + box[3]) * 0.5F, (box[1] + box[4]) * 0.5F, (box[2] + box[5]) * 0.5F);
    }

    /** The box around the cubes of a bone as min x, y, z then max x, y, z, in the units the cubes are drawn in; {@code null} without cubes. */
    private float[] geometryBox(ModelInstance model, ModelGroup bone)
    {
        if (bone.cubes.isEmpty())
        {
            return null;
        }

        LimbMesh limb = model.getLimbMesh(bone);

        if (limb != null)
        {
            return limb.getBox();
        }

        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (ModelCube cube : bone.cubes)
        {
            min.min(new Vector3f(cube.origin).div(16F));
            max.max(new Vector3f(cube.origin).add(cube.size).div(16F));
        }

        return new float[] {min.x, min.y, min.z, max.x, max.y, max.z};
    }

    /** Whether the camera is inside the box around the cubes of a bone: from inside, every face of the limb points away from it. */
    private boolean cameraInside(Matrix4f eye, Matrix4f boneMatrix, float[] box)
    {
        if (box == null || boneMatrix == null)
        {
            return false;
        }

        Matrix4f toEye = new Matrix4f(eye).mul(boneMatrix);

        if (Math.abs(toEye.determinant()) < 0.00000001F)
        {
            return false;
        }

        Vector3f camera = toEye.invert().transformPosition(new Vector3f());

        return SoftInside.contains(camera.x, camera.y, camera.z, box, 0, INSIDE_MARGIN);
    }
}
