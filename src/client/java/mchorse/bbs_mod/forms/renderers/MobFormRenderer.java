package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.MobColorLimbs;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintFormUvConsumer;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationCapture;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationRenderScope;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationValues;
import mchorse.bbs_mod.forms.renderers.mob.MobCapture;
import mchorse.bbs_mod.forms.renderers.mob.MobLimbFilter;
import mchorse.bbs_mod.forms.renderers.mob.MobMotion;
import mchorse.bbs_mod.forms.renderers.mob.MobPackColorPass;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.forms.renderers.model.ModelFormWorldDraw;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.modifiers.trail.MobStateBake;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.brigadier.StringReader;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class MobFormRenderer extends FormRenderer<MobForm> implements ITickable
{
    public static final GameProfile WIDE = new GameProfile(UUID.fromString("b99a2400-28a8-4288-92dc-924beafbf756"), "McHorseYT");
    public static final GameProfile SLIM = new GameProfile(UUID.fromString("5477bd28-e672-4f87-a209-c03cf75f3606"), "osmiq");

    /** Animation states for Trail copies (memory only, see MobStateBake). */
    public final MobStateBake stateBake = new MobStateBake();

    private Entity entity;
    /** The colour layers of the pass that draws with a shader pack, read by the hook of each layer */
    private MobPackColorPass packColors;
    /** Whether the draw in progress is the overlay of a luminous paint, queued after the shader pack (it draws only the paint). */
    private boolean overlayOnly;
    /** Whether the draw in course draws every layer with the program of BBS, which no shader pack lights (No shading) */
    private boolean bbsProgram;
    /** The brightness above 1 of the colour of the pass that draws with the programs of BBS, which a vertex cannot hold */
    private float shaderGain = 1F;

    private String lastId = "";
    private String lastNBT = "";
    private boolean lastSlim;

    public float prevHandSwing;
    private float prevYawHead;
    private float prevPitch;

    private EntityModel<?> skeletonModel;
    private MobSkeleton skeleton;

    public MobFormRenderer(MobForm form)
    {
        super(form);
    }

    public MobSkeleton getSkeleton()
    {
        this.ensureEntity();

        if (this.entity != null && MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(this.entity) instanceof LivingEntityRenderer renderer)
        {
            EntityModel<?> model = renderer.getModel();

            if (this.skeletonModel != model)
            {
                this.skeletonModel = model;
                this.skeleton = new MobSkeleton(model);
            }
        }
        else
        {
            this.skeletonModel = null;
            this.skeleton = null;
        }

        return this.skeleton;
    }

    public boolean supportsAnimation(String property)
    {
        this.ensureEntity();
        return MobAnimationRenderScope.supports(this.entity, property);
    }

    @Override
    public List<String> getBones()
    {
        MobSkeleton skeleton = this.getSkeleton();

        return skeleton == null ? super.getBones() : new ArrayList<>(skeleton.getParts().keySet());
    }

    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        super.collectMatrices(entity, stack, matrices, prefix, transition);
        MobSkeleton skeleton = this.getSkeleton();

        if (skeleton == null || !(this.entity instanceof LivingEntity living))
        {
            return;
        }

        LivingEntityRenderer renderer = (LivingEntityRenderer) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(living);
        stack.push();
        this.applyTransforms(stack, false, transition);
        MobPoseRenderContext.enter(skeleton, this.form.pose.get(), this.form.poseOverlay.get(), matrices, prefix);

        try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, transition))
        {
            renderer.render(living, 0F, transition, stack, layer -> DiscardingVertexConsumer.INSTANCE, LightmapTextureManager.MAX_LIGHT_COORDINATE);
        }
        finally
        {
            MobPoseRenderContext.exit();
            stack.pop();
        }
    }

    @Override
    protected void updateStencilMap(FormRenderingContext context)
    {
        super.updateStencilMap(context);

        if (context.stencilMap.increment)
        {
            for (String bone : this.getBones())
            {
                context.stencilMap.addPicking(this.form, bone);
            }
        }
    }

    private void bindTexture()
    {
        this.bindTexture(this.form.texture.get());
    }

    private void bindTexture(Link link)
    {
        if (link != null)
        {
            BBSModClient.getTextures().bindTexture(link);
        }
    }

    private void ensureEntity()
    {
        String id = this.form.mobID.get();
        String nbt = this.form.mobNBT.get();
        boolean slim = this.form.slim.get();

        if (!this.lastId.equals(id) || !this.lastNBT.equals(nbt) || slim != this.lastSlim)
        {
            this.lastId = id;
            this.lastNBT = nbt;
            this.lastSlim = slim;
            this.entity = null;
        }

        if (this.entity != null && this.entity.getWorld() == MinecraftClient.getInstance().world)
        {
            return;
        }

        NbtCompound compound = new NbtCompound();

        try
        {
            compound = (new StringNbtReader(new StringReader(nbt))).parseCompound();
        }
        catch (Exception e)
        {}

        this.entity = Registries.ENTITY_TYPE.get(Identifier.of(id)).create(MinecraftClient.getInstance().world);

        if (this.entity == null && this.form.isPlayer())
        {
            this.entity = new PlayerAnimationEntity(MinecraftClient.getInstance().world, slim ? SLIM : WIDE);
            this.entity.getDataTracker().set(PlayerUtils.ProtectedAccess.getModelParts(), (byte) 0b1111111);
        }

        if (this.entity != null)
        {
            compound.putString("id", id);
            this.entity.readNbt(compound);
            this.entity.noClip = true;
        }
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();

        this.ensureEntity();

        if (this.entity != null)
        {
            MatrixStack stack = context.batcher.getContext().getMatrices();

            stack.push();

            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
            float scale = this.form.uiScale.get();
            float width = this.entity.getWidth();
            float height = this.entity.getHeight();

            scale = scale * Math.min(1.8F / Math.max(width, height), 1F);

            this.applyTransforms(uiMatrix, context.getTransition());
            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.scale(scale, scale, scale);

            if (!this.form.mobID.get().equals("minecraft:ender_dragon"))
            {
                stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            }

            stack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            stack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            BooleanHolder first = new BooleanHolder();

            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (!first.bool)
                {
                    this.bindTexture();

                    first.bool = true;
                }
            });

            try
            {
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                consumers.setUI(true);
                MobPoseRenderContext.enter(this.getSkeleton(), this.form.pose.get(), this.form.poseOverlay.get());
                try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, context.getTransition()))
                {
                    MinecraftClient.getInstance().getEntityRenderDispatcher().render(this.entity, 0D, 0D, 0D, 0F, context.getTransition(), stack, consumers, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE);
                    consumers.draw();
                }
                finally
                {
                    MobPoseRenderContext.exit();
                    consumers.setUI(false);
                }
            }
            finally
            {
                CustomVertexConsumerProvider.clearRunnables();
            }

            stack.pop();

            /* Entity UI fills depth; clear so later 2D UI in the same cell is not buried. */
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
        }
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        /* The silhouette of a group of forms: the faces of the cuboids drawn are what goes into it */
        if (context.maskPass)
        {
            try (OutlineMobShells.Scope mask = OutlineMobShells.beginMask(this.form, context.stack, context.light, this.mobBounds()))
            {
                this.renderMob(context);
            }

            return;
        }

        /* The Outline (Geometry): the cuboids drawn while the mob is drawn are collected, and their shells are drawn when it is done */
        ColorPassPlan outlinePlan = context.isPicking() ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        Color outlineTint = new Color().set(context.color);

        /* The opacity of the outline is the one of the mob: the color of the form and the Alpha modifiers that reach the whole form are in it */
        outlineTint.mul(this.form.color.get());

        try (OutlineMobShells.Scope shells = OutlineMobShells.begin(this.form, context.isPicking(), outlineTint.a, context.stack, context.light, outlinePlan, this.mobBounds(), context.isPicking() ? null : GlintModifierPlans.tableOf(this.form)))
        {
            this.renderMob(context);
        }
    }

    private void renderMob(FormRenderingContext context)
    {
        this.ensureEntity();

        if (this.entity == null)
        {
            return;
        }

        LivingEntity mob = this.entity instanceof LivingEntity living ? living : null;
        boolean picking = context.isPicking();
        float delta = context.getTransition();
        MobAnimationState baked = context.mobStates == null ? null : context.mobStates.get(this.form);
        EntityAngleOffsets offsets = ModelFormWorldDraw.angleOffsets(context);

        if (mob != null && baked == null && this.stateBake.isArmed())
        {
            this.stateBake.record(MobAnimationCapture.capture(mob, delta, offsets));
        }

        if (baked != null)
        {
            /* The head of the baked state holds the angle offsets of the original at that time: correct it by what this copy has more or less */
            baked = baked.withOffsets(offsets);
        }

        /* The color of the form times the one of the context (the copies of a Trail); the Alpha modifiers that reach the whole form set the opacity */
        Color tint = new Color().set(context.color);

        tint.mul(this.form.color.get());

        ColorPassPlan formPlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);
        /* The opacity before the alphas: the shells of the outline take the alphas that reach their render layers from it */
        float formOpacity = tint.a;

        tint.a = formPlan.alphaOfForm(tint.a);

        /* The effects of the color modifiers are redraws of the mob, measured in the box of the entity (none with a shader pack) */
        ColorBounds bounds = this.mobBounds();
        ColorPassPlan colors = VanillaFormColorPass.limbEffectsOf(formPlan);

        boolean tinted = !picking && (tint.a < 1F || tint.r < 1F || tint.g < 1F || tint.b < 1F);

        /* The pose of the form with what the modifiers do to its bones (a Shake in the Limb scope) */
        Pose pose = this.posedByModifiers(this.form.pose.get());

        /* The bones that an Alpha modifier names have an opacity of their own: they are drawn apart from the rest, each opacity as a draw of its own */
        List<TintGroup> alphaGroups = picking ? List.of() : this.tintGroups(formPlan, tint, pose, this.form.poseOverlay.get());

        /* The outline of a bone fades with it: what an Alpha modifier in the Limb scope and the pose do to a bone is in its opacity (as for a model form) */
        if (!picking)
        {
            Pose overlayPose = this.form.poseOverlay.get();

            OutlineMobShells.limbOpacity((bone, shellPlan) ->
            {
                PoseTransform own = pose.transforms.get(bone);
                PoseTransform over = overlayPose.transforms.get(bone);

                /* The alphas of the plan of the group of shells that is drawn (the one of the body when they are all alike) */
                return shellPlan.alphaOfLimb(LimbTarget.boneId(bone), shellPlan.alphaOfForm(formOpacity) * (own == null ? 1F : own.color.a) * (over == null ? 1F : over.color.a));
            });
        }

        /* The body has no opacity but a group of shells does (a Color Alpha in another render layer): the mob is then drawn with nothing visible, so its cuboids are collected and their
         * shells are drawn (and go to the contour) when the scope closes */
        boolean shellsShow = !picking && !context.ui && this.shellsShow(formOpacity, tint.a);

        /* A fully transparent mob draws nothing: its invisible fragments would still write depth. */
        if (alphaGroups.isEmpty() && !picking && !context.ui && SoftOpacityPolicy.classify(tint.a) == SoftClass.HIDDEN && !shellsShow)
        {
            return;
        }

        float drawDelta = baked == null ? delta : baked.delta();

        /* A copy of a Trail in the Limb scope shows only some bones of the mob */
        Predicate<String> limbs = context.limbBones == null ? null : MobLimbFilter.only(context.limbBones);

        /* The bones that ask for no shading when the mob does not: drawn apart, after the pack composed the frame */
        Set<String> noshadingBones = picking || this.form.noshadingOpacity.get() || !BBSModClient.getSoftTransparency().getGate().canDeferPostComposite(context.ui, false)
            ? Set.of() : this.noshadingBones(pose, this.form.poseOverlay.get());
        boolean[] noshadingDraw = new boolean[1];

        MobAnimationState bakedState = baked;
        AlphaEmit emitAt = (limbFilter, group, boneTint) ->
        {
            /* The tint of this group of bones: the one of the mob, or the one the colour of a bone or an Alpha modifier gives them */
            Color groupTint = boneTint;
            boolean groupTinted = !picking && (groupTint.a < 1F || groupTint.r < 1F || groupTint.g < 1F || groupTint.b < 1F);

            boolean invisible = !picking && !context.ui && SoftOpacityPolicy.classify(groupTint.a) == SoftClass.HIDDEN;

            if (invisible && !shellsShow)
            {
                return;
            }

            MobMotion motion = group == null ? null : group.motion();
            /* A group of a copy of a Trail replays the state the copy had at the time of the group */
            MobAnimationState groupBaked = group == null || group.baked() == null ? bakedState : group.baked().withOffsets(offsets);
            float stepDelta = group != null && group.baked() != null ? groupBaked.delta()
                : motion == null || Float.isNaN(motion.delta()) ? drawDelta : motion.delta();

            /* The outline of a group follows its opacity (what the outline was begun with is the opacity of the context) */
            float contextOpacity = (context.color >>> 24) / 255F;
            float outlineFactor = contextOpacity <= 0F ? 0F : groupTint.a / contextOpacity;

            if (invisible)
            {
                this.drawWithoutBody(new MobDraw(context.stack, context.light, context.overlay, context.entity, null, groupBaked, stepDelta, null, false, context.ui,
                    MobAnimationValues.of(this.form), pose, this.form.poseOverlay.get(), this.form.texture.get(), this.form.mobID.get().equals("minecraft:ender_dragon"), null, ColorPassPlan.EMPTY, bounds, null, -1, limbFilter, motion));

                return;
            }

            if (!picking && (this.form.noshadingOpacity.get() || noshadingDraw[0]) && BBSModClient.getSoftTransparency().getGate().canDeferPostComposite(context.ui, false))
            {
                /* No shading: under a shader pack the mob is drawn after the pack composed the frame, with the program of BBS, so the lighting and shadows of the pack do not touch it */
                MatrixStack queued = SoftFlatDraw.copyOf(context.stack);
                MobDraw draw = new MobDraw(queued, context.light, context.overlay, context.entity, null, groupBaked, stepDelta, groupTint, false, context.ui,
                    MobAnimationValues.of(this.form), pose.copy(), this.form.poseOverlay.get().copy(), this.form.texture.get(), this.form.mobID.get().equals("minecraft:ender_dragon"), GlintModifierPlans.bodyTableOf(this.form), SoftTransparencyBrightness.plan(colors, groupTint.a), bounds, null, -1, limbFilter, motion);

                this.captureOutline(draw, outlineFactor);

                if (SoftFlatDraw.tryDeferPostComposite(groupTint.a, true, context.ui, false, true, true, () -> SoftFlatDraw.eyeDistanceSq(queued), () -> this.replayWithBbsProgram(draw)))
                {
                    return;
                }
            }

            if (!picking && BBSModClient.getSoftTransparency().getGate().shouldDefer(groupTint.a, context.ui, false))
            {
                /* A translucent mob is drawn later, back to front with the other soft forms and after the clouds, with what it needs of the form kept now. */
                MatrixStack queued = SoftFlatDraw.copyOf(context.stack);
                MobDraw draw = new MobDraw(queued, context.light, context.overlay, context.entity, null, groupBaked, stepDelta, groupTint, SoftOpacityPolicy.writesDepth(groupTint.a), context.ui,
                    MobAnimationValues.of(this.form), pose.copy(), this.form.poseOverlay.get().copy(), this.form.texture.get(), this.form.mobID.get().equals("minecraft:ender_dragon"), GlintModifierPlans.bodyTableOf(this.form), SoftTransparencyBrightness.plan(colors, groupTint.a), bounds, null, -1, limbFilter, motion);

                /* A queued draw is replayed after the outline scope closed: its silhouette goes to the outline now */
                this.captureOutline(draw, outlineFactor);

                if (this.deferPieces(draw))
                {
                    return;
                }

                if (SoftFlatDraw.tryDefer(groupTint.a, context.ui, false, true, () -> SoftFlatDraw.eyeDistanceSq(queued), () -> this.replay(draw)))
                {
                    return;
                }
            }

            MobDraw live = new MobDraw(context.stack, picking ? 0 : context.light, context.overlay, context.entity, picking ? context : null, groupBaked, stepDelta, groupTinted ? groupTint : null, false, context.ui,
                MobAnimationValues.of(this.form), pose, this.form.poseOverlay.get(), this.form.texture.get(), this.form.mobID.get().equals("minecraft:ender_dragon"), picking ? null : GlintModifierPlans.bodyTableOf(this.form), SoftTransparencyBrightness.plan(colors, groupTint.a), bounds, null, -1, limbFilter, motion);

            ModelOutlineRenderer.get().opacity(outlineFactor, () -> this.drawMob(live));
        };

        AlphaEmit emitShaded = (limbFilter, group, boneTint) ->
        {
            if (noshadingBones.isEmpty())
            {
                emitAt.emit(limbFilter, group, boneTint);

                return;
            }

            emitAt.emit(narrow(limbFilter, MobLimbFilter.except(noshadingBones)), group, boneTint);
            noshadingDraw[0] = true;

            try
            {
                emitAt.emit(narrow(limbFilter, MobLimbFilter.only(noshadingBones)), group, boneTint);
            }
            finally
            {
                noshadingDraw[0] = false;
            }
        };

        BiConsumer<Predicate<String>, MobStepGroup> emit = (limbFilter, group) ->
        {
            if (alphaGroups.isEmpty())
            {
                emitShaded.emit(limbFilter, group, tint);

                return;
            }

            Set<String> named = new HashSet<>();

            for (TintGroup bonesTint : alphaGroups)
            {
                named.addAll(bonesTint.bones());
            }

            emitShaded.emit(narrow(limbFilter, MobLimbFilter.except(named)), group, tint);

            for (TintGroup bonesTint : alphaGroups)
            {
                emitShaded.emit(narrow(limbFilter, MobLimbFilter.only(bonesTint.bones())), group, bonesTint.color());
            }
        };

        /* The bones a Step shows at a time of their own are drawn apart, each group with the values of the entity of its time */
        List<MobStepGroup> groups = picking || context.stepGroups == null ? List.of() : context.stepGroups;

        if (groups.isEmpty())
        {
            emit.accept(limbs, null);

            return;
        }

        Set<String> named = new HashSet<>();

        for (MobStepGroup group : groups)
        {
            named.addAll(group.bones());
        }

        emit.accept(narrow(limbs, MobLimbFilter.except(named)), null);

        for (MobStepGroup group : groups)
        {
            emit.accept(narrow(limbs, MobLimbFilter.only(group.bones())), group);
        }
    }

    /** @return the bones of the poses that ask for no shading */
    private Set<String> noshadingBones(Pose... poses)
    {
        Set<String> bones = new HashSet<>();

        for (Pose pose : poses)
        {
            pose.transforms.forEach((bone, transform) ->
            {
                if (transform.noshadingOpacity)
                {
                    bones.add(bone);
                }
            });
        }

        return bones;
    }

    /** @return whether a group of shells of the outline has an opacity while the body has none: the mob is still drawn, to collect the cuboids its shells are made over */
    private boolean shellsShow(float formOpacity, float bodyOpacity)
    {
        OutlineGeometryTable shells = OutlineGeometryModifiers.wholeTableOf(this.form);

        if (shells == null || shells.isEmpty())
        {
            return false;
        }

        for (ColorElementPlans.Group group : ColorElementPlans.of(VanillaFormColorPass.wholePlanOf(this.form), null, shells, formOpacity, bodyOpacity, null).groups())
        {
            if (SoftOpacityPolicy.classify(group.opacity()) != SoftClass.HIDDEN)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * The mob drawn with no colour and no depth, only to go through the hooks that collect its cuboids and send its layers to the contour (the same draw {@link #captureOutline} makes for a
     * queued one): what is shown of an invisible mob are its shells and its contour. The contour takes the body at the opacity of its output layer, so the context does not fade it.
     */
    private void drawWithoutBody(MobDraw draw)
    {
        try (RenderStateGuard guard = new RenderStateGuard())
        {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);

            ModelOutlineRenderer.get().opacity(1F, () -> this.drawMob(draw));
        }
    }

    /**
     * Sends the silhouette of a draw that is going to be queued to the outline, at the opacity of the draw. The geometry is drawn once more with
     * nothing visible (no colour, no depth) just to go through the layer hook of the outline, with no effect, glint or tint.
     */
    private void captureOutline(MobDraw draw, float opacity)
    {
        ModelOutlineRenderer outline = ModelOutlineRenderer.get();

        if (!outline.isActive() || opacity <= 0F)
        {
            return;
        }

        MobDraw silhouette = new MobDraw(SoftFlatDraw.copyOf(draw.stack()), draw.light(), draw.overlay(), draw.target(), null, draw.baked(), draw.delta(), null, false, draw.ui(),
            draw.values(), draw.pose().copy(), draw.poseOverlay().copy(), draw.texture(), draw.dragon(), null, ColorPassPlan.EMPTY, draw.bounds(), null, -1, draw.limbs(), draw.motion());

        try (RenderStateGuard guard = new RenderStateGuard())
        {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);

            outline.opacity(opacity, () -> this.drawMob(silhouette));
        }
    }

    /** One draw of the mob for a group of bones: the filter that restricts it, the group of a Step that holds it, and its opacity. */
    @FunctionalInterface
    private interface AlphaEmit
    {
        void emit(Predicate<String> limbFilter, MobStepGroup group, Color tint);
    }

    /** Some bones of a mob and the tint they are drawn with, other than the one of the rest of the mob. */
    private record TintGroup(Color color, Set<String> bones)
    {}

    /**
     * The bones whose tint is not the one of the mob, grouped by tint: the colour the pose gives a bone (the pose of the form times its overlay) and the
     * opacity an Alpha modifier in the Limb scope gives it. The bones left at the tint of the mob stay with the rest.
     */
    private List<TintGroup> tintGroups(ColorPassPlan plan, Color base, Pose pose, Pose overlay)
    {
        Set<String> candidates = new LinkedHashSet<>();

        for (String limb : plan.alphaLimbs())
        {
            candidates.add(limb.startsWith(LimbTarget.LIMB_SEGMENT + "/") ? limb.substring(LimbTarget.LIMB_SEGMENT.length() + 1) : limb);
        }

        candidates.addAll(pose.transforms.keySet());
        candidates.addAll(overlay.transforms.keySet());

        Map<List<Float>, TintGroup> groups = new LinkedHashMap<>();

        for (String bone : candidates)
        {
            PoseTransform own = pose.transforms.get(bone);
            PoseTransform over = overlay.transforms.get(bone);
            Color a = own == null ? Color.white() : own.color;
            Color b = over == null ? Color.white() : over.color;
            float alpha = plan.alphaOfLimb(LimbTarget.boneId(bone), base.a * a.a * b.a);
            float red = base.r * a.r * b.r;
            float green = base.g * a.g * b.g;
            float blue = base.b * a.b * b.b;

            if (red == base.r && green == base.g && blue == base.b && alpha == base.a)
            {
                continue;
            }

            groups.computeIfAbsent(List.of(red, green, blue, alpha), (key) -> new TintGroup(new Color().set(red, green, blue, alpha), new HashSet<>())).bones().add(bone);
        }

        return new ArrayList<>(groups.values());
    }

    private static Predicate<String> narrow(Predicate<String> outer, Predicate<String> inner)
    {
        return outer == null ? inner : outer.and(inner);
    }

    /**
     * The pose with the modifiers applied to the bones of the mob (as {@code ModelFormRenderer} does for a model): every bone gets an entry
     * so a modifier in the Limb scope has a transform to move, and the armed frame of the form says when and in which context.
     *
     * @return {@code base} itself when no modifier acts on the form
     */
    private Pose posedByModifiers(Pose base)
    {
        ModifierPlaybackFrame frame = this.form.modifierPlayback;

        if (!ModifiersFeatures.isEnabled() || !frame.shouldApply(this.form))
        {
            return base;
        }

        Pose pose = base.copy();

        for (String bone : this.getBones())
        {
            pose.get(bone);
        }

        if (pose.transforms.isEmpty())
        {
            return base;
        }

        if (frame.isExplicit())
        {
            ModifierPosePlayback.applyToPose(pose, this.form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers(), null);
        }
        else
        {
            ModifierPosePlayback.applyToPose(pose, this.form, ModifierKeyframeContext.FORM_DEFAULTS, null, this.clientTick(), null, null);
        }

        return pose;
    }

    /**
     * Puts the walk cycle and the age of the entity the form belongs to on the mob right before it is drawn. The mob copies them
     * once per tick, so a Step modifier that holds them for this draw (the limb swing and the age are read at the stepped time)
     * would never reach it, and its limbs would only be as steppy as the ticks.
     *
     * @return what puts the mob back as the tick left it
     */
    private Runnable syncHeldMotion(LivingEntity mob, IEntity target)
    {
        if (!(mob.limbAnimator instanceof LimbAnimatorAccessor own) || !(target.getLimbAnimator() instanceof LimbAnimatorAccessor source))
        {
            return null;
        }

        float pos = own.getPos();
        float speed = own.getSpeed();
        float prevSpeed = own.getPrevSpeed();
        int age = mob.age;
        float headYaw = mob.headYaw;
        float prevHeadYaw = mob.prevHeadYaw;
        float pitch = mob.getPitch();
        float prevPitch = mob.prevPitch;

        /* The angles of the Movement group are held on the entity of the form for this draw too (the mob is at yaw 0, so its head is the head minus the body) */
        mob.headYaw = target.getHeadYaw() - target.getBodyYaw();
        mob.prevHeadYaw = target.getPrevHeadYaw() - target.getPrevBodyYaw();
        mob.setPitch(target.getPitch());
        mob.prevPitch = target.getPrevPitch();
        own.setPos(source.getPos());
        own.setSpeed(source.getSpeed());
        own.setPrevSpeed(source.getPrevSpeed());
        mob.age = target.getAge();

        return () ->
        {
            own.setPos(pos);
            own.setSpeed(speed);
            own.setPrevSpeed(prevSpeed);
            mob.age = age;
            mob.headYaw = headYaw;
            mob.prevHeadYaw = prevHeadYaw;
            mob.setPitch(pitch);
            mob.prevPitch = prevPitch;
        };
    }

    /**
     * Puts the values of a group of bones on the mob for its draw.
     *
     * @return what puts the mob back as it was
     */
    private Runnable applyMotion(LivingEntity mob, MobMotion motion)
    {
        int age = mob.age;

        mob.age = motion.age();

        if (!(mob.limbAnimator instanceof LimbAnimatorAccessor own))
        {
            return () -> mob.age = age;
        }

        float pos = own.getPos();
        float speed = own.getSpeed();
        float prevSpeed = own.getPrevSpeed();

        own.setPos(motion.limbPos());
        own.setSpeed(motion.limbSpeed());
        own.setPrevSpeed(motion.limbPrevSpeed());

        return () ->
        {
            mob.age = age;
            own.setPos(pos);
            own.setSpeed(speed);
            own.setPrevSpeed(prevSpeed);
        };
    }

    /** The queued draw: the state the live path would have had, then the draw. */
    private void replay(MobDraw draw)
    {
        try (RenderStateGuard guard = new RenderStateGuard())
        {
            if (!draw.ui())
            {
                BBSRendering.setupMatchingWorldDiffuseLighting();
            }

            if (draw.capture() != null || draw.ui())
            {
                this.drawMob(draw);

                return;
            }

            /* The outline of a queued mob is made here, with the mob: the cuboids it draws are collected and their shells drawn right after, in the queue entry of the mob */
            try (OutlineMobShells.Scope shells = OutlineMobShells.begin(this.form, false, draw.tint() == null ? 1F : ShellGroupPasses.formOpacityOf(VanillaFormColorPass.wholePlanOf(this.form), draw.tint().a), draw.stack(), draw.light(), VanillaFormColorPass.wholePlanOf(this.form), draw.bounds(), draw.glint() == null ? null : GlintModifierPlans.tableOf(this.form)))
            {
                this.drawMob(draw);
            }
        }
    }

    /**
     * Queues a translucent mob as one entry per cuboid, each sorted by its own distance, plus one for what is not a cuboid, so its
     * parts are blended in the right order against the other soft forms and not only against each other. The mob is drawn once, into
     * a capture; every entry replays the vertices of its piece through the draw of the mob, so the tint, the color effects and the
     * glint apply to it as to the whole mob.
     *
     * @return whether it was queued; otherwise (the setting is off, or it is not a sorted translucent mob) the caller queues it whole
     */
    private boolean deferPieces(MobDraw draw)
    {
        boolean pieces = BBSSettings.mobPieceSorting == null || BBSSettings.mobPieceSorting.get();
        boolean sorted = BBSSettings.mobFaceSorting == null || BBSSettings.mobFaceSorting.get();

        if (!pieces || !sorted || draw.tint() == null || draw.tint().a >= 1F)
        {
            return false;
        }

        MobCapture capture = new MobCapture();

        try (MobCapture ignored = capture.open())
        {
            Runnable record = () -> this.withEntityState(draw, () -> MinecraftClient.getInstance().getEntityRenderDispatcher().render(this.entity, 0D, 0D, 0D, 0F, draw.delta(), draw.stack(), capture.provider(), draw.light()));

            if (draw.limbs() == null)
            {
                record.run();
            }
            else
            {
                MobLimbFilter.during(draw.limbs(), record);
            }
        }

        if (capture.cuboidCount() == 0)
        {
            capture.recycle();

            return false;
        }

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        boolean rest = capture.has(-1);
        double[] distances = new double[capture.cuboidCount()];
        int entries = rest ? 1 : 0;

        for (int i = 0; i < distances.length; i++)
        {
            distances[i] = capture.distanceSq(i, modelView);
            entries += distances[i] >= 0D ? 1 : 0;
        }

        capture.retain(entries);

        double farthest = 0D;

        for (int i = 0; i < distances.length; i++)
        {
            if (distances[i] >= 0D)
            {
                double distance = distances[i];

                farthest = Math.max(farthest, distance);
                this.deferPiece(draw, capture, i, () -> distance);
            }
        }

        if (rest)
        {
            farthest = Math.max(farthest, SoftFlatDraw.eyeDistanceSq(draw.stack()));
            this.deferPiece(draw, capture, -1, () -> SoftFlatDraw.eyeDistanceSq(draw.stack()));
        }

        /* The cuboids were collected for the outline while the mob was recorded: their shells are queued behind the pieces */
        OutlineMobShells.noteQueued(farthest);

        return true;
    }

    private void deferPiece(MobDraw draw, MobCapture capture, int piece, DoubleSupplier distance)
    {
        /* A piece is one cuboid of one bone: it takes the effects of that bone, so the replay needs no filter */
        MobDraw entry = draw.withPiece(capture, piece, MobColorLimbs.planOfBone(draw.colors(), draw.bounds(), capture.boneOf(piece)));
        boolean queued = SoftFlatDraw.tryDefer(draw.tint().a, draw.ui(), false, true, distance, () ->
        {
            try
            {
                this.replay(entry);
            }
            finally
            {
                capture.release();
            }
        });

        if (!queued)
        {
            capture.release();
        }
    }

    /**
     * The state of the entity for one draw of the mob: the walk cycle and head it shows, the pose, the animation values. The body runs
     * inside it and everything is put back as it was after.
     */
    private void withEntityState(MobDraw draw, Runnable body)
    {
        if (draw.capture() != null)
        {
            /* A piece of a captured mob replays vertices: there is no entity to pose, only the matrix of the draw */
            draw.stack().push();

            try
            {
                if (draw.dragon())
                {
                    draw.stack().multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
                }

                body.run();
            }
            finally
            {
                draw.stack().pop();
            }

            return;
        }

        LivingEntity mob = this.entity instanceof LivingEntity living ? living : null;
        FormRenderingContext picking = draw.picking();
        Runnable restoreState = null;

        draw.stack().push();

        try
        {
            if (mob != null && draw.baked() != null)
            {
                /* A Trail copy: the walk cycle, swing and head of the time it shows, not the ones of the live mob. */
                restoreState = MobAnimationCapture.apply(mob, draw.baked());
            }
            else if (mob != null && draw.target() != null)
            {
                restoreState = this.syncHeldMotion(mob, draw.target());
            }

            /* A group of bones that a Step holds at its own time is animated from the values of that time */
            if (mob != null && draw.baked() == null && draw.motion() != null)
            {
                Runnable held = restoreState;
                Runnable motion = this.applyMotion(mob, draw.motion());

                restoreState = held == null ? motion : () ->
                {
                    motion.run();
                    held.run();
                };
            }

            if (draw.dragon())
            {
                draw.stack().multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            }

            if (mob != null)
            {
                int v = draw.overlay() >> 16 & '￿';

                mob.hurtTime = v != 10 ? 100 : 0;
            }

            if (picking != null)
            {
                MobPoseRenderContext.enterPicking(this.getSkeleton(), draw.pose(), draw.poseOverlay(), picking.stencilMap);
            }
            else
            {
                MobPoseRenderContext.enter(this.getSkeleton(), draw.pose(), draw.poseOverlay());
            }

            if (this.entity instanceof PlayerAnimationEntity player)
            {
                player.prepare(draw.target());
            }

            try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, draw.values(), draw.delta()))
            {
                body.run();
            }
            finally
            {
                if (this.entity instanceof PlayerAnimationEntity player)
                {
                    player.clearAnimationTarget();
                }

                MobPoseRenderContext.exit();
            }
        }
        finally
        {
            draw.stack().pop();

            if (restoreState != null)
            {
                restoreState.run();
            }
        }
    }

    /**
     * What a mob draw needs, kept when it is queued.
     *
     * @param picking    the picking context, or {@code null} when it is not a picking draw
     * @param baked      the animation state of a Trail copy, or {@code null} for the mob as it is
     * @param tint       the color and opacity to draw with, or {@code null} for none
     * @param depthWrite whether a translucent draw writes depth (the soft queue decides it by the opacity)
     */
    private record MobDraw(
        MatrixStack stack,
        int light,
        int overlay,
        IEntity target,
        FormRenderingContext picking,
        MobAnimationState baked,
        float delta,
        Color tint,
        boolean depthWrite,
        boolean ui,
        MobAnimationValues values,
        Pose pose,
        Pose poseOverlay,
        Link texture,
        boolean dragon,
        GlintTable glint,
        ColorPassPlan colors,
        ColorBounds bounds,
        MobCapture capture,
        int piece,
        Predicate<String> limbs,
        MobMotion motion
    )
    {
        /** The same draw replaying the vertices of one piece of {@code capture}: a cuboid, or -1 for what is not a cuboid */
        private MobDraw withPiece(MobCapture capture, int piece, ColorPassPlan colors)
        {
            return new MobDraw(this.stack, this.light, this.overlay, this.target, this.picking, this.baked, this.delta, this.tint, this.depthWrite, this.ui,
                this.values, this.pose, this.poseOverlay, this.texture, this.dragon, this.glint, colors, this.bounds, capture, piece, this.limbs, this.motion);
        }
    }

    /** The box of the entity on the ground of the form: what the masks of the color effects that are relative to the form measure against. */
    private ColorBounds mobBounds()
    {
        double half = this.entity == null ? 0.5D : this.entity.getWidth() / 2D;
        double height = this.entity == null ? 1D : this.entity.getHeight();

        return new ColorBounds(-half, 0D, -half, half, height, half);
    }

    private void renderEntity(MobDraw draw, CustomVertexConsumerProvider consumers)
    {
        this.renderEntity(draw, consumers, draw.light());
    }

    private void renderEntity(MobDraw draw, CustomVertexConsumerProvider consumers, int light)
    {
        if (draw.capture() != null)
        {
            draw.capture().replay(consumers, draw.piece(), draw.light(), light, true);

            return;
        }

        MinecraftClient.getInstance().getEntityRenderDispatcher().render(this.entity, 0D, 0D, 0D, 0F, draw.delta(), draw.stack(), consumers, light);
    }

    /**
     * The mob once per pass of the color effects, each with the program of the effect (the layers of the mob are drawn with the BBS model
     * shader, which takes the layer uniforms); with no effect it is the one draw there always was.
     *
     * @param first    the flag that makes the first layer of a draw bind the texture of the form again
     * @param program  the program the layers of the pass are drawn with, read by the hook of the draw
     * @param sorted   whether each pass sorts the faces of a translucent mob back to front (every pass has its own sorter)
     */
    private void renderEffects(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first, ShaderProgram[] program, boolean sorted)
    {
        if (draw.capture() != null)
        {
            /* A piece of a captured mob is one bone already, with the plan of that bone */
            this.renderEffectPasses(draw, draw.colors(), consumers, first, program, sorted);

            return;
        }

        /* The bones that effects or outline styles name are drawn apart from the rest, each group with its own plan */
        ModelOutlineRenderer outline = ModelOutlineRenderer.get();

        MobColorLimbs.run(draw.colors(), draw.bounds(), outline.namedLimbs(), outline::reachSignature, (plan, filter, limb) ->
        {
            if (filter == null)
            {
                this.renderEffectPasses(draw, plan, consumers, first, program, sorted);
            }
            else
            {
                MobLimbFilter.during(filter, () -> outline.route(limb, () -> this.renderEffectPasses(draw, plan, consumers, first, program, sorted)));
            }
        });
    }

    /** @return whether the mob is drawn once, with no effect and no outline style that names a bone */
    private boolean isPlain(MobDraw draw)
    {
        return !this.bbsProgram && draw.colors().isEmpty() && (draw.capture() != null || ModelOutlineRenderer.get().namedLimbs().isEmpty());
    }

    /**
     * The mob drawn with its colour effects under a shader pack: the layers keep the programs of the pack and the effects go into each one as
     * it starts to draw. The order is the one of the passes without a pack: the effects of the shader, the glows, the luminous paints.
     */
    /** The mob with the program of BBS in every layer, with no effect: the layers do not take the lighting and shadows of the shader pack. */
    private void drawBbsProgram(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first, ShaderProgram[] program, boolean sorted)
    {
        ShaderProgram model = BBSShaders.getModel();

        /* The vertices of the layers are already transformed, so the program takes the normals as they are */
        if (model.getUniform("NormalMat") != null)
        {
            model.getUniform("NormalMat").set(new Matrix3f());
        }

        this.drawShaded(draw, consumers, first, program, sorted, () -> model, draw.tint() == null ? Color.white() : draw.tint(), draw.light());
    }

    /** Replays a mob queued after the shader pack composed the frame, with the program of BBS. */
    private void replayWithBbsProgram(MobDraw draw)
    {
        this.bbsProgram = true;

        try
        {
            /* Nothing of the pack is left to follow: the effects and the glint use the programs of BBS, as without a pack */
            VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> this.replay(draw)));
        }
        finally
        {
            this.bbsProgram = false;
        }
    }

    private void renderPackPass(MobDraw draw, ColorPassPlan plan, CustomVertexConsumerProvider consumers, BooleanHolder first, ShaderProgram[] program, boolean sorted)
    {
        Color base = draw.tint() == null ? Color.white() : draw.tint();

        this.drawPackPass(draw, consumers, first, sorted, MobPackColorPass.shaderSteps(plan.shaderSteps(), draw.bounds(), draw.stack()), null, draw.light());

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.GLOW))
        {
            SurfaceColor glow = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED, step.e(), step.flatMix());

            if (glow.intensity() == 0F)
            {
                continue;
            }

            ColorPassPlan layers = ColorPassPlan.of(step);

            /* The halo is drawn apart, with the program of BBS, as without a pack */
            ModelGlowRenderer.get().capture(glow, layers, draw.bounds(), draw.stack(), ColorShaders.ENTITY, base,
                (selected, shade, illumination) -> this.drawShaded(draw, consumers, first, program, sorted, selected, shade, illumination));

            Color emission = base.copy();
            /* Half-float HDR targets cannot represent brighter finite colors. */
            float magnitude = Math.min(65504F, Math.max(1F, Math.abs(glow.intensity())));

            emission.r *= magnitude;
            emission.g *= magnitude;
            emission.b *= magnitude;

            float gain = MobPackColorPass.gainOf(emission);

            this.drawPackRedraw(draw, consumers, first, sorted, MobPackColorPass.redraw(glow, 2, layers, draw.bounds(), draw.stack(),
                glow.intensity() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO, glow.intensity() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA, gain), MobPackColorPass.unitOf(emission, gain));
        }

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.LUMINOUS))
        {
            /* The program of the pack would light the paint again: it is drawn after the pack composed the frame, with the program of BBS */
            if (!this.overlayOnly && this.deferLuminous(draw, ColorPassPlan.of(step)))
            {
                continue;
            }

            SurfaceColor paint = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED);

            this.drawPackRedraw(draw, consumers, first, sorted, MobPackColorPass.redraw(paint, 3, ColorPassPlan.of(step), draw.bounds(), draw.stack(),
                GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1F), new Color().set(1F, 1F, 1F, base.a));
        }
    }

    /**
     * Queues one luminous paint of the mob to the queue drawn after the shader pack composed the frame, as an overlay (only the paint, no
     * body) with the pose and the stack the mob has now.
     */
    private boolean deferLuminous(MobDraw draw, ColorPassPlan paint)
    {
        if (BBSSettings.postCompositeDepth != null && !BBSSettings.postCompositeDepth.get())
        {
            /* Without the depth of the scene the queue draws with no depth test: the paint would show through everything */
            return false;
        }

        MobDraw overlay = new MobDraw(SoftFlatDraw.copyOf(draw.stack()), draw.light(), draw.overlay(), draw.target(), null, draw.baked(), draw.delta(), draw.tint(), false, draw.ui(),
            draw.values(), draw.pose().copy(), draw.poseOverlay().copy(), draw.texture(), draw.dragon(), null, paint, draw.bounds(), draw.capture(), draw.piece(), draw.limbs(), draw.motion());

        return SoftFlatDraw.deferPostComposite(draw.ui(), false, true, () -> SoftFlatDraw.eyeDistanceSq(overlay.stack()), () ->
        {
            this.overlayOnly = true;

            try
            {
                VanillaFormColorPass.forcingNativePrograms(() -> this.replay(overlay));
            }
            finally
            {
                this.overlayOnly = false;
            }
        });
    }

    /** A redraw over the mob: the glow of a bone is added to what is there, the paint covers it, and neither writes depth. */
    private void drawPackRedraw(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first, boolean sorted, MobPackColorPass pass, Color color)
    {
        try (RenderPassState state = new RenderPassState())
        {
            this.drawPackPass(draw, consumers, first, sorted, pass, color, LightmapTextureManager.MAX_LIGHT_COORDINATE);
        }
    }

    /**
     * @param shade the colour the layers are drawn with, or {@code null} for the one the mob has
     */
    private void drawPackPass(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first, boolean sorted, MobPackColorPass pass, Color shade, int light)
    {
        try (pass)
        {
            this.packColors = pass;
            first.bool = false;

            if (shade != null)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(shade));
            }

            if (sorted)
            {
                try (MobQuadSorter sorter = MobQuadSorter.begin())
                {
                    this.renderEntity(draw, consumers, light);
                    sorter.flush();
                }
            }
            else
            {
                this.renderEntity(draw, consumers, light);
            }

            consumers.draw();
        }
        finally
        {
            this.packColors = null;

            if (shade != null)
            {
                consumers.setSubstitute(draw.tint() == null ? null : BBSRendering.getColorConsumer(draw.tint()));
            }
        }
    }

    /** One draw of the mob with a program of BBS and a colour, as the passes of the effects without a shader pack do it. */
    private void drawShaded(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first, ShaderProgram[] program, boolean sorted, Supplier<ShaderProgram> selected, Color shade, int illumination)
    {
        program[0] = VanillaFormColorPass.shaderOf(selected);
        first.bool = false;

        /* The radiance of a glow halo goes above 1, which the colour of a vertex cannot hold: the program multiplies it back */
        float gain = program[0] == null ? 1F : MobPackColorPass.gainOf(shade);

        this.shaderGain = gain;

        if (program[0] != null || draw.tint() != null)
        {
            consumers.setSubstitute(BBSRendering.getColorConsumer(gain == 1F ? shade : MobPackColorPass.unitOf(shade, gain)));
        }

        try
        {
            if (sorted)
            {
                try (MobQuadSorter sorter = MobQuadSorter.begin())
                {
                    this.renderEntity(draw, consumers, illumination);
                    sorter.flush();
                }
            }
            else
            {
                this.renderEntity(draw, consumers, illumination);
            }

            consumers.draw();
        }
        finally
        {
            program[0] = null;
            this.shaderGain = 1F;
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            consumers.setSubstitute(null);
        }
    }

    private void renderEffectPasses(MobDraw draw, ColorPassPlan plan, CustomVertexConsumerProvider consumers, BooleanHolder first, ShaderProgram[] program, boolean sorted)
    {
        if (this.bbsProgram && plan.isEmpty())
        {
            this.drawBbsProgram(draw, consumers, first, program, sorted);

            return;
        }

        if (MobPackColorPass.isActive())
        {
            this.renderPackPass(draw, plan, consumers, first, program, sorted);

            return;
        }

        Color base = draw.tint() == null ? Color.white() : draw.tint();

        if (this.overlayOnly)
        {
            ModelSurfaceColorPass.renderAddedPasses(plan, draw.bounds(), draw.stack(), VanillaFormColorPass.PLAIN, base,
                (selected, shade, illumination) -> this.drawShaded(draw, consumers, first, program, sorted, selected, shade, illumination));

            return;
        }

        VanillaFormColorPass.run(plan, draw.bounds(), draw.stack(), base, draw.light(),
            (selected, shade, illumination) -> this.drawShaded(draw, consumers, first, program, sorted, selected, shade, illumination));
    }

    /**
     * The glints of the modifiers that reach a draw: all of them for the mob, and for a piece of a captured mob (one cuboid of one bone) the
     * ones of the whole form plus the ones that name its bone, which then reach the whole piece.
     */
    private GlintTable glintOf(MobDraw draw)
    {
        if (draw.capture() == null || draw.glint() == null)
        {
            return draw.glint();
        }

        String bone = draw.capture().boneOf(draw.piece());

        return draw.glint().forLimb(bone == null ? null : LimbTarget.boneId(bone));
    }

    /** Runs a draw of the mob with only the bones a glint layer names (ids of limb targets). */
    private void limited(Set<String> limbs, Runnable draw)
    {
        Set<String> bones = new HashSet<>();

        for (String limb : limbs)
        {
            bones.add(limb.startsWith(LimbTarget.LIMB_SEGMENT + "/") ? limb.substring(LimbTarget.LIMB_SEGMENT.length() + 1) : limb);
        }

        MobLimbFilter.during(MobLimbFilter.only(bones), draw);
    }

    /**
     * The glint of the modifier over the mob: the entity drawn again as the glint layer alone. It runs inside the animation
     * scope of the draw (the pose and the values are only valid there) and after the first draw was flushed, so the glint
     * lands on the geometry that is already there. What the dispatcher draws besides the mob (shadow, name tag, lines) and
     * the vanilla glint of its armor are left out.
     */
    private void drawGlint(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first)
    {
        consumers.draw();

        if (this.drawOwnGlint(draw, consumers, first))
        {
            return;
        }

        /* The entity glint layer is pulled toward the camera (view offset), which the layers of the mob are not: an equal depth test would
         * never pass, so it tests less-or-equal */
        /* The Form mapping: the layer of the game reads the UV only, so the vertices get their place in the space of the mob form as UV */
        Matrix4f toForm = new Matrix4f(draw.stack().peek().getPositionMatrix());
        Matrix3f normalToForm = new Matrix3f(draw.stack().peek().getNormalMatrix());
        boolean invertible = Math.abs(toForm.determinant()) > 1.0E-8F && Math.abs(normalToForm.determinant()) > 1.0E-8F;

        if (invertible)
        {
            toForm.invert();
            normalToForm.invert();
        }

        /* The glint program of the pack, when the patch of GlintAlphaMask reached it, cuts the texels each layer of the mob leaves transparent (the glint layer that replaces it carries its
         * texture) and makes the Form mapping itself, so the UV of the vertices stays the texel. Where it did not, the glint is the one of the pack, and the Form mapping is the UV the
         * consumer writes */
        GlintLayers.withMasks(() -> GlintVanillaPass.render(this.glintOf(draw), draw.tint() == null ? 1F : draw.tint().a, GlintFamily.ENTITY, true, (layer) -> GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer), this::limited, () ->
        {
            boolean form = invertible && GlintContext.isFormMapping();
            boolean shader = form && GlintAlphaMask.supports(GlintAlphaMask.programOf(GlintFamily.ENTITY));

            if (form && !shader)
            {
                consumers.setSubstitute((buffer) -> new GlintFormUvConsumer(buffer, toForm, normalToForm));
            }

            try
            {
                GlintAlphaMask.withFormMatrix(shader ? toForm : null, () ->
                {
                    this.renderEntity(draw, consumers);
                    consumers.draw();
                });
            }
            finally
            {
                if (form && !shader)
                {
                    consumers.setSubstitute(null);
                }
            }
        }));
    }

    /**
     * The glint with the own program of the glint (the one of the models): the image of the style, the Form mapping that blends three
     * projections, the blend and the darkness. Every layer of the mob is drawn with it, the mask is the texture that layer binds, and
     * what is not geometry (shadow, name tag, lines) and the vanilla glint of the armor are left out.
     *
     * @return whether it was drawn; with a shader pack it is not, and the layer of vanilla draws the glint
     */
    private boolean drawOwnGlint(MobDraw draw, CustomVertexConsumerProvider consumers, BooleanHolder first)
    {
        Consumer<RenderLayer> base = CustomVertexConsumerProvider.getHijack();
        float opacity = draw.tint() == null ? 1F : draw.tint().a;

        try
        {
            return GlintAtlasPass.renderOwn(this.glintOf(draw), opacity, draw.stack(), draw.light(), this::limited, (program, style, glint, mask) ->
            {
                first.bool = false;
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    if (base != null)
                    {
                        base.accept(layer);
                    }

                    GlintAtlasPass.setup(program, style, glint, RenderSystem.getShaderTexture(0));
                });
                consumers.setLayerSubstitute((layer) -> GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer) ? null : layer);

                try
                {
                    this.renderEntity(draw, consumers);
                    consumers.draw();
                }
                finally
                {
                    consumers.setLayerSubstitute(null);
                }
            });
        }
        finally
        {
            GlintAtlasPass.finish();

            if (base != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat(base);
            }
        }
    }

    private void drawMob(MobDraw draw)
    {
        if (draw.limbs() == null)
        {
            this.drawMobBones(draw);
        }
        else
        {
            MobLimbFilter.during(draw.limbs(), () -> this.drawMobBones(draw));
        }
    }

    private void drawMobBones(MobDraw draw)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        BooleanHolder first = new BooleanHolder();
        /* The shadow map takes the mob as an opaque caster: no blending and its depth written. Its opacity stays in the colour of the vertices,
         * which is what the dither of the shadow programs reads. */
        boolean translucent = draw.tint() != null && draw.tint().a < 1F && !BBSRendering.isIrisShadowPass();
        FormRenderingContext picking = draw.picking();
        /* Whether the faces of a translucent mob are sorted; otherwise a first pass writes only its depth, and the color pass shows the nearest surface. */
        boolean sorted = BBSSettings.mobFaceSorting == null || BBSSettings.mobFaceSorting.get();
        boolean[] depthOnly = new boolean[1];
        ShaderProgram[] effect = new ShaderProgram[1];

        if (picking != null)
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (!first.bool)
                {
                    this.bindTexture(draw.texture());
                    first.bool = true;
                }

                this.setupTarget(picking, BBSShaders.getPickerModelsProgram());
                RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
            });
        }
        else
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (!first.bool)
                {
                    this.bindTexture(draw.texture());

                    first.bool = true;
                }

                if (this.packColors != null)
                {
                    this.packColors.layer(layer);
                }

                MobPackColorPass.applyGain(this.shaderGain);

                if (effect[0] != null)
                {
                    RenderSystem.enableBlend();
                    RenderSystem.setShader(() -> effect[0]);
                }

                if (translucent)
                {
                    /* The layers of a mob are mostly cutouts, which do not blend: a translucent mob blends, and its faces are sorted back to front (MobQuadSorter) instead of being culled. */
                    RenderSystem.enableBlend();

                    /* A pass of an effect brings its own blend (a glow adds) */
                    if (effect[0] == null && (this.packColors == null || !this.packColors.isRedraw()))
                    {
                        RenderSystem.defaultBlendFunc();
                    }

                    if (depthOnly[0])
                    {
                        RenderSystem.colorMask(false, false, false, false);
                        RenderSystem.depthMask(true);
                    }
                    else if (!draw.depthWrite())
                    {
                        RenderSystem.depthMask(false);
                    }
                }
            });
        }

        try
        {
            if (draw.tint() != null)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(draw.tint()));
            }

            this.withEntityState(draw, () ->
            {
                if (translucent && picking == null && sorted)
                {
                    if (this.isPlain(draw))
                    {
                        try (MobQuadSorter sorter = MobQuadSorter.begin())
                        {
                            this.renderEntity(draw, consumers);
                            sorter.flush();
                        }
                    }
                    else
                    {
                        this.renderEffects(draw, consumers, first, effect, true);
                    }

                    /* A translucent mob (the copies of a Trail) has its glint too, faded by its opacity */
                    if (draw.glint() != null)
                    {
                        this.drawGlint(draw, consumers, first);
                    }
                }
                else if (translucent && picking == null)
                {
                    /* Depth first, then color where the depth is the one of the pass before: the nearest surface of each pixel, whatever the order of the faces. */
                    depthOnly[0] = true;
                    this.renderEntity(draw, consumers);
                    consumers.draw();

                    depthOnly[0] = false;
                    RenderSystem.colorMask(true, true, true, true);
                    RenderSystem.depthFunc(GL11.GL_LEQUAL);
                    first.bool = false;

                    if (this.isPlain(draw))
                    {
                        this.renderEntity(draw, consumers);
                    }
                    else
                    {
                        this.renderEffects(draw, consumers, first, effect, false);
                    }

                    if (draw.glint() != null)
                    {
                        this.drawGlint(draw, consumers, first);
                    }
                }
                else
                {
                    if (picking == null && !this.isPlain(draw))
                    {
                        this.renderEffects(draw, consumers, first, effect, false);
                    }
                    else
                    {
                        this.renderEntity(draw, consumers);
                    }

                    if (draw.glint() != null)
                    {
                        this.drawGlint(draw, consumers, first);
                    }
                }
            });

            consumers.draw();
        }
        finally
        {
            if (draw.tint() != null)
            {
                consumers.setSubstitute(null);
            }

            if (translucent)
            {
                RenderSystem.colorMask(true, true, true, true);
            }

            if (translucent && !draw.depthWrite())
            {
                RenderSystem.depthMask(true);
            }

            CustomVertexConsumerProvider.clearRunnables();
        }

        RenderSystem.enableDepthTest();
    }

    @Override
    public void tick(IEntity entity)
    {
        /* The item renderer keeps ticking its forms while the world is closing (saving and quitting), when there is no world to make an entity in */
        if (MinecraftClient.getInstance().world == null)
        {
            return;
        }

        this.ensureEntity();

        if (this.entity != null)
        {
            this.entity.tick();

            this.entity.prevPitch = this.prevPitch;
            this.entity.prevYaw = 0F;

            if (this.entity instanceof LivingEntity livingEntity)
            {
                livingEntity.prevHeadYaw = this.prevYawHead;
                livingEntity.prevBodyYaw = 0F;

                /* Limb swing is so ugly */
                if (livingEntity.limbAnimator instanceof LimbAnimatorAccessor a && entity.getLimbAnimator() instanceof LimbAnimatorAccessor b)
                {
                    a.setPrevSpeed(b.getPrevSpeed());
                    a.setSpeed(b.getSpeed());
                    a.setPos(b.getPos());
                }

                /* Arm swing */
                float handSwingProgress = entity.getHandSwingProgress(0F);

                if (handSwingProgress < this.prevHandSwing)
                {
                    this.prevHandSwing = 0;
                }

                if (handSwingProgress > 0 && this.prevHandSwing == 0)
                {
                    livingEntity.swingHand(Hand.MAIN_HAND);
                }

                this.prevHandSwing = handSwingProgress;
            }

            this.entity.setYaw(0F);
            this.entity.setHeadYaw(entity.getHeadYaw() - entity.getBodyYaw());
            this.entity.setPitch(entity.getPitch());
            this.entity.setBodyYaw(0F);

            this.entity.setPos(entity.getX(), entity.getY(), entity.getZ());
            this.entity.setOnGround(entity.isOnGround());
            this.entity.setSneaking(entity.isSneaking());
            this.entity.setSprinting(entity.isSprinting());
            this.entity.setPose(entity.getEntityPose());
            if (this.entity instanceof LivingEntity living)
            {
                living.equipStack(EquipmentSlot.MAINHAND, entity.getEquipmentStack(EquipmentSlot.MAINHAND));
                living.equipStack(EquipmentSlot.OFFHAND, entity.getEquipmentStack(EquipmentSlot.OFFHAND));
                living.equipStack(EquipmentSlot.HEAD, entity.getEquipmentStack(EquipmentSlot.HEAD));
                living.equipStack(EquipmentSlot.CHEST, entity.getEquipmentStack(EquipmentSlot.CHEST));
                living.equipStack(EquipmentSlot.LEGS, entity.getEquipmentStack(EquipmentSlot.LEGS));
                living.equipStack(EquipmentSlot.FEET, entity.getEquipmentStack(EquipmentSlot.FEET));
            }
            this.entity.age = entity.getAge();
            this.entity.noClip = true;

            this.prevYawHead = entity.getHeadYaw() - entity.getBodyYaw();
            this.prevPitch = entity.getPitch();
        }
    }

    private static class BooleanHolder
    {
        public boolean bool;
    }
}
