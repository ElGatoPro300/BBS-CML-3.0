package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.rendering.shadow.ShadowCasters;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.renderers.constraint.OwnConstraintTargets;
import mchorse.bbs_mod.forms.renderers.motionlines.MotionLinesRenderer;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.particleeffects.ParticleEffectsPreview;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.forms.renderers.utils.FormLightingRender;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.constraint.BodyPartConstraints;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.PaintedMatter;
import mchorse.bbs_mod.modifiers.geometry.ShapedStack;
import mchorse.bbs_mod.modifiers.geometry.mesh.CarriedDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionBake;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motionlines.MotionLines;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesAbove;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.modifiers.step.StepLiveHold;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.CopyPhases;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.modifiers.trail.CopyRenderer;
import mchorse.bbs_mod.modifiers.trail.TrailLiveState;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.keys.KeyCodes;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public abstract class FormRenderer <T extends Form>
{
    protected T form;
    /** The particles of the Particle effects modifiers of the form in the editor preview, made when the first one is drawn. */
    private ParticleEffectsPreview particleEffectsPreview;
    /** Trail history of a live entity wearing this form (see CopyLiveRenderer). */
    public final TrailLiveState trailLive = new TrailLiveState();
    /** What a Step Interpolation holds of a live entity wearing this form (see StepLiveHold). */
    public final StepLiveHold.State stepLive = new StepLiveHold.State();
    /** Where the form was drawn, for the modifiers that follow its motion (see MotionBakes). */
    public final MotionBake motion = new MotionBake();
    /** What the geometry modifiers do to the form in its draw; a model has its own (see ModelFormGeometry). */
    protected final FormGeometry geometry;
    /** See {@link #getPlaced}. */
    private Matrix4f placed;

    public FormRenderer(T form)
    {
        this.form = form;
        this.geometry = new FormGeometry(form);
    }

    public T getForm()
    {
        return this.form;
    }

    public List<String> getBones()
    {
        return Collections.emptyList();
    }

    /** Only the preview of the form: without the cards of its name and its hotkey, for small thumbnails that sit next to the name. */
    public final void renderUIPlain(UIContext context, int x1, int y1, int x2, int y2)
    {
        Vector3f lightA = new Vector3f(0F, 1F, -0.2F).normalize();
        Vector3f lightB = new Vector3f(-0.85F, 0.85F, 1F).normalize();

        RenderSystem.setupLevelDiffuseLighting(lightA, lightB);

        this.renderInUI(context, x1, y1, x2, y2);
    }

    public final void renderUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.renderUIPlain(context, x1, y1, x2, y2);
        this.renderUIBadges(context, x1, y1, x2, y2);
    }

    public final void renderUIBadges(UIContext context, int x1, int y1, int x2, int y2)
    {
        FontRenderer font = context.batcher.getFont();
        String name = this.form.name.get();

        if (!name.isEmpty())
        {
            name = font.limitToWidth(name, x2 - x1 - 3);

            int w = font.getWidth(name);

            context.batcher.textCard(name, (x2 + x1 - w) / 2, y1 + 6, Colors.WHITE, Colors.ACTIVE | Colors.A50);
        }

        int keybind = this.form.hotkey.get();

        if (keybind > 0)
        {
            name = KeyCodes.getName(keybind);
            name = font.limitToWidth(name, x2 - x1 - 3);

            int w = font.getWidth(name);

            context.batcher.textCard(name, (x2 + x1 - w) / 2, y2 - 6 - font.getHeight(), Colors.WHITE, Colors.A50);
        }
    }

    protected abstract void renderInUI(UIContext context, int x1, int y1, int x2, int y2);

    public boolean renderArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand)
    {
        return false;
    }

    public final void render(FormRenderingContext context)
    {
        if (BBSRendering.shouldSkipFormInShadowPass(this.form.shaderShadow.get()))
        {
            return;
        }

        this.form.applyStates(context.transition);

        int light = context.light;
        boolean visible = this.form.visible.get();

        if (!visible)
        {
            return;
        }

        boolean isPicking = context.stencilMap != null;

        /* The silhouette of the whole group: the tree of a form with body parts drawn once more with the picking pass, flat, into a mask of its own, which the outlines of its forms are cut by */
        Runnable preBody = null;

        if (!isPicking && !BBSRendering.isIrisShadowPass() && OutlineGroupShells.current() == null && !this.form.parts.getAllTyped().isEmpty()
            && ModifiersFeatures.isEnabled() && BBSShaders.getOutlineGeometry() != null)
        {
            FormRenderingContext mask = context.maskCopy();
            StencilMap map = new StencilMap();

            mask.stencilMap = map;
            /* A queue can ask for it once the draw of the actor is over: it has the same smear anyway */
            preBody = MotionBakes.carry(this.form, () ->
            {
                /* The silhouette is made in the middle of the draw of this form or of one of its parts, and it draws all of them again: what those draws leave in the state they share (the pose of a
                 * model that a part uses too, the bones the parts that are still to be drawn hang from) is put back */
                Runnable keep = this.keepTreeState();

                try
                {
                    map.setup();
                    this.render(mask);
                }
                finally
                {
                    keep.run();
                }
            });
        }

        /* A copy can show only some of the forms, and the ones they hang from are still there to hold them */
        CopyReach.Shown shown = context.shown(this.form);
        boolean hidden = shown != null && shown.isHidden();
        int color = context.color;

        ShadowCasters shadowCasters = BBSModClient.getShadowCasters();
        boolean shadowCaster = BBSRendering.isIrisShadowPass();

        Matrix4f hanging = context.hanging;

        if (!context.isBodyPart())
        {
            context.hanging = this.prepareConstraints(context.entity, context.getTransition()) ? context.posedMatrix().invert() : null;
        }

        context.stack.push();
        context.world.push();
        CopyRenderer.placeBodyPart(context, this.form);
        this.applyTransforms(context.stack, false, context.getTransition());
        this.applyTransforms(context.world, false, context.getTransition());
        this.applyCopyDelta(context);

        if (this.motion.isArmed())
        {
            this.motion.draw(this.motionRoot(this.motion.hanging()), this.motionRest());
        }

        if (!context.ui && !isPicking && !shadowCaster && !context.maskPass && !hidden && BBSDynamicLights.isCollecting())
        {
            if (context.entity instanceof MCEntity mcEntity && mcEntity.getMcEntity() != null)
            {
                BBSDynamicLights.markEntityRendered(mcEntity.getMcEntity().getId());
            }

            BBSDynamicLights.submitFormLight(this.form, context.world.peek().getPositionMatrix());
        }

        /* Taken now: the draw of some forms (models) turns the stack and leaves it turned for their parts */
        Matrix4f formSpace = context.posedMatrix();

        this.placed = context.place();

        if (this.form.lightFixed.get())
        {
            context.light = FormLightingRender.packFixedLevel(this.form.lightLevel.get(), this.form.lightTruncate.get());
        }
        else
        {
            float lf = 1F - MathUtils.clamp(this.form.lighting.get(), 0F, 1F);
            int u = context.light & '\uffff';
            int v = context.light >> 16 & '\uffff';

            u = (int) Lerps.lerp(u, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, lf);
            context.light = u | v << 16;
        }

        /* While a form is drawn into the shadow map the shadow programs know the fragment is a BBS caster. */
        if (shadowCaster)
        {
            shadowCasters.enter();
        }

        context.partsColor = color;

        if (shown != null)
        {
            context.color = Colors.mulA(color, shown.opacity());
        }

        boolean groupShells = !isPicking && !shadowCaster && !this.form.parts.getAllTyped().isEmpty();
        MotionLines lines;

        try
        {
            try (ModelOutlineRenderer.Scope outline = ModelOutlineRenderer.get().begin(this.form, context.ui, isPicking, (context.color >>> 24) / 255F);
                OutlineGroupShells.Scope shells = OutlineGroupShells.open(groupShells, this.form, preBody))
            {
                if (!isPicking && !shadowCaster)
                {
                    OutlineGroupShells.note(this.form);
                }

                this.prepareGeometry(context);

                Matrix4f undeformed = context.deform(this.geometry.whole());

                FormUtilsClient.getProvider().deforming(this.geometry.stream(context.stack.peek().getPositionMatrix()), () -> this.renderShaped(context, hidden));
                context.straighten(undeformed);

                /* The opacity is only its own: what hangs from it has another */
                context.color = color;

                if (isPicking && !hidden)
                {
                    this.updateStencilMap(context);
                }

                /* A model forgets its geometry with its body parts, and the lines are drawn after them */
                lines = this.partsGeometry().getLines();
                this.renderBodyParts(context);
            }

            /* The ropes of the modifiers leave from this form: after it and outside its outlines */
            if (!hidden)
            {
                RopeRenderer.render(this.form, context, formSpace);
            }

            if (!isPicking)
            {
                MotionLinesRenderer.render(this, context, lines, new Matrix4f(formSpace).mul(this.motionRest().invert()));
            }

            if (context.modelRenderer && !isPicking && !shadowCaster && !hidden)
            {
                this.renderParticleEffectsPreview(context, formSpace);
            }
        }
        finally
        {
            context.color = color;

            /* The previews draw the body parts by themselves, and there nothing is done to the form */
            this.geometry.clear();

            if (shadowCaster)
            {
                shadowCasters.exit();
            }
        }

        context.stack.pop();
        context.world.pop();

        context.light = light;
        context.hanging = hanging;

        this.form.unapplyStates();
    }

    private void renderParticleEffectsPreview(FormRenderingContext context, Matrix4f formSpace)
    {
        if (this.particleEffectsPreview == null && ModifierFrameTables.of(this.form).particleEffects() != null)
        {
            this.particleEffectsPreview = new ParticleEffectsPreview();
        }

        if (this.particleEffectsPreview != null)
        {
            this.particleEffectsPreview.render(this.form, context, formSpace);
        }
    }

    /**
     * Notes the state that a draw of this form leaves in things that other forms share (a model is one for every form that uses it), so a draw of the form or its parts that runs in the middle of its own
     * (the silhouette of its group) does not change what the rest of its draw sees.
     *
     * @return what puts that state back
     */
    protected Runnable keepDrawState()
    {
        return this.geometry.keep();
    }

    /** The same for the form and everything that hangs from it. */
    private Runnable keepTreeState()
    {
        List<Runnable> kept = new ArrayList<>();

        kept.add(this.keepDrawState());

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            FormRenderer<?> renderer = part.getForm() == null ? null : FormUtilsClient.getRenderer(part.getForm());

            if (renderer != null)
            {
                kept.add(renderer.keepTreeState());
            }
        }

        return () -> kept.forEach(Runnable::run);
    }

    protected void applyTransforms(MatrixStack stack, boolean origin, float transition)
    {
        Transform transform = this.createTransform();

        if (origin)
        {
            stack.translate(transform.translate.x, transform.translate.y, transform.translate.z);

            if (transform.pivot.x != 0F || transform.pivot.y != 0F || transform.pivot.z != 0F)
            {
                stack.translate(transform.pivot.x, transform.pivot.y, transform.pivot.z);
            }
        }
        else
        {
            MatrixStackUtils.applyTransform(stack, transform);
        }
    }

    protected void applyTransforms(Matrix4f matrix, float transition)
    {
        matrix.mul(this.createTransform().createMatrix());
    }

    protected Transform createTransform()
    {
        Transform transform = new Transform();

        transform.copy(this.form.transform.get());
        this.applyTransform(transform, this.form.transformOverlay.get());

        for (ValueTransform t : this.form.additionalTransforms)
        {
            this.applyTransform(transform, t.get());
        }

        this.applyModifiersToFormTransform(transform);

        return transform;
    }

    /**
     * Ephemeral Form-scope Shake (and future DATA modifiers) on the root
     * transform copy — never mutates persisted {@link Form#transform}. While a
     * Trail copy is drawn, the modifiers below the Trail are left out: they
     * act on the group ({@link #applyGroupPose}).
     */
    private void applyModifiersToFormTransform(Transform transform)
    {
        Set<Modifier> resultSide = this.form.modifierPlayback.getResultSide();

        this.applyModifiers(transform, resultSide == null ? null : CopyPhases.sourceOnly(resultSide));
    }

    /**
     * The transform of the modifiers below a Trail, in the frame of the group:
     * multiplied onto the stack before the local transform of the copy, so it
     * wraps the rotation and scale of the copy instead of turning with them.
     */
    public void applyGroupPose(MatrixStack stack)
    {
        Set<Modifier> resultSide = this.form.modifierPlayback.getResultSide();

        if (resultSide == null)
        {
            return;
        }

        Transform transform = new Transform();

        this.applyModifiers(transform, CopyPhases.resultOnly(resultSide));
        MatrixStackUtils.applyTransform(stack, transform);
    }

    private void applyModifiers(Transform transform, Predicate<Modifier> accept)
    {
        if (!ModifiersFeatures.isEnabled())
        {
            return;
        }

        ModifierPlaybackFrame frame = this.form.modifierPlayback;

        if (!frame.shouldApply(this.form))
        {
            return;
        }

        if (frame.isExplicit())
        {
            ModifierPosePlayback.applyToFormTransform(
                transform,
                this.form,
                frame.getContext(),
                frame.getMaps(),
                frame.getTick(),
                frame.getContextModifiers(),
                accept
            );
        }
        else
        {
            ModifierPosePlayback.applyToFormTransform(
                transform,
                this.form,
                ModifierKeyframeContext.FORM_DEFAULTS,
                null,
                this.clientTick(),
                null,
                accept
            );
        }
    }

    protected float clientTick()
    {
        return LiveModifierClock.now();
    }

    private void applyTransform(Transform transform, Transform overlay)
    {
        OverlayMath.add(transform, overlay);
    }

    protected Supplier<ShaderProgram> getShader(FormRenderingContext context, Supplier<ShaderProgram> normal, Supplier<ShaderProgram> picking)
    {
        if (context.isPicking())
        {
            this.setupTarget(context, picking.get());

            return picking;
        }

        return normal;
    }

    protected void setupTarget(FormRenderingContext context, ShaderProgram program)
    {
        GlUniform target = program.getUniform("Target");

        if (target != null)
        {
            int pickingIndex = context.getPickingIndex();

            target.set(pickingIndex);
        }
    }

    protected void updateStencilMap(FormRenderingContext context)
    {
        context.stencilMap.addPicking(this.form);
    }

    /** Draws the form with a stack that knows what the geometry modifiers did to it, and leaves the one of the draw where the form leaves it. */
    private void renderShaped(FormRenderingContext context, boolean hidden)
    {
        MatrixStack stack = context.stack;
        Matrix4f undeformed = context.getUndeformed();

        if (undeformed == null)
        {
            this.renderBody(context, hidden);

            return;
        }

        context.stack = ShapedStack.of(stack, new Matrix4f(undeformed).invert());

        try
        {
            this.renderBody(context, hidden);
        }
        finally
        {
            stack.peek().getPositionMatrix().set(context.stack.peek().getPositionMatrix());
            stack.peek().getNormalMatrix().set(context.stack.peek().getNormalMatrix());
            context.stack = stack;
        }
    }

    /** Works out what the geometry modifiers do in the draw that comes next. A form without bones is one thing. */
    protected void prepareGeometry(FormRenderingContext context)
    {
        this.geometry.clear();

        if (this.geometry.isAsked(context))
        {
            Matrix4f drawn = this.facesCamera() ? context.facing() : new Matrix4f();

            this.geometry.prepare(new WholeGeometrySource(this, context, this.faceCount(), drawn), context, this.facesCamera());
        }
    }

    /** How many faces the form is drawn with, more or less, when all of them go through the provider of the mod and their points can be moved there; 0 when they do not. */
    public int faceCount()
    {
        return 0;
    }

    /** @return the average of what the form is painted with, packed RGB, or -1 when it cannot be told. Render thread only. */
    public int averageColor()
    {
        return -1;
    }

    /** Whether the form always faces the camera, whatever it hangs from. */
    protected boolean facesCamera()
    {
        return false;
    }

    protected void render3D(FormRenderingContext context)
    {}

    private void renderBody(FormRenderingContext context, boolean hidden)
    {
        if (hidden)
        {
            this.renderHidden(context);
        }
        else
        {
            this.render3D(context);
        }
    }

    /** Draws nothing of the form, but leaves the draw as {@link #render3D} does for its body parts: a copy does not show it, and shows some of them. */
    protected void renderHidden(FormRenderingContext context)
    {}

    /** What the rules do to the base transform of a body part in a copy: it moves as what it hangs from is turned, and turns and grows around its own origin. */
    private void applyCopyDelta(FormRenderingContext context)
    {
        CopyLimbDeltas deltas = context.limbDeltas == null ? null : context.limbDeltas.get(this.form);
        CopyLimbDeltas.Bone base = deltas == null ? null : deltas.base();

        if (base == null)
        {
            return;
        }

        MatrixStackUtils.multiply(context.stack, base.around(this.createTransform().createMatrix()));
        MatrixStackUtils.multiply(context.world, base.around(this.createTransform().createMatrix()));
    }

    public void renderBodyParts(FormRenderingContext context)
    {
        if (context.skipBodyParts)
        {
            return;
        }

        this.eachBodyPart(context, (part) ->
        {
            Matrix4f matrix = this.geometry.bodyParts(PieceReach.FORM, this.isOver(part, context));

            if (matrix == null)
            {
                this.renderBodyPart(part, context);

                return;
            }

            Matrix4f undeformed = context.getUndeformed();

            context.stack.push();
            context.deform(matrix);
            this.renderBodyPart(part, context);
            context.undeform(undeformed);
            context.stack.pop();
        });
    }

    /** Goes through the body parts a draw shows: a copy can leave some of them out. */
    protected final void eachBodyPart(FormRenderingContext context, Consumer<BodyPart> draw)
    {
        for (BodyPart part : BodyPartHoles.inDrawOrder(this.form))
        {
            if (context.reach == null || context.shown(part.getForm()) != null)
            {
                draw.accept(part);
            }
        }
    }

    /** Whether a body part is over the surface it hangs from, for what sticks it there. */
    protected final boolean isOver(BodyPart part, FormRenderingContext context)
    {
        FormGeometry geometry = this.partsGeometry();

        if (!geometry.isShaped())
        {
            return false;
        }

        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.measureBodyPart(part, part.bone.get(), new Matrix4f(), this.holdOf(part, context), parts);

        return geometry.isOver(part.bone.get(), parts);
    }

    /**
     * Works out where the targets of the constraints of the tree are, when it has some and this form is its root. It poses the tree, so it goes before
     * anything of it is drawn.
     */
    protected final boolean prepareConstraints(IEntity entity, float transition)
    {
        return OwnConstraintTargets.prepare(this, entity, transition);
    }

    /** Where the form is, from what the root of its tree hangs from, in the draw in course; {@code null} when the tree has no constraints. */
    protected final Matrix4f getPlaced()
    {
        return this.placed;
    }

    /** A preview draws the form by itself, and only its body parts through a context: it goes before the form is posed. */
    protected final void preparePreview(IEntity entity, float transition)
    {
        this.placed = this.prepareConstraints(entity, transition) ? this.formMatrix(transition) : null;
    }

    /** @param context the one of the body parts of a preview, with its stack at the root of the form */
    protected final FormRenderingContext ofPreview(FormRenderingContext context)
    {
        context.hanging = this.placed == null ? null : new Matrix4f(this.placed).mul(this.motionRest()).mul(new Matrix4f(context.stack.peek().getPositionMatrix()).invert());

        return context;
    }

    /**
     * What places a body part, with its modifiers and its constraints.
     *
     * @param parent what it hangs from, from what the root of the tree hangs from; {@code null} leaves the constraints out
     */
    protected final Transform bodyPartTransform(BodyPart part, Matrix4f parent)
    {
        Transform transform = this.bodyPartTransform(part);

        return parent == null || part.getForm() == null ? transform : BodyPartConstraints.apply(part.getForm(), parent, transform, this.clientTick());
    }

    /**
     * Copy of {@link BodyPart#transform} with Limb-scoped modifier Shake applied.
     */
    private Transform bodyPartTransform(BodyPart part)
    {
        Transform transform = new Transform();

        transform.copy(part.transform.get());

        if (!ModifiersFeatures.isEnabled())
        {
            return transform;
        }

        ModifierPlaybackFrame frame = this.form.modifierPlayback;

        if (!frame.shouldApply(this.form))
        {
            return transform;
        }

        if (frame.isExplicit())
        {
            ModifierPosePlayback.applyToBodyPartTransform(
                transform,
                this.form,
                part,
                frame.getContext(),
                frame.getMaps(),
                frame.getTick(),
                frame.getContextModifiers()
            );
        }
        else
        {
            ModifierPosePlayback.applyToBodyPartTransform(
                transform,
                this.form,
                part,
                ModifierKeyframeContext.FORM_DEFAULTS,
                null,
                this.clientTick()
            );
        }

        return transform;
    }

    public void renderBodyPart(BodyPart part, FormRenderingContext context)
    {
        IEntity oldEntity = context.entity;
        GeometryAbove above = context.geometryAbove;
        MotionLinesAbove linesAbove = context.motionLinesAbove;
        Matrix4f undeformed = context.getUndeformed();

        try
        {
            context.entity = part.useTarget.get() ? oldEntity : part.getEntity();

            if (part.getForm() != null)
            {
                Transform transform = this.bodyPartTransform(part, context.place());

                context.geometryAbove = this.geometryAbove(part, transform, context);
                context.motionLinesAbove = this.linesAbove(part, linesAbove);
                context.stack.push();
                context.world.push();
                MatrixStackUtils.applyTransform(context.stack, transform);
                MatrixStackUtils.applyTransform(context.world, transform);
                MotionBakes.hang(part.getForm(), transform);

                context.bodyPartNesting += 1;

                try
                {
                    FormUtilsClient.render(part.getForm(), context);
                }
                finally
                {
                    context.bodyPartNesting -= 1;
                    context.stack.pop();
                    context.world.pop();
                }
            }
        }
        finally
        {
            context.entity = oldEntity;
            context.geometryAbove = above;
            context.motionLinesAbove = linesAbove;
            context.undeform(undeformed);
        }
    }

    /**
     * What a body part has to know of the geometry modifiers of the forms above it.
     *
     * @param transform what places it on what it hangs from
     * @param context   the draw, with the stack at what the body part hangs from and what this form was told itself
     */
    protected GeometryAbove geometryAbove(BodyPart part, Transform transform, FormRenderingContext context)
    {
        GeometryAbove above = context.geometryAbove;
        boolean over = this.isOver(part, context);
        GeometryAbove own = this.partsGeometry().above(part.bone.get(), over);
        GeometryChain along = this.partsGeometry().along(part.bone.get(), over);
        GeometryPiece.Part skin = along == null || !over ? null : this.partsGeometry().skinOf(part.bone.get());
        GeometrySurface surface = skin == null ? null : this.partsGeometry().surfaceOf(part.bone.get());

        if (own == null)
        {
            /* A form that is not drawn does nothing by itself, but it hangs too */
            own = above.apart().isEmpty() ? above : new GeometryAbove(above.handled(), List.of(), above.along(), above.carrier(), above.stuck());
            along = above.along() == null ? null : GeometryChain.of(above.along());
        }

        FormRenderer<?> renderer = along == null ? null : FormUtilsClient.getRenderer(part.getForm());

        return own.with(renderer == null ? null : CarriedDeform.of(along, renderer.motionRoot(this.holdOf(part, context).mul(transform.createMatrix())), skin, surface));
    }

    /** The same for the lines of the forms above it. */
    protected MotionLinesAbove linesAbove(BodyPart part, MotionLinesAbove above)
    {
        return this.partsGeometry().linesAbove(part.bone.get(), above);
    }

    /** What the geometry modifiers do in the draw in course to what the body parts hang from. */
    protected FormGeometry partsGeometry()
    {
        return this.geometry;
    }

    /** @return from what a body part hangs from to the root of the form, a new one */
    protected Matrix4f holdOf(BodyPart part, FormRenderingContext context)
    {
        return this.geometry.hold(context);
    }

    /**
     * Adds everything the form is drawn with, for the geometry modifiers of a form it hangs from: a model at rest, and the rest as they were drawn last.
     *
     * @param bone    the bone of that form it goes along with
     * @param hanging what places it on the space of the root of that form; it is changed
     */
    public final void measure(String bone, Matrix4f hanging, List<GeometryPiece.Part> out)
    {
        Matrix4f root = this.motionRoot(hanging);

        int first = out.size();

        this.measureShape(bone, root, out);

        /* The form it hangs from is painted in another way */
        for (int i = first; i < out.size(); i++)
        {
            if (out.get(i).matter() == null)
            {
                out.set(i, out.get(i).of(new PaintedMatter(this::averageColor)));
            }
        }

        this.measureBodyParts(bone, root, out);
    }

    /** Adds the form alone; nothing for one that has no shape (a light, an anchor). */
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {}

    protected void measureBodyParts(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        for (BodyPart part : this.form.parts.getAllTyped())
        {
            this.measureBodyPart(part, bone, root, MotionBakes.hold(this.form, part.bone.get()), out);
        }
    }

    /** @return the body parts of a form that has no bones to hang them from, as they are going to be drawn */
    protected final List<GeometryPiece.Part> measureBodyParts(FormRenderingContext context)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        if (!context.skipBodyParts)
        {
            this.measureBodyParts(PieceReach.FORM, new Matrix4f(), parts);
        }

        return parts;
    }

    /**
     * @param root from the root of this form to where it is measured
     * @param hold from the bone of this form the body part hangs from to the root of this form
     */
    protected final void measureBodyPart(BodyPart part, String bone, Matrix4f root, Matrix4f hold, List<GeometryPiece.Part> out)
    {
        FormRenderer<?> renderer = part.getForm() == null || !part.getForm().visible.get() ? null : FormUtilsClient.getRenderer(part.getForm());

        if (renderer != null)
        {
            Matrix4f parent = this.placed == null ? null : new Matrix4f(this.placed).mul(this.motionRest().invert()).mul(hold);

            renderer.measure(bone, new Matrix4f(root).mul(hold).mul(this.bodyPartTransform(part, parent).createMatrix()), out);
        }
    }

    /**
     * From the root of the form (the space its bones are in) to what the form hangs from.
     *
     * @param hanging what places it there; it is changed and returned
     */
    protected Matrix4f motionRoot(Matrix4f hanging)
    {
        this.applyTransforms(hanging, 0F);

        return hanging;
    }

    /** From a body part that hangs from no bone to the root of the form. */
    protected Matrix4f motionRest()
    {
        return new Matrix4f();
    }

    /**
     * The bones of the form as they would be drawn, for a moment that is not; {@code null} for a form without them.
     *
     * @param placed where the form is then, from what the root of its tree hangs from, or {@code null} when the tree has no constraints
     */
    protected MatrixCache motionBones(IEntity entity, float transition, Matrix4f placed)
    {
        return null;
    }

    /**
     * Works out where the form and its body parts would be drawn, without drawing them. The properties, the modifiers and the entity have to be the
     * ones of that moment.
     *
     * @param time       the moment
     * @param transition the partial tick for the animations, from the tick they are at now: under 0 for a moment before it
     */
    public final void evaluateMotion(IEntity entity, double time, float transition, Matrix4f hanging)
    {
        this.evaluateMotion(entity, time, transition, hanging, this.prepareConstraints(entity, transition) ? new Matrix4f() : null);
    }

    /** @param carrier what the form hangs from, from what the root of its tree hangs from, or {@code null} when the tree has no constraints */
    private void evaluateMotion(IEntity entity, double time, float transition, Matrix4f hanging, Matrix4f carrier)
    {
        Matrix4f root = this.motionRoot(hanging);
        Matrix4f rest = this.motionRest();
        Matrix4f model = carrier == null ? null : new Matrix4f(carrier).mul(root);
        MatrixCache bones = this.motionBones(entity, transition, model == null ? null : new Matrix4f(model).mul(new Matrix4f(rest).invert()));

        this.motion.evaluate(time, root, rest, bones);

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            FormRenderer<?> renderer = part.getForm() == null ? null : FormUtilsClient.getRenderer(part.getForm());

            if (renderer != null)
            {
                Matrix4f hold = bones == null ? null : bones.get(part.bone.get()).attachment();
                /* What is in the image of a framebuffer is not in the scene */
                Matrix4f parent = model == null || this.form instanceof FramebufferForm ? null : new Matrix4f(model).mul(hold == null ? rest : hold);

                renderer.evaluateMotion(part.useTarget.get() ? entity : part.getEntity(), time, transition, this.bodyPartTransform(part, parent).createMatrix(), parent);
            }
        }
    }

    /** The transform of the form alone, without its bones: the matrix its entity-space points are put through. */
    public Matrix4f formMatrix(float transition)
    {
        MatrixStack stack = new MatrixStack();

        this.applyTransforms(stack, false, transition);

        return stack.peek().getPositionMatrix();
    }

    public MatrixCache collectMatrices(IEntity entity, float transition)
    {
        return this.collectMatrices(entity, transition, false);
    }

    /** @param framebufferContentRaw see {@link MatrixCache#framebufferContentRaw} */
    public MatrixCache collectMatrices(IEntity entity, float transition, boolean framebufferContentRaw)
    {
        MatrixCache map = new MatrixCache().framebufferContentRaw(framebufferContentRaw);
        MatrixStack stack = new MatrixStack();

        if (this.prepareConstraints(entity, transition))
        {
            map.hanging(new Matrix4f());
        }
        else if (this.placed != null)
        {
            /* A body part that is asked for by itself, as the ropes do, is where it was drawn in its tree */
            map.hanging(new Matrix4f(this.placed).mul(this.formMatrix(transition).invert()));
        }

        this.collectMatrices(entity, stack, map, "", transition);

        return map;
    }

    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.push();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.peek().getPositionMatrix());
        stack.pop();

        stack.push();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.peek().getPositionMatrix());

        matrices.put(prefix, mm, oo);

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                stack.push();
                MatrixStackUtils.applyTransform(stack, this.bodyPartTransform(part, matrices.place(stack.peek().getPositionMatrix())));

                FormUtilsClient.collectMatrices(form, entity, stack, matrices, StringUtils.combinePaths(prefix, String.valueOf(i)), transition);

                stack.pop();
            }

            i += 1;
        }

        stack.pop();
    }
}
