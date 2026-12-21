package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.shadow.ShadowCasters;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.particleeffects.ParticleEffectsPreview;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.forms.renderers.utils.FormLightingRender;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.step.StepLiveHold;
import mchorse.bbs_mod.modifiers.trail.CopyPhases;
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

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;

import org.joml.Matrix3x2f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import java.util.Collections;
import java.util.List;
import java.util.Set;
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

    public FormRenderer(T form)
    {
        this.form = form;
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
        try
        {
            if (this.requires3DUIPass())
            {
                this.render3DInUI(context, x1, y1, x2, y2);
            }
            else
            {
                this.renderInUI(context, x1, y1, x2, y2);
            }
        }
        finally
        {
            BBSRendering.restoreGuiRenderState();
        }

        context.batcher.flush();
        DepthConvention.clearDepth();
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

    protected boolean requires3DUIPass()
    {
        return true;
    }

    private void render3DInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();
        DepthConvention.clearDepth();

        context.batcher.getContext().enableScissor(x1, y1, x2, y2);
        context.batcher.applyScissor();
        Matrix3x2f gui = context.batcher.getContext().pose();
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().mul(new Matrix4f(
            gui.m00(), gui.m01(), 0F, 0F,
            gui.m10(), gui.m11(), 0F, 0F,
            0F, 0F, 1F, 0F,
            gui.m20(), gui.m21(), 0F, 1F));

        try (RenderPassState state = new RenderPassState())
        {
            BBSRendering.setupGuiEntityDiffuseLighting();
            this.renderInUI(context, x1, y1, x2, y2);
        }
        finally
        {
            RenderSystem.getModelViewStack().popMatrix();
            context.batcher.getContext().disableScissor();
            BBSRendering.restoreGuiRenderState();
        }

        context.batcher.flush();
        DepthConvention.clearDepth();

    }

    protected abstract void renderInUI(UIContext context, int x1, int y1, int x2, int y2);

    public boolean renderArm(PoseStack matrices, int light, AbstractClientPlayer player, InteractionHand hand)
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

        boolean hasOutlineShader = GlState.isOpenGl() ? BBSShaders.getOutlineGeometry() != null : BBSShaders.outlineGeometryPipeline != null;

        if (!isPicking && !BBSRendering.isIrisShadowPass() && OutlineGroupShells.current() == null && !this.form.parts.getAllTyped().isEmpty()
            && ModifiersFeatures.isEnabled() && hasOutlineShader)
        {
            FormRenderingContext mask = context.maskCopy();
            StencilMap map = new StencilMap();

            mask.stencilMap = map;
            preBody = () ->
            {
                /* The silhouette is made in the middle of the draw of this form, and it draws the form and its parts again: what those draws leave in the state they share (the pose of a model that a part uses too) is put back */
                Runnable keep = this.keepDrawState();

                try
                {
                    map.setup();
                    this.render(mask);
                }
                finally
                {
                    keep.run();
                }
            };
        }

        ShadowCasters shadowCasters = BBSModClient.getShadowCasters();
        boolean shadowCaster = BBSRendering.isIrisShadowPass();

        context.stack.pushPose();
        context.world.pushPose();
        this.applyTransforms(context.stack, false, context.getTransition());
        this.applyTransforms(context.world, false, context.getTransition());

        if (!context.ui && !isPicking && !shadowCaster && !context.maskPass && BBSDynamicLights.isCollecting())
        {
            if (context.entity instanceof MCEntity mcEntity && mcEntity.getMcEntity() != null)
            {
                BBSDynamicLights.markEntityRendered(mcEntity.getMcEntity().getId());
            }

            BBSDynamicLights.submitFormLight(this.form, context.world.last().pose());
        }

        /* Taken now: the draw of some forms (models) turns the stack and leaves it turned for their parts */
        Matrix4f formSpace = new Matrix4f(context.stack.last().pose());

        if (this.form.lightFixed.get())
        {
            context.light = FormLightingRender.packFixedLevel(this.form.lightLevel.get(), this.form.lightTruncate.get());
        }
        else
        {
            float lf = 1F - MathUtils.clamp(this.form.lighting.get(), 0F, 1F);
            int u = context.light & '\uffff';
            int v = context.light >> 16 & '\uffff';

            u = (int) Lerps.lerp(u, LightTexture.FULL_BLOCK, lf);
            context.light = u | v << 16;
        }

        /* While a form is drawn into the shadow map the shadow programs know the fragment is a BBS caster. */
        if (shadowCaster)
        {
            shadowCasters.enter();
        }

        boolean groupShells = !isPicking && !shadowCaster && !this.form.parts.getAllTyped().isEmpty();

        try
        {
            try (ModelOutlineRenderer.Scope outline = ModelOutlineRenderer.get().begin(this.form, context.ui, isPicking, (context.color >>> 24) / 255F);
                OutlineGroupShells.Scope shells = OutlineGroupShells.open(groupShells, this.form, preBody))
            {
                if (!isPicking && !shadowCaster)
                {
                    OutlineGroupShells.note(this.form);
                }

                this.render3D(context);

                if (isPicking)
                {
                    this.updateStencilMap(context);
                }

                this.renderBodyParts(context);
            }

            /* The ropes of the modifiers leave from this form: after it and outside its outlines */
            RopeRenderer.render(this.form, context, formSpace);

            if (context.modelRenderer && !isPicking && !shadowCaster)
            {
                this.renderParticleEffectsPreview(context, formSpace);
            }
        }
        finally
        {
            if (shadowCaster)
            {
                shadowCasters.exit();
            }
            /* A failing renderer must not leave the caller's pose stack unbalanced. */
            context.stack.popPose();
            context.world.popPose();
        }

        context.light = light;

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
        return () -> {};
    }

    protected void applyTransforms(PoseStack stack, boolean origin, float transition)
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
     * transform copy â€” never mutates persisted {@link Form#transform}. While a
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
    public void applyGroupPose(PoseStack stack)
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

    protected RenderPipeline getPipeline(FormRenderingContext context, RenderPipeline normal, RenderPipeline picking, GlProgram pickingProgram)
    {
        if (context.isPicking())
        {
            if (pickingProgram != null || !GlState.isOpenGl())
            {
                this.setupTarget(context, pickingProgram);
            }

            return picking;
        }

        return normal;
    }

    protected Supplier<GlProgram> getShader(FormRenderingContext context, Supplier<GlProgram> normal, Supplier<GlProgram> picking)
    {
        if (context.isPicking())
        {
            GlProgram program = picking.get();

            if (program != null || !GlState.isOpenGl())
            {
                this.setupTarget(context, program);
            }

            return picking;
        }

        return normal;
    }

    protected void setupTarget(FormRenderingContext context, GlProgram program)
    {
        if (!GlState.isOpenGl() || (program != null && program.getProgramId() > 0))
        {
            BBSUniforms.PICKER.set("Target", context.getPickingIndex());
        }
    }

    protected void updateStencilMap(FormRenderingContext context)
    {
        context.stencilMap.addPicking(this.form);
    }

    protected void render3D(FormRenderingContext context)
    {}

    public void renderBodyParts(FormRenderingContext context)
    {
        if (context.skipBodyParts)
        {
            return;
        }

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            this.renderBodyPart(part, context);
        }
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

        try
        {
            context.entity = part.useTarget.get() ? oldEntity : part.getEntity();

            if (part.getForm() != null)
            {
                Transform transform = this.bodyPartTransform(part);

                context.stack.pushPose();
                context.world.pushPose();
                MatrixStackUtils.applyTransform(context.stack, transform);
                MatrixStackUtils.applyTransform(context.world, transform);

                context.bodyPartNesting += 1;

                try
                {
                    FormUtilsClient.render(part.getForm(), context);
                }
                finally
                {
                    context.bodyPartNesting -= 1;
                    context.stack.popPose();
                    context.world.popPose();
                }
            }
        }
        finally
        {
            context.entity = oldEntity;
        }
    }

    /** The transform of the form alone, without its bones: the matrix its entity-space points are put through. */
    public Matrix4f formMatrix(float transition)
    {
        PoseStack stack = new PoseStack();

        this.applyTransforms(stack, false, transition);

        return stack.last().pose();
    }

    public MatrixCache collectMatrices(IEntity entity, float transition)
    {
        return this.collectMatrices(entity, transition, false);
    }

    /** @param framebufferContentRaw see {@link MatrixCache#framebufferContentRaw} */
    public MatrixCache collectMatrices(IEntity entity, float transition, boolean framebufferContentRaw)
    {
        MatrixCache map = new MatrixCache().framebufferContentRaw(framebufferContentRaw);
        PoseStack stack = new PoseStack();

        this.collectMatrices(entity, stack, map, "", transition);

        return map;
    }

    public void collectMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, String prefix, float transition)
    {
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.pushPose();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.last().pose());
        stack.popPose();

        stack.pushPose();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.last().pose());

        matrices.put(prefix, mm, oo);

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                stack.pushPose();
                MatrixStackUtils.applyTransform(stack, this.bodyPartTransform(part));

                FormUtilsClient.collectMatrices(form, entity, stack, matrices, StringUtils.combinePaths(prefix, String.valueOf(i)), transition);

                stack.popPose();
            }

            i += 1;
        }

        stack.popPose();
    }
}
