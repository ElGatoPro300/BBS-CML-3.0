package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.render.PreviewEntityIds;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.entity.EntitySpawnRequests;
import mchorse.bbs_mod.film.MorphMountSync;
import mchorse.bbs_mod.film.capture.nbt.MobTrackValues;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationCapture;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationClock;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationRenderScope;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationValues;
import mchorse.bbs_mod.forms.renderers.mob.MobDataEntries;
import mchorse.bbs_mod.forms.renderers.mob.MobDefaultTextureResolver;
import mchorse.bbs_mod.forms.renderers.mob.MobDispatch;
import mchorse.bbs_mod.forms.renderers.mob.MobDrawSpec;
import mchorse.bbs_mod.forms.renderers.mob.MobEffectDraw;
import mchorse.bbs_mod.forms.renderers.mob.MobEntityState;
import mchorse.bbs_mod.forms.renderers.mob.MobExtraNbt;
import mchorse.bbs_mod.forms.renderers.mob.MobGeometrySource;
import mchorse.bbs_mod.forms.renderers.mob.MobLimbFilter;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasure;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasurer;
import mchorse.bbs_mod.forms.renderers.mob.MobMotion;
import mchorse.bbs_mod.forms.renderers.mob.MobMotionSync;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSaddle;
import mchorse.bbs_mod.forms.renderers.mob.MobShape;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.forms.renderers.mob.MobTextureRefresh;
import mchorse.bbs_mod.forms.renderers.mob.MobVisualStateApplier;
import mchorse.bbs_mod.forms.renderers.mob.MobWorldTimeClock;
import mchorse.bbs_mod.forms.renderers.model.ModelFormWorldDraw;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.modifiers.bevel.BevelPlan;
import mchorse.bbs_mod.modifiers.bevel.FormBevels;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.modifiers.trail.MobStateBake;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * FormRenderer orchestrator for {@link MobForm}: owns entity lifecycle, skeleton/picking,
 * UI preview, and delegates effect/soft/glint passes and motion sync to {@link MobEffectDraw}
 * and {@link MobMotionSync}.
 */
public class MobFormRenderer extends FormRenderer<MobForm> implements ITickable
{

    public static final GameProfile WIDE = new GameProfile(UUID.fromString("b99a2400-28a8-4288-92dc-924beafbf756"), "McHorseYT");
    public static final GameProfile SLIM = new GameProfile(UUID.fromString("5477bd28-e672-4f87-a209-c03cf75f3606"), "osmiq");

    /** Animation states for Trail copies (memory only, see MobStateBake). */
    public final MobStateBake stateBake = new MobStateBake();

    private Entity entity;
    private String lastId = "";
    private String lastNBT = "";
    private int lastRevision;
    private final MobWorldTimeClock worldTimeClock = new MobWorldTimeClock();
    /** The entity that was before the one being made, for the state that goes over to the new one. */
    private Entity stale;
    /** The NBT keys that were said absent when the entity was last given what the tracks say. */
    private final Set<String> appliedAbsent = new HashSet<>();
    /** The data entries that the tracks gave the entity, to know when it must be made again. */
    private final Set<String> appliedData = new HashSet<>();
    private boolean lastSlim;
    private String lastPlayerName = "";
    private String lastPlayerUuid = "";

    private EntityModel<?> skeletonModel;
    private MobSkeleton skeleton;

    private final MobMotionSync motionSync = new MobMotionSync();
    private final MobEffectDraw effectDraw;
    private final MobMeasurer measurer;
    /** What the geometry modifiers do to the mob in the draw in course, or {@code null}. */
    private MobShape shape;
    /** How much its edges are rounded in the draw in course, or {@code null}. */
    private BevelPlan bevel;
    /** What was needed to cut the faces of each bone. */
    private final Map<String, GeometryQuads> quads = new HashMap<>();
    /** Whether the bones are asked for at another moment: the entity stays as it is then, whatever the tracks say. */
    private boolean evaluating;

    public MobFormRenderer(MobForm form)
    {
        super(form);

        this.effectDraw = new MobEffectDraw(new MobEffectDraw.Host()
        {
            @Override
            public MobForm form()
            {
                return MobFormRenderer.this.form;
            }

            @Override
            public Entity entity()
            {
                return MobFormRenderer.this.entity;
            }

            @Override
            public MobSkeleton skeleton()
            {
                return MobFormRenderer.this.getSkeleton();
            }

            @Override
            public void setupPicker(FormRenderingContext picking)
            {
                MobFormRenderer.this.setupTarget(picking, BBSShaders.getPickerModelsProgram());
            }
        });
        this.measurer = new MobMeasurer(form, this.effectDraw, new MobMeasurer.Host()
        {
            @Override
            public Pose pose()
            {
                return MobFormRenderer.this.posed();
            }

            @Override
            public Link laidOver(Link texture)
            {
                return MobFormRenderer.this.laidOver(texture);
            }

            @Override
            public ColorBounds bounds()
            {
                return MobFormRenderer.this.mobBounds();
            }
        });
    }

    public MobSkeleton getSkeleton()
    {
        this.ensureEntity();

        if (this.entity != null && Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(this.entity) instanceof LivingEntityRenderer renderer)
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

    public Link getDefaultTexture()
    {
        if (Minecraft.getInstance().level == null)
        {
            return null;
        }

        this.ensureEntity();

        return MobDefaultTextureResolver.resolve(this.entity, this.form);
    }

    /** The main texture the mob has on its own, found without drawing it, or {@code null}. */
    public Link getPrimaryTexture()
    {
        if (Minecraft.getInstance().level == null)
        {
            return null;
        }

        this.ensureEntity();

        return this.entity == null ? null : MobDefaultTextureResolver.primary(this.entity);
    }

    @Override
    public List<String> getBones()
    {
        MobSkeleton skeleton = this.getSkeleton();

        return skeleton == null ? super.getBones() : new ArrayList<>(skeleton.getParts().keySet());
    }

    /** @return the bone a bone hangs from, or {@code null} for none */
    public String getParentBone(String bone)
    {
        MobSkeleton skeleton = this.getSkeleton();

        return skeleton == null ? null : skeleton.getParent(bone);
    }

    @Override
    public void collectMatrices(IEntity entity, PoseStack stack, MatrixCache matrices, String prefix, float transition)
    {
        super.collectMatrices(entity, stack, matrices, prefix, transition);

        MobSkeleton skeleton = this.getSkeleton();

        if (skeleton == null || !(this.entity instanceof LivingEntity living))
        {
            return;
        }

        stack.pushPose();
        this.applyTransforms(stack, false, transition);
        MobPoseRenderContext.enter(skeleton, this.form.pose.get(), this.form.poseOverlay.get(), matrices, prefix);

        /* The bones are read where the mob is drawn with them */
        Runnable clock = MobAnimationClock.enter(living, entity, 0, transition);

        try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, transition))
        {
            if (this.entity instanceof PlayerAnimationEntity player)
            {
                player.prepare(entity);
                MobPoseRenderContext.animation(entity, transition);
            }

            EntityPreviewRenderHelper.renderEntity(this.entity, stack, transition, LightTexture.FULL_BRIGHT);
        }
        finally
        {
            if (this.entity instanceof PlayerAnimationEntity player)
            {
                player.clearAnimationTarget();
            }

            MobPoseRenderContext.exit();
            stack.popPose();

            if (clock != null)
            {
                clock.run();
            }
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

    /** The entity the form draws, made if it was not; mounts need it to put a mob on another. */
    public Entity getRenderEntity()
    {
        this.ensureEntity();

        return this.entity;
    }

    private void ensureEntity()
    {
        if (this.evaluating && this.entity != null)
        {
            return;
        }

        String id = this.form.mobID.get();
        String nbt = this.form.mobNBT.get();
        boolean slim = this.form.slim.get();

        String playerName = this.form.playerName.get();
        String playerUuid = this.form.playerUuid.get();

        if (!this.lastId.equals(id) || !this.lastNBT.equals(nbt) || slim != this.lastSlim
            || !this.lastPlayerName.equals(playerName) || !this.lastPlayerUuid.equals(playerUuid))
        {
            this.lastId = id;
            this.lastNBT = nbt;
            this.lastSlim = slim;
            this.lastPlayerName = playerName;
            this.lastPlayerUuid = playerUuid;
            this.stale = this.entity;
            this.entity = null;
        }

        if (this.entity != null && this.entity.level() == Minecraft.getInstance().level)
        {
            this.followTracks();

            return;
        }

        this.replaceEntity(createEntity(this.form), this.entity != null ? this.entity : this.stale);
        this.stale = null;
    }

    /**
     * Makes the new entity the one of the form: what the mods that animate a model keep in the old one goes over to it
     * ({@link MobEntityState}), and what the tracks say is given to it.
     */
    private void replaceEntity(Entity next, Entity previous)
    {
        MobEntityState.carry(previous, next);

        this.entity = next;
        this.lastRevision = this.form.trackValues.nbtRevision();
        this.appliedAbsent.clear();
        this.appliedAbsent.addAll(this.form.trackValues.absent());
        this.appliedData.clear();
        this.worldTimeClock.reset();
        this.applyData();
        MobTextureRefresh.refresh(next);
    }

    /**
     * Gives the entity what the NBT tracks and the data tracks of the replay say at this tick. The NBT is read again
     * only when one of its values changed (the position and the look direction the entity has are kept, as the NBT
     * of a form has none); the entries of the data tracker are set after it, and only when they differ. When a
     * track stops giving an entry that it gave, the entity is made again, as the game has no value to give back.
     */
    private void followTracks()
    {
        MobTrackValues values = this.form.trackValues;

        if (!this.appliedData.isEmpty() && !values.data().keySet().containsAll(this.appliedData))
        {
            this.replaceEntity(createEntity(this.form), this.entity);

            return;
        }

        if (values.nbtRevision() != this.lastRevision
            || this.worldTimeClock.drifted(values.worldTimes(), this.entity.level().getGameTime()))
        {
            Set<String> fresh = new HashSet<>(values.absent());

            fresh.removeAll(this.appliedAbsent);
            this.lastRevision = values.nbtRevision();
            this.readTracks();

            /* The game cannot take a value out of an entity by reading the NBT: a key that must be gone and is still written needs a new entity */
            if (!fresh.isEmpty() && this.stillWrites(fresh))
            {
                this.replaceEntity(createEntity(this.form), this.entity);

                return;
            }

            this.appliedAbsent.clear();
            this.appliedAbsent.addAll(values.absent());
        }

        this.applyData();
    }

    /** Whether the entity, as it is, still writes any of the keys in its NBT. */
    private boolean stillWrites(Set<String> paths)
    {
        try
        {
            CompoundTag written = MobExtraNbt.writeNbt(this.entity);

            for (String path : paths)
            {
                if (NbtPathOverlay.has(written, path))
                {
                    return true;
                }
            }
        }
        catch (RuntimeException exception)
        {}

        return false;
    }

    private void readTracks()
    {
        Entity target = this.entity;

        if (target == null)
        {
            return;
        }

        CompoundTag compound = NbtPathOverlay.of(this.form.mobNBT.get(), this.worldTimeClock.nbt(this.form.trackValues.nbt(), this.form.trackValues.worldTimes(), target.level().getGameTime()), this.form.trackValues.absent());
        Vec3 position = target.position();
        Vec3 velocity = target.getDeltaMovement();
        float yaw = target.getYRot();
        float pitch = target.getXRot();

        compound.putString("id", this.form.mobID.get());
        /* The extra keys of the last reading are taken off before reading; the new ones never hold a key said absent */
        MobExtraNbt.hide(target);
        ValueInput readView = TagValueInput.create(ProblemReporter.DISCARDING, target.registryAccess(), compound);
        target.load(readView);
        MobSaddle.apply(target, compound);
        target.noPhysics = true;
        target.setPos(position);
        target.setDeltaMovement(velocity);
        target.setYRot(yaw);
        target.setXRot(pitch);
        MobExtraNbt.expose(target, compound);
        MobTextureRefresh.refresh(target);
    }

    private void applyData()
    {
        if (this.entity == null || this.form.trackValues.data().isEmpty())
        {
            return;
        }

        for (MobDataEntries.Entry entry : MobDataEntries.of(this.entity))
        {
            Object value = this.form.trackValues.data().get(entry.name());

            if (value == null)
            {
                continue;
            }

            value = this.worldTimeClock.data(entry.name(), value, this.form.trackValues.worldTimes(), this.entity.level().getGameTime());

            if (!MobDataEntries.same(entry.read(this.entity.getEntityData()), value))
            {
                entry.write(this.entity.getEntityData(), value);
                MobTextureRefresh.refresh(this.entity);
            }

            this.appliedData.add(entry.name());
        }
    }

    /** The profile a player form wears: the captured player when it has one, else the stock one of its arm model. */
    private static GameProfile playerProfile(MobForm form, boolean slim)
    {
        String uuid = form.playerUuid.get();
        String name = form.playerName.get();

        if (!uuid.isEmpty())
        {
            try
            {
                return new GameProfile(UUID.fromString(uuid), name.isEmpty() ? null : name);
            }
            catch (IllegalArgumentException exception)
            {}
        }

        return slim ? SLIM : WIDE;
    }

    /** A new entity of the mob of a form, with its data, or {@code null} when there is none to make. */
    public static Entity createEntity(MobForm form)
    {
        String id = form.mobID.get();
        boolean slim = form.slim.get();
        CompoundTag compound = NbtPathOverlay.of(form.mobNBT.get(), form.trackValues.nbt(), form.trackValues.absent());

        Entity entity = PreviewEntityIds.assign(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id)).create(Minecraft.getInstance().level, EntitySpawnRequests.LOAD));

        if (entity == null && form.isPlayer())
        {
            entity = new PlayerAnimationEntity(Minecraft.getInstance().level, playerProfile(form, slim));
        }

        if (entity != null)
        {
            compound.putString("id", id);
            ValueInput readView = TagValueInput.create(ProblemReporter.DISCARDING, entity.registryAccess(), compound);
            entity.load(readView);
            MobSaddle.apply(entity, compound);
            entity.noPhysics = true;
            MobExtraNbt.expose(entity, compound);
        }

        return entity;
    }

    /**
     * The main texture of the mob when {@code texture}, the one the form shows, is only what the modifiers lay over it: the
     * other layers of the mob keep their own then. {@code null} for a texture of the form's own, which takes the place of all.
     */
    private Link laidOver(Link texture)
    {
        return texture != null && this.form.texture.getUnlayered() == null ? this.getPrimaryTexture() : null;
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();
        this.ensureEntity();

        if (this.entity == null)
        {
            return;
        }

        PoseStack stack = new PoseStack();

        stack.pushPose();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        float scale = this.form.uiScale.get() * Math.min(1.8F / Math.max(this.entity.getBbWidth(), this.entity.getBbHeight()), 1F);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.scale(scale, scale, scale);

        if (!this.form.mobID.get().equals("minecraft:ender_dragon"))
        {
            stack.rotate(com.mojang.math.Axis.YP.rotation(MathUtils.PI));
        }

        stack.last().normal().getScale(Vectors.EMPTY_3F);
        stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Link customTexture = this.form.texture.get();
        Link only = this.laidOver(customTexture);

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            if (customTexture != null && MobDefaultTextureResolver.replaces(layer, only))
            {
                BBSModClient.getTextures().bindTexture(customTexture);
            }
        });

        try
        {
            FormLighting.get().entity();
            GlStateManager._enableDepthTest();
            GlStateManager._depthMask(true);
            GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            consumers.setUI(true);
            MobPoseRenderContext.enter(this.getSkeleton(), this.form.pose.get(), this.form.poseOverlay.get());

            try (MobAnimationRenderScope animation = new MobAnimationRenderScope(this.entity, this.form, context.getTransition()))
            {
                MultiBufferSource uiConsumers = MobDefaultTextureResolver.filterProvider(consumers, customTexture, only);

                this.withoutHitbox(() -> MobDispatch.draw(this.entity, MobVisualStateApplier.deathDelta(MobVisualStateApplier.Snapshot.of(this.form), context.getTransition()), stack, uiConsumers, LightTexture.FULL_BRIGHT));
                consumers.endBatch();
            }
            finally
            {
                MobPoseRenderContext.exit();
                consumers.setUI(false);
            }

            BBSRendering.restoreGuiRenderState();
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
            BBSRendering.clearTextureUnit0();
            stack.popPose();
        }

        /* Entity UI fills depth; clear so later 2D UI in the same cell is not buried. */
        DepthConvention.clearDepth();
        GlStateManager._depthFunc(GL11.GL_ALWAYS);
    }

    /** For editor previews and thumbnails: the hitbox of the game (F3 + B) belongs to the world, not to the mob drawn there. */
    private void withoutHitbox(Runnable draw)
    {
        /* The hitboxes of this version of the game are drawn by a debug renderer of the world, which never sees the mob of a form */
        draw.run();
    }

    @Override
    protected MatrixCache motionBones(IEntity entity, float transition)
    {
        this.evaluating = true;

        try
        {
            this.ensureEntity();

            return this.entity == null ? null : this.measurer.measure(entity, transition).bones();
        }
        finally
        {
            this.evaluating = false;
        }
    }

    /** Only the renderer of the mob knows where its bones are, so the mob is measured before it is drawn, when somebody asks for them. */
    @Override
    protected void prepareGeometry(FormRenderingContext context)
    {
        boolean asked = this.geometry.isAsked(context);

        this.geometry.clear();
        this.shape = null;
        this.bevel = FormBevels.of(this.form, this::getBones, this::getParentBone);

        if (asked || this.motion.isArmed())
        {
            this.ensureEntity();
        }

        if (this.entity == null || !asked && !this.motion.isArmed())
        {
            return;
        }

        MobMeasure measure = this.measurer.measure(context);

        if (this.motion.isArmed())
        {
            this.motion.drawBones(measure.bones());
        }

        if (asked)
        {
            MobGeometrySource source = new MobGeometrySource(this.getSkeleton(), measure, this.mobBounds(), () -> this.measureBodyParts(context));

            this.geometry.prepare(source, context, false);
            this.shape = MobShape.of(this.geometry, source, this.quads);
        }
    }

    @Override
    protected Runnable keepDrawState()
    {
        Runnable geometry = super.keepDrawState();
        MobShape shape = this.shape;
        BevelPlan bevel = this.bevel;

        return () ->
        {
            geometry.run();
            this.shape = shape;
            this.bevel = bevel;
        };
    }

    @Override
    public int averageColor()
    {
        Link texture = this.form.texture.get() == null ? this.getDefaultTexture() : this.form.texture.get();

        return AverageColors.texture(texture, this.form.color.get());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        DrawnParts.add(out, bone, this.mobBounds(), root);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        CastRod.duringHands(this.form, () ->
        {
            if (context.modelRenderer)
            {
                this.withoutHitbox(() -> this.render3DMob(context));
            }
            else
            {
                this.render3DMob(context);
            }
        });
    }

    private void render3DMob(FormRenderingContext context)
    {
        if (context.maskPass)
        {
            try (OutlineMobShells.Scope mask = OutlineMobShells.beginMask(this.form, context.stack, context.light, this.mobBounds()))
            {
                this.renderMob(context);
            }

            return;
        }

        ColorPassPlan outlinePlan = context.isPicking() ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        Color outlineTint = new Color().set(context.color);

        outlineTint.mul(this.form.color.get());

        try (OutlineMobShells.Scope shells = OutlineMobShells.begin(
            this.form, context.isPicking(), outlineTint.a, context.stack, context.light,
            outlinePlan, this.mobBounds(), context.isPicking() ? null : GlintModifierPlans.tableOf(this.form)))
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
            MobAnimationState state = MobAnimationCapture.capture(mob, delta, offsets);
            float clock = MobAnimationClock.of(context.entity, 0, delta);

            this.stateBake.record(Float.isNaN(clock) ? state : state.withAge(clock));
        }

        if (baked != null)
        {
            baked = baked.withOffsets(offsets);
        }

        Color tint = new Color().set(context.color);

        tint.mul(this.form.color.get());

        ColorPassPlan formPlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);
        float formOpacity = tint.a;

        tint.a = formPlan.alphaOfForm(tint.a);

        ColorBounds bounds = this.mobBounds();
        ColorPassPlan colors = VanillaFormColorPass.limbEffectsOf(formPlan);
        Pose pose = this.posed();
        List<MobMotionSync.TintGroup> alphaGroups = picking ? List.of() : MobMotionSync.tintGroups(formPlan, tint, pose, this.form.poseOverlay.get());

        if (!picking)
        {
            Pose overlayPose = this.form.poseOverlay.get();

            OutlineMobShells.limbOpacity((bone, shellPlan) ->
            {
                PoseTransform own = pose.transforms.get(bone);
                PoseTransform over = overlayPose.transforms.get(bone);

                return shellPlan.alphaOfLimb(LimbTarget.boneId(bone), shellPlan.alphaOfForm(formOpacity) * (own == null ? 1F : own.color.a) * (over == null ? 1F : over.color.a));
            });
        }

        boolean shellsShow = !picking && !context.ui && this.shellsShow(formOpacity, tint.a);

        if (alphaGroups.isEmpty() && !picking && !context.ui && SoftOpacityPolicy.classify(tint.a) == SoftClass.HIDDEN && !shellsShow)
        {
            return;
        }

        float drawDelta = baked == null ? delta : baked.delta();
        CopyReach.Shown shown = context.shown(this.form);
        Predicate<String> limbs = shown == null || shown.drawn() == null ? null : MobLimbFilter.only(shown.drawn());
        Set<String> noshadingBones = picking || this.form.noshadingOpacity.get() || !BBSModClient.getSoftTransparency().getGate().canDeferPostComposite(context.ui, false)
            ? Set.of() : MobMotionSync.noshadingBones(pose, this.form.poseOverlay.get());

        this.dispatchStepGroups(context, picking, baked, offsets, drawDelta, tint, colors, bounds, pose, alphaGroups, noshadingBones, shellsShow, limbs);
    }

    private void dispatchStepGroups(
        FormRenderingContext context,
        boolean picking,
        MobAnimationState bakedState,
        EntityAngleOffsets offsets,
        float drawDelta,
        Color tint,
        ColorPassPlan colors,
        ColorBounds bounds,
        Pose pose,
        List<MobMotionSync.TintGroup> alphaGroups,
        Set<String> noshadingBones,
        boolean shellsShow,
        Predicate<String> limbs
    )
    {
        boolean[] noshadingDraw = {false};

        AlphaEmit emitAt = (limbFilter, group, boneTint) ->
            this.emitGroup(context, picking, bakedState, offsets, drawDelta, boneTint, colors, bounds, pose, shellsShow, noshadingDraw[0], limbFilter, group);

        AlphaEmit emitShaded = (limbFilter, group, boneTint) ->
        {
            if (noshadingBones.isEmpty())
            {
                emitAt.emit(limbFilter, group, boneTint);

                return;
            }

            emitAt.emit(MobMotionSync.narrow(limbFilter, MobLimbFilter.except(noshadingBones)), group, boneTint);
            noshadingDraw[0] = true;

            try
            {
                emitAt.emit(MobMotionSync.narrow(limbFilter, MobLimbFilter.only(noshadingBones)), group, boneTint);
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

            for (MobMotionSync.TintGroup bonesTint : alphaGroups)
            {
                named.addAll(bonesTint.bones());
            }

            emitShaded.emit(MobMotionSync.narrow(limbFilter, MobLimbFilter.except(named)), group, tint);

            for (MobMotionSync.TintGroup bonesTint : alphaGroups)
            {
                emitShaded.emit(MobMotionSync.narrow(limbFilter, MobLimbFilter.only(bonesTint.bones())), group, bonesTint.color());
            }
        };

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

        emit.accept(MobMotionSync.narrow(limbs, MobLimbFilter.except(named)), null);

        for (MobStepGroup group : groups)
        {
            emit.accept(MobMotionSync.narrow(limbs, MobLimbFilter.only(group.bones())), group);
        }
    }

    private void emitGroup(
        FormRenderingContext context,
        boolean picking,
        MobAnimationState bakedState,
        EntityAngleOffsets offsets,
        float drawDelta,
        Color groupTint,
        ColorPassPlan colors,
        ColorBounds bounds,
        Pose pose,
        boolean shellsShow,
        boolean noshadingBoneDraw,
        Predicate<String> limbFilter,
        MobStepGroup group
    )
    {
        boolean groupTinted = !picking && (groupTint.a < 1F || groupTint.r < 1F || groupTint.g < 1F || groupTint.b < 1F);
        boolean invisible = !picking && !context.ui && SoftOpacityPolicy.classify(groupTint.a) == SoftClass.HIDDEN;

        if (invisible && !shellsShow)
        {
            return;
        }

        MobMotion motion = group == null ? null : group.motion();
        MobAnimationState groupBaked = group == null || group.baked() == null ? bakedState : group.baked().withOffsets(offsets);
        float stepDelta = MobMeasurer.stepDelta(group, groupBaked, drawDelta);
        float contextOpacity = (context.color >>> 24) / 255F;
        float outlineFactor = contextOpacity <= 0F ? 0F : groupTint.a / contextOpacity;
        boolean dragon = MobMeasurer.isDragon(this.form);
        Link texture = this.form.texture.get();
        Link only = this.laidOver(texture);

        if (invisible)
        {
            this.effectDraw.drawWithoutBody(new MobDrawSpec(
                context.stack, context.light, context.overlay, context.entity, null, groupBaked, stepDelta, null, false, context.ui,
                MobAnimationValues.of(this.form), pose, this.form.poseOverlay.get(), texture, only, dragon,
                null, ColorPassPlan.EMPTY, bounds, null, -1, limbFilter, motion, this.shape, this.bevel
            ));

            return;
        }

        if (!picking && (this.form.noshadingOpacity.get() || noshadingBoneDraw) && BBSModClient.getSoftTransparency().getGate().canDeferPostComposite(context.ui, false))
        {
            PoseStack queued = SoftFlatDraw.copyOf(context.stack);
            MobDrawSpec draw = new MobDrawSpec(
                queued, context.light, context.overlay, context.entity, null, groupBaked, stepDelta, groupTint, false, context.ui,
                MobAnimationValues.of(this.form), pose.copy(), this.form.poseOverlay.get().copy(), texture, only, dragon,
                GlintModifierPlans.bodyTableOf(this.form), SoftTransparencyBrightness.plan(colors, groupTint.a), bounds, null, -1, limbFilter, motion, this.shape, this.bevel
            );

            this.effectDraw.captureOutline(draw, outlineFactor);

            if (SoftFlatDraw.tryDeferPostComposite(groupTint.a, true, context.ui, false, true, true, () -> SoftFlatDraw.eyeDistanceSq(queued), () -> this.effectDraw.replayWithBbsProgram(draw)))
            {
                this.prepareStuck(draw);

                return;
            }
        }

        if (!picking && BBSModClient.getSoftTransparency().getGate().shouldDefer(groupTint.a, context.ui, false))
        {
            PoseStack queued = SoftFlatDraw.copyOf(context.stack);
            MobDrawSpec draw = new MobDrawSpec(
                queued, context.light, context.overlay, context.entity, null, groupBaked, stepDelta, groupTint, SoftOpacityPolicy.writesDepth(groupTint.a), context.ui,
                MobAnimationValues.of(this.form), pose.copy(), this.form.poseOverlay.get().copy(), texture, only, dragon,
                GlintModifierPlans.bodyTableOf(this.form), SoftTransparencyBrightness.plan(colors, groupTint.a), bounds, null, -1, limbFilter, motion, this.shape, this.bevel
            );

            this.effectDraw.captureOutline(draw, outlineFactor);

            if (this.effectDraw.deferPieces(draw))
            {
                return;
            }

            if (SoftFlatDraw.tryDefer(groupTint.a, context.ui, false, true, () -> SoftFlatDraw.eyeDistanceSq(queued), () -> this.effectDraw.replay(draw)))
            {
                this.prepareStuck(draw);

                return;
            }
        }

        MobDrawSpec live = new MobDrawSpec(
            context.stack, picking ? 0 : context.light, context.overlay, context.entity, picking ? context : null, groupBaked, stepDelta,
            groupTinted ? groupTint : null, false, context.ui, MobAnimationValues.of(this.form), pose, this.form.poseOverlay.get(),
            texture, only, dragon, picking ? null : GlintModifierPlans.bodyTableOf(this.form),
            SoftTransparencyBrightness.plan(colors, groupTint.a), bounds, null, -1, limbFilter, motion, this.shape, this.bevel
        );

        ModelOutlineRenderer.get().opacity(outlineFactor, () -> this.effectDraw.drawMob(live));
    }

    /** What hangs from the mob is drawn before it, and has to know where its faces are. */
    private void prepareStuck(MobDrawSpec draw)
    {
        if (!this.form.parts.getAllTyped().isEmpty())
        {
            this.effectDraw.prepareShape(draw);
        }
    }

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

    /** The pose of the form with its modifiers. */
    private Pose posed()
    {
        return MobMotionSync.posedByModifiers(this.form, this.form.pose.get(), this.getBones(), this.clientTick());
    }

    private ColorBounds mobBounds()
    {
        double half = this.entity == null ? 0.5D : this.entity.getBbWidth() / 2D;
        double height = this.entity == null ? 1D : this.entity.getBbHeight();

        return new ColorBounds(-half, 0D, -half, half, height, half);
    }

    @Override
    public void tick(IEntity entity)
    {
        if (Minecraft.getInstance().level == null)
        {
            return;
        }

        this.ensureEntity();

        if (this.entity != null)
        {
            this.motionSync.tickEntity(this.entity, entity);
            MorphMountSync.applyRiding(this.entity, entity);
        }
    }

    @FunctionalInterface
    private interface AlphaEmit
    {
        void emit(Predicate<String> limbFilter, MobStepGroup group, Color tint);
    }
}
