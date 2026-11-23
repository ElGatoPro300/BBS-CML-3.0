package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.ItemUseRenderState;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.entity.ActorAnimationAdapter;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.pov.PovParticlePlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.mob.MobBoneFrame;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.ui.film.controller.ReplayGizmoRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class BaseFilmController
{
    public final Film film;

    protected IntObjectMap<IEntity> entities = new IntObjectHashMap<>();

    public boolean paused;
    public int exception = -1;

    private final Map<String, Integer> lastMotionFxTicks = new HashMap<>();
    private final Map<String, Integer> lastItemUseTicks = new HashMap<>();
    private final Map<String, Float> stepDistances = new HashMap<>();
    private final PovParticlePlayback povParticles = new PovParticlePlayback();

    /* Rendering helpers */

    public static void renderEntity(FilmControllerContext context)
    {
        /* A Step Interpolation: the stepped channels are drawn without lerp and the procedural animation is held; put back after */
        StepFilmHold.Pin pin = StepFilmHold.begin(context);

        try
        {
            renderEntityDirect(context);
        }
        finally
        {
            if (pin != null)
            {
                pin.restore();
            }
        }
    }

    private static void renderEntityDirect(FilmControllerContext context)
    {
        IntObjectMap<IEntity> entities = context.entities;
        IEntity entity = context.entity;
        Camera camera = context.camera;
        MatrixStack stack = context.stack;
        float transition = context.transition;

        Form form = entity.getForm();

        if (form == null)
        {
            return;
        }

        Vector3d position = Vectors.TEMP_3D.set(
            Lerps.lerp(entity.getPrevX(), entity.getX(), transition),
            Lerps.lerp(entity.getPrevY(), entity.getY(), transition),
            Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition)
        );

        double cx = camera.getPos().x;
        double cy = camera.getPos().y;
        double cz = camera.getPos().z;

        boolean relative = context.replay != null && context.relative;

        if (relative)
        {
            cx = context.replay.keyframes.x.interpolate(0F) + context.replay.relativeOffset.get().x;
            cy = context.replay.keyframes.y.interpolate(0F) + context.replay.relativeOffset.get().y;
            cz = context.replay.keyframes.z.interpolate(0F) + context.replay.relativeOffset.get().z;
        }

        Matrix4f target = null;
        Matrix4f defaultMatrix = getMatrixForRenderWithRotation(entity, cx, cy, cz, transition);
        float opacity = 1F;

        if (!relative)
        {
            Pair<Matrix4f, Float> pair = getTotalMatrix(entities, form.anchor.get(), defaultMatrix, cx, cy, cz, transition, 0);

            target = pair.a;
            opacity = pair.b;
        }

        if (target != null)
        {
            Vector3f v = target.getTranslation(new Vector3f());
            Vector3f v2 = defaultMatrix.getTranslation(new Vector3f());

            position.x += v.x - v2.x;
            position.y += v.y - v2.y;
            position.z += v.z - v2.z;
        }
        else
        {
            target = defaultMatrix;
        }

        BlockPos pos = BlockPos.ofFloored(position.x, position.y + 0.5D, position.z);
        int sky = entity.getWorld().getLightLevel(LightType.SKY, pos);
        int torch = entity.getWorld().getLightLevel(LightType.BLOCK, pos);
        int light = LightmapTextureManager.pack(torch, sky);
        int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(context.hurtOverlay && entity.getHurtTimer() > 0));

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, Float.isNaN(context.heldTransition) ? transition : context.heldTransition)
            .camera(camera)
            .animationTick(Float.isNaN(context.heldAnimationTick) ? context.animationTick : context.heldAnimationTick)
            .stencilMap(context.map)
            .color(context.color);

        formContext.stepGroups = context.stepGroups;

        /* The masks that follow a replay find it through the replays of this film, in the copies of a Trail as in the form itself */
        FilmReplayPlaces places = context.replay != null && context.replay.getParent() instanceof Replays replays ? new FilmReplayPlaces(replays.getList(), entities, transition) : null;

        /* Trail copies go behind the original (oldest first). The gizmo pass of an actor only adds the axes: the draw of the actor has its copies */
        if (!(context.replayGizmo && context.replay != null && context.replay.actor.get()))
        {
            double copyX = cx;
            double copyY = cy;
            double copyZ = cz;

            ColorReplayView.during(places, () -> CopyFilmRenderer.renderCopies(context, form, copyX, copyY, copyZ, relative));
        }

        stack.push();

        if (relative)
        {
            stack.peek().getPositionMatrix().rotate(context.camera.getRotation());
            stack.peek().getNormalMatrix().rotate(context.camera.getRotation());
        }

        MatrixStackUtils.multiply(stack, target);
        if (!(context.replayGizmo && context.replay.actor.get() && context.map == null))
        {
            ColorReplayView.during(places, () -> FormUtilsClient.render(form, formContext));
        }

        if (UIBaseMenu.renderAxes)
        {
            if (context.bone != null) renderAxes(context.bone, context.local, context.space, context.map, form, entity, transition, stack, context.view);
            if (context.bone2 != null && context.map == null) renderAxes(context.bone2, context.local2, TransformSpace.LOCAL, context.map, form, entity, transition, stack, context.view);
            if (context.replayGizmo)
            {
                ReplayGizmoRenderer.render(stack, context.map, context.view);
            }
        }

        stack.pop();

        if (!relative && context.map == null && opacity > 0F && context.shadowRadius > 0F)
        {
            stack.push();
            stack.translate(position.x - cx, position.y - cy, position.z - cz);

            ModelBlockEntityRenderer.renderShadow(context.consumers, stack, transition, position.x, position.y, position.z, 0F, 0F, 0F, context.shadowRadius, opacity);

            stack.pop();
        }

        if (!relative && !context.nameTag.isEmpty() && context.map == null)
        {
            stack.push();
            stack.translate(position.x - cx, position.y - cy, position.z - cz);

            renderNameTag(entity, Text.literal(StringUtils.processColoredText(context.nameTag)), stack, context.consumers, light);

            stack.pop();
        }

        RenderSystem.enableDepthTest();
    }

    private static void renderAxes(String bone, boolean local, TransformSpace space, StencilMap stencilMap, Form form, IEntity entity, float transition, MatrixStack stack, Matrix4f cameraView)
    {
        PerLimbService.PoseBonePath poseBone = PerLimbService.parsePoseBonePath(bone);
        String mapKey = poseBone == null ? bone : poseBone.formPath().isEmpty() ? poseBone.bone() : poseBone.formPath() + "/" + poseBone.bone();
        Form root = FormUtils.getRoot(form);
        MatrixCache map = FormUtilsClient.getRenderer(root).collectMatrices(entity, transition);
        MatrixCacheEntry entry = map.get(mapKey);
        Matrix4f matrix = entry == null ? null : MobBoneFrame.gizmo(root, mapKey, local ? entry.matrix() : entry.origin());

        if (matrix != null)
        {
            stack.push();

            if (stencilMap == null)
            {
                /* Vanilla keeps the camera view outside this stack; Iris may already bake it.
                 * Safe compose avoids double-MV (halves keep-screen-size distance). */
                Gizmo.bakeModelViewForCapture(stack.peek().getPositionMatrix());
            }

            MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));

            Gizmo.INSTANCE.reorientForSpace(stack, space, cameraView, new Matrix3f());

            if (stencilMap == null)
            {
                Gizmo.INSTANCE.captureVisual(stack);
            }
            else
            {
                Gizmo.INSTANCE.renderStencil(stack, stencilMap);
            }

            RenderSystem.enableDepthTest();
            stack.pop();
        }
    }

    public static Pair<Matrix4f, Float> getTotalMatrix(IntObjectMap<IEntity> entities, Anchor value, Matrix4f defaultMatrix, double cx, double cy, double cz, float transition, int i)
    {
        AnchorResolver.Result result = AnchorResolver.resolve(new FilmAnchorResolver(entities, cx, cy, cz, transition), value, defaultMatrix);
        Matrix4f matrix = result.shadow() == 1F && result.matrix().equals(defaultMatrix) ? null : result.matrix();
        return new Pair<>(matrix, result.shadow());
    }

    public static Matrix4f getEntityMatrix(IntObjectMap<IEntity> entities, double cameraX, double cameraY, double cameraZ, Anchor anchor, Matrix4f defaultMatrix, float transition, int i)
    {
        Anchor endpoint = anchor.copy();
        return AnchorResolver.resolve(new FilmAnchorResolver(entities, cameraX, cameraY, cameraZ, transition), endpoint, defaultMatrix).matrix();
    }

    public static Matrix4f getMatrixForRenderWithRotation(IEntity entity, double cameraX, double cameraY, double cameraZ, float tickDelta)
    {
        double x = Lerps.lerp(entity.getPrevX(), entity.getX(), tickDelta) - cameraX;
        double y = Lerps.lerp(entity.getPrevY(), entity.getY(), tickDelta) - cameraY;
        double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), tickDelta) - cameraZ;

        Matrix4f matrix = new Matrix4f();

        float bodyYaw = Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), tickDelta);

        matrix.translate((float) x, (float) y, (float) z);
        matrix.rotateY(MathUtils.toRad(-bodyYaw));

        return matrix;
    }

    private static void renderNameTag(IEntity entity, Text text, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light)
    {
        boolean sneaking = !entity.isSneaking();
        float hitboxH = (float) entity.getPickingHitbox().h + 0.5F;

        matrices.push();
        matrices.translate(0F, hitboxH, 0F);
        matrices.multiply(MinecraftClient.getInstance().getEntityRenderDispatcher().getRotation());
        matrices.scale(0.025F, -0.025F, 0.025F);

        Matrix4f matrix4f = matrices.peek().getPositionMatrix();
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        float opacity = MinecraftClient.getInstance().options.getTextBackgroundOpacity(0.25F);
        int background = (int) (opacity * 255F) << 24;
        float h = (float) (-textRenderer.getWidth(text) / 2);

        RenderSystem.disableCull();

        textRenderer.draw(text, h, 0, 0x20ffffff, false, matrix4f, consumers, sneaking ? TextRenderer.TextLayerType.SEE_THROUGH : TextRenderer.TextLayerType.NORMAL, background, light);

        if (sneaking)
        {
            textRenderer.draw(text, h, 0, -1, false, matrix4f, consumers, TextRenderer.TextLayerType.NORMAL, 0, light);
        }

        consumers.draw();

        RenderSystem.enableCull();

        matrices.pop();
    }

    /* Film controller */

    public BaseFilmController(Film film)
    {
        this.film = film;
    }

    public IntObjectMap<IEntity> getEntities()
    {
        return this.entities;
    }

    public void togglePause()
    {
        this.paused = !this.paused;
    }

    public void createEntities()
    {
        this.entities.clear();
        this.lastMotionFxTicks.clear();
        this.lastItemUseTicks.clear();
        this.stepDistances.clear();

        if (this.film == null)
        {
            return;
        }

        int i = 0;

        for (Replay replay : this.film.replays.getList())
        {
            if (replay.enabled.get())
            {
                World world = MinecraftClient.getInstance().world;
                IEntity entity = new StubEntity(world);

                entity.setForm(FormUtils.copy(replay.form.get()));

                if (entity.getForm() != null)
                {
                    entity.getForm().attachFilmVariables(() -> this.film.globalVariables);
                }

                replay.keyframes.apply(0, entity);
                entity.setPrevX(entity.getX());
                entity.setPrevY(entity.getY());
                entity.setPrevZ(entity.getZ());

                entity.setPrevYaw(entity.getYaw());
                entity.setPrevHeadYaw(entity.getHeadYaw());
                entity.setPrevPitch(entity.getPitch());
                entity.setPrevBodyYaw(entity.getBodyYaw());

                this.entities.put(i, entity);
            }

            i += 1;
        }

        FilmEvents.CREATED.invoker().onFilmCreated(this);
    }

    public abstract Map<String, Integer> getActors();

    public abstract int getTick();

    public boolean hasFinished()
    {
        return false;
    }

    public void update()
    {
        this.updateEntities(this.getTick());
    }

    protected void updateEntities(int ticks)
    {
        FilmEvents.TICK_BEFORE.invoker().onFilmTick(this, ticks);

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            List<Replay> replays = this.film.replays.getList();
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.UPDATE))
            {
                continue;
            }

            if (replay != null)
            {
                int localTick = replay.getTick(ticks);

                this.feedRealMotion(replay, localTick, entity);
                this.updateEntityAndForm(entity, localTick);
                this.applyReplay(replay, localTick, entity);

                Map<String, Integer> actors = this.getActors();

                if (actors != null)
                {
                    Integer entityId = actors.get(replay.getId());

                    if (entityId != null)
                    {
                        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                        if (anEntity instanceof ActorEntity actor && actor.isAlive())
                        {
                            /* Force synchronize entity angles (incl. Replay Shake overlays). */
                            float syncTick = localTick;

                            actor.setYaw(FilmModifierPlayback.overlayEntityChannel(
                                "yaw", replay.keyframes.yaw.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setHeadYaw(FilmModifierPlayback.overlayEntityChannel(
                                "headYaw", replay.keyframes.headYaw.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setBodyYaw(FilmModifierPlayback.overlayEntityChannel(
                                "bodyYaw", replay.keyframes.bodyYaw.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setPitch(FilmModifierPlayback.overlayEntityChannel(
                                "pitch", replay.keyframes.pitch.interpolate(syncTick).floatValue(), replay, syncTick
                            ));
                            actor.setSneaking(replay.keyframes.sneaking.interpolate(localTick) > 0);
                            actor.setSprinting(replay.keyframes.sprinting.interpolate(localTick) > 0);

                            /* The film draws the dust from the keyframes, so the body must not spray its own */
                            actor.setSuppressSprintParticles(true);
                            ActorAnimationAdapter.applyReplay(localTick, replay.keyframes, actor);
                            replay.applyClientActions(localTick, actor.getEntity(), this.film);
                        }
                        else if (anEntity instanceof PlayerEntity player)
                        {
                            double x = replay.keyframes.x.interpolate(localTick);
                            double y = replay.keyframes.y.interpolate(localTick);
                            double z = replay.keyframes.z.interpolate(localTick);
                            double prevX = replay.keyframes.x.interpolate(localTick - 1);
                            double prevY = replay.keyframes.y.interpolate(localTick - 1);
                            double prevZ = replay.keyframes.z.interpolate(localTick - 1);

                            player.setVelocity(x - prevX, y - prevY, z - prevZ);
                        }
                    }
                }

                if (!this.isFirstPersonReplay(replay) && this.shouldEmitReplayMotionFx(entity))
                {
                    this.emitStubMotionFx(replay, localTick);
                }

                if (this.shouldEmitReplayMotionFx(entity))
                {
                    this.emitItemUseParticles(replay, localTick, entity);
                }
            }
        }

        FilmEvents.TICK_AFTER.invoker().onFilmTick(this, ticks);
    }

    /**
     * Whether the replay is the first person one of this playback: the bound player moves
     * itself then. Only a playback by command has one; the film editor ignores the option.
     */
    protected boolean isFirstPersonReplay(Replay replay)
    {
        return replay.fp.get();
    }

    /**
     * Whether keyframe sprint dust and step sounds may be emitted for this replay
     * entity. The film editor turns it off for the entity under actor control.
     */
    protected boolean shouldEmitReplayMotionFx(IEntity entity)
    {
        return true;
    }

    /**
     * The vanilla hurt camera and overlay read the local player's hurt time, and first
     * person hides the replay body, so the keyframed damage goes onto the bound player.
     * A live hit is kept only when the actor damage settings allow it.
     */
    private void syncFirstPersonHurt(ClientPlayerEntity player, IEntity entity)
    {
        int hurt = entity.getHurtTimer();

        player.hurtTime = BBSSettings.replayActorDamageFlash.get() || BBSSettings.replayActorDamageAnimation.get() ? Math.max(player.hurtTime, hurt) : hurt;

        if (player.hurtTime > 0 && player.maxHurtTime < player.hurtTime)
        {
            player.maxHurtTime = Math.max(10, player.hurtTime);
        }
    }

    /**
     * Crumbs and splashes while a replay eats or drinks, like the vanilla item particles.
     * The recorded use ticks drive them, once per film tick.
     */
    private void emitItemUseParticles(Replay replay, int ticks, IEntity entity)
    {
        if (PovParticleClip.hasRecorded(replay, ticks, "minecraft:item"))
        {
            return;
        }
        World world = MinecraftClient.getInstance().world;
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (this.paused || world == null || MinecraftClient.getInstance().player == null || !replay.enabled.get() || !state.has(PlayerAnimationState.USING_ITEM) || state.useTicks() < 7)
        {
            return;
        }

        UseAction action = PlayerAnimationAdapter.getUseAction(entity);
        ItemStack stack = entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);

        if (stack.isEmpty() || (action != UseAction.EAT && action != UseAction.DRINK))
        {
            return;
        }

        /* Vanilla spawns the consumption effects every 4 ticks of the remaining use time,
         * from the seventh tick of the use on */
        int remaining = stack.getMaxUseTime(MinecraftClient.getInstance().player) - state.useTicks();

        if (remaining < 0 || remaining % 4 != 0)
        {
            return;
        }

        String id = replay.getId();
        Integer last = this.lastItemUseTicks.get(id);

        if (last != null && last == ticks)
        {
            return;
        }

        this.lastItemUseTicks.put(id, ticks);

        double soundY = entity.getY() + entity.getEyeHeight();

        if (action == UseAction.DRINK)
        {
            world.playSound(entity.getX(), soundY, entity.getZ(), stack.getDrinkSound(), SoundCategory.NEUTRAL, 0.5F, world.random.nextFloat() * 0.1F + 0.9F, false);
        }
        else
        {
            world.playSound(entity.getX(), soundY, entity.getZ(), stack.getEatSound(), SoundCategory.NEUTRAL, 0.5F + 0.5F * world.random.nextInt(2), (world.random.nextFloat() - world.random.nextFloat()) * 0.2F + 1F, false);
        }

        ItemStackParticleEffect effect = new ItemStackParticleEffect(ParticleTypes.ITEM, stack.copy());

        for (int i = 0; i < 5; i++)
        {
            /* Same local offset and velocity as LivingEntity.spawnItemParticles, rotated by the look */
            Vec3d velocity = new Vec3d(((double) world.random.nextFloat() - 0.5D) * 0.1D, world.random.nextDouble() * 0.1D + 0.1D, 0D)
                .rotateX(-MathUtils.toRad(entity.getPitch())).rotateY(-MathUtils.toRad(entity.getYaw()));
            Vec3d position = new Vec3d(((double) world.random.nextFloat() - 0.5D) * 0.3D, (double) (-world.random.nextFloat()) * 0.6D - 0.3D, 0.6D)
                .rotateX(-MathUtils.toRad(entity.getPitch())).rotateY(-MathUtils.toRad(entity.getYaw()))
                .add(entity.getX(), entity.getY() + entity.getEyeHeight(), entity.getZ());

            world.addParticle(effect, position.x, position.y, position.z, velocity.x, velocity.y + 0.05D, velocity.z);
        }
    }

    /**
     * Sprint dust and step sounds for non-actor replays, driven by the keyframes.
     * Evaluated once per film tick, so a parked playhead stays silent.
     */
    private void emitStubMotionFx(Replay replay, int ticks)
    {
        /* Actor replays always get the sprint dust; the setting is for the other replays */
        boolean sprint = replay.actor.get() || BBSSettings.replaySprintParticles.get();
        boolean step = BBSSettings.replayStepSound.get();
        World world = MinecraftClient.getInstance().world;

        if ((!sprint && !step) || this.paused || world == null || !replay.enabled.get())
        {
            return;
        }

        String id = replay.getId();
        Integer last = this.lastMotionFxTicks.get(id);

        if (last != null && last == ticks)
        {
            return;
        }

        this.lastMotionFxTicks.put(id, ticks);

        /* Step distance only accumulates while the film advances one tick at a time */
        boolean consecutive = last != null && last == ticks - 1;

        if (replay.keyframes.grounded.interpolate(ticks) <= 0D)
        {
            this.stepDistances.remove(id);

            return;
        }

        double vX = replay.keyframes.vX.interpolate(ticks);
        double vZ = replay.keyframes.vZ.interpolate(ticks);
        double speed = vX * vX + vZ * vZ;
        double xPos = replay.keyframes.x.interpolate(ticks);
        double yPos = replay.keyframes.y.interpolate(ticks);
        double zPos = replay.keyframes.z.interpolate(ticks);
        BlockPos pos = BlockPos.ofFloored(xPos, yPos - 0.2D, zPos);

        if (world.isAir(pos))
        {
            return;
        }

        if (step)
        {
            /* Same rule as a walking entity: a step every 1 / 0.6 blocks walked on the ground. It uses
             * the distance between the keyframes, so it does not depend on the recorded velocity */
            double moved = Math.hypot(xPos - replay.keyframes.x.interpolate(ticks - 1), zPos - replay.keyframes.z.interpolate(ticks - 1));
            float walked = consecutive && moved <= 8D ? this.stepDistances.getOrDefault(id, 0F) + (float) moved * 0.6F : 0F;

            if (walked >= 1F)
            {
                BlockSoundGroup group = world.getBlockState(pos).getSoundGroup();

                walked -= 1F;
                world.playSound(xPos, yPos, zPos, group.getStepSound(), SoundCategory.PLAYERS, group.getVolume() * 0.15F, group.getPitch(), false);
            }

            this.stepDistances.put(id, walked);
        }

        if (sprint && replay.keyframes.sprinting.interpolate(ticks) > 0D && speed >= 0.001D && !PovParticleClip.hasRecorded(replay, ticks, "minecraft:block"))
        {
            Form form = replay.form.get();
            double width = form != null ? form.hitboxWidth.get() : 0.6D;
            double x = xPos + (world.random.nextDouble() - 0.5D) * width;
            double z = zPos + (world.random.nextDouble() - 0.5D) * width;

            world.addParticle(new BlockStateParticleEffect(ParticleTypes.BLOCK, world.getBlockState(pos)), x, yPos + 0.1D, z, 0D, 0.1D, 0D);
        }
    }

    public void updateEndWorld()
    {
        int ticks = this.getTick();

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            List<Replay> replays = this.film.replays.getList();
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.UPDATE))
            {
                continue;
            }

            if (replay != null)
            {
                int localTick = replay.getTick(ticks);

                Map<String, Integer> actors = this.getActors();

                if (actors != null)
                {
                    Integer entityId = actors.get(replay.getId());

                    if (entityId != null)
                    {
                        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                        if (anEntity instanceof PlayerEntity player)
                        {
                            double x = replay.keyframes.x.interpolate(localTick);
                            double y = replay.keyframes.y.interpolate(localTick);
                            double z = replay.keyframes.z.interpolate(localTick);
                            boolean sneaking = replay.keyframes.sneaking.interpolate(localTick) > 0;

                            Vec3d pos = player.getPos();

                            player.move(MovementType.SELF, new Vec3d(x - pos.x, y - pos.y, z - pos.z));
                            player.setPosition(x, y, z);

                            player.setSneaking(sneaking);
                            player.setOnGround(replay.keyframes.grounded.interpolate(localTick) > 0);

                            if (player instanceof ClientPlayerEntityAccessor accessor)
                            {
                                accessor.bbs$setIsSneakingPose(sneaking);
                            }

                            if (player instanceof ClientPlayerEntity playerEntity)
                            {
                                playerEntity.input.sneaking = sneaking;
                            }

                            player.fallDistance = replay.keyframes.fall.interpolate(localTick).floatValue();

                            if (replay.fp.get() && player instanceof ClientPlayerEntity local)
                            {
                                ItemUseRenderState.syncLocalPlayer(local, entity);
                                this.syncFirstPersonHurt(local, entity);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * The update of the entity measures the swing of the limbs from the distance it moved. A Step on the movement makes that distance
     * a jump on one tick and nothing on the others, so the swing would not be the one of the real movement and the snapshot the Step
     * holds (and the Trail bakes) would have another amplitude and phase. The update is given the real distance instead; the stepped
     * position is applied right after it.
     */
    protected void feedRealMotion(Replay replay, int tick, IEntity entity)
    {
        if (!ModifiersFeatures.isEnabled() || !this.replayDrivesEntity(entity) || entity.getForm() == null)
        {
            return;
        }

        ReplayKeyframes.ChannelTime movement = FilmModifierPlayback.movementTime(replay, entity.getForm());

        if (!movement.steps("x", tick) && !movement.steps("z", tick))
        {
            return;
        }

        entity.setPosition(replay.keyframes.x.interpolate(tick - 1), entity.getY(), replay.keyframes.z.interpolate(tick - 1));
        entity.setPrevX(replay.keyframes.x.interpolate(tick - 2));
        entity.setPrevZ(replay.keyframes.z.interpolate(tick - 2));
    }

    protected void updateEntityAndForm(IEntity entity, int tick)
    {
        entity.update();

        if (entity.getForm() != null)
        {
            entity.getForm().update(entity);
        }
    }

    protected void applyReplay(Replay replay, int ticks, IEntity entity)
    {
        /* A Step Interpolation steps the movement of the entity only when the film is what moves it */
        replay.keyframes.apply(ticks, entity, null, this.replayDrivesEntity(entity) ? FilmModifierPlayback.movementTime(replay, entity.getForm()) : ReplayKeyframes.ChannelTime.NONE);
        FilmModifierPlayback.applyEntityChannels(entity, replay, ticks);
        replay.applyClientActions(ticks, entity, this.film);
    }

    public void startRenderFrame(float transition)
    {
        Map<String, Integer> actors = this.getActors();

        /* 4k-a: clear-all-then-rearm so skipped/paused replays leave no stale
         * FILM_REPLAY frame (including nested body-part forms). */
        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = this.film.replays.getList().get(i);

            FilmModifierPlayback.clearTree(entity.getForm());
            this.clearActorOrMorphPlayback(actors, replay);
        }

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = this.film.replays.getList().get(i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.PROPERTIES))
            {
                continue;
            }

            float delta = this.getTransition(entity, transition);
            int tick = replay.getTick(this.getTick());

            /* Apply property */
            Form form1 = entity.getForm();
            float propertyTick = tick + delta;

            FilmModifierPlayback.applyProperties(replay, form1, propertyTick);
            FilmModifierPlayback.apply(form1, replay, propertyTick);

            /* Replay entity-channel Shake at the same fractional tick as Form/Limb, and only for the tracks it is bound to: writing the
             * transform of every entity here froze its walking animation and overwrote the actor the player controls. */
            Set<String> tracks = this.replayDrivesEntity(entity) ? FilmModifierPlayback.entityTransformTracks(replay) : Set.of();

            FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, propertyTick, tracks);

            if (actors != null)
            {
                Integer entityId = actors.get(replay.getId());

                if (entityId != null)
                {
                    Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                    if (anEntity instanceof ActorEntity actor && actor.isAlive())
                    {
                        Form form = actor.getForm();

                        FilmModifierPlayback.applyProperties(replay, form, propertyTick);
                        FilmModifierPlayback.apply(form, replay, propertyTick);

                        if (this.replayDrivesEntity(entity) && FilmModifierPlayback.touchesAngles(tracks))
                        {
                            this.syncActorAngles(actor, replay, propertyTick);
                        }
                    }
                    else if (anEntity instanceof PlayerEntity player)
                    {
                        Morph morph = Morph.getMorph(player);

                        if (morph != null)
                        {
                            Form form = morph.getForm();

                            FilmModifierPlayback.applyProperties(replay, form, propertyTick);
                            FilmModifierPlayback.apply(form, replay, propertyTick);
                        }

                        this.syncPlayerAngles(player, replay, propertyTick);
                    }
                }
            }
        }
    }

    /**
     * Render-path angle sync: sample once at fractional {@code tick}
     * ({@code floor + partial}) and pin prev=current so the entity render lerp
     * does not blend a second partial-tick (Replay Shake choppiness).
     */
    private void syncActorAngles(ActorEntity actor, Replay replay, float tick)
    {
        float yaw = FilmModifierPlayback.overlayEntityChannel(
            "yaw", replay.keyframes.yaw.interpolate(tick).floatValue(), replay, tick
        );
        float pitch = FilmModifierPlayback.overlayEntityChannel(
            "pitch", replay.keyframes.pitch.interpolate(tick).floatValue(), replay, tick
        );
        float headYaw = FilmModifierPlayback.overlayEntityChannel(
            "headYaw", replay.keyframes.headYaw.interpolate(tick).floatValue(), replay, tick
        );
        float bodyYaw = FilmModifierPlayback.overlayEntityChannel(
            "bodyYaw", replay.keyframes.bodyYaw.interpolate(tick).floatValue(), replay, tick
        );

        actor.setYaw(yaw);
        actor.setPitch(pitch);
        actor.setHeadYaw(headYaw);
        actor.setBodyYaw(bodyYaw);
        actor.prevYaw = yaw;
        actor.prevPitch = pitch;
        actor.prevHeadYaw = headYaw;
        actor.prevBodyYaw = bodyYaw;
    }

    private void syncPlayerAngles(PlayerEntity player, Replay replay, float tick)
    {
        float yawHead = FilmModifierPlayback.overlayEntityChannel(
            "headYaw", replay.keyframes.headYaw.interpolate(tick).floatValue(), replay, tick
        );
        float yawBody = FilmModifierPlayback.overlayEntityChannel(
            "bodyYaw", replay.keyframes.bodyYaw.interpolate(tick).floatValue(), replay, tick
        );
        float pitch = FilmModifierPlayback.overlayEntityChannel(
            "pitch", replay.keyframes.pitch.interpolate(tick).floatValue(), replay, tick
        );

        player.setYaw(yawHead);
        player.setHeadYaw(yawHead);
        player.setPitch(pitch);
        player.setBodyYaw(yawBody);
        player.prevYaw = yawHead;
        player.prevHeadYaw = yawHead;
        player.prevPitch = pitch;
        player.prevBodyYaw = yawBody;
    }

    private void clearActorOrMorphPlayback(Map<String, Integer> actors, Replay replay)
    {
        if (actors == null || replay == null)
        {
            return;
        }

        Integer entityId = actors.get(replay.getId());

        if (entityId == null || MinecraftClient.getInstance().world == null)
        {
            return;
        }

        Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

        if (anEntity instanceof ActorEntity actor && actor.isAlive())
        {
            FilmModifierPlayback.clearTree(actor.getForm());
        }
        else if (anEntity instanceof PlayerEntity player)
        {
            Morph morph = Morph.getMorph(player);

            if (morph != null)
            {
                FilmModifierPlayback.clearTree(morph.getForm());
            }
        }
    }

    public float getTransition(IEntity entity, float transition)
    {
        return this.paused ? 0F : transition;
    }

    public ActorReplayPresentation.Sample getActorSample(ActorEntity actor, float transition)
    {
        /* Home keeps an editor controller without a loaded film. World actors still render there. */
        if (this.film == null)
        {
            return null;
        }

        Map<String, Integer> actors = this.getActors();

        if (actors == null)
        {
            return null;
        }

        List<Replay> replays = this.film.replays.getList();

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);
            Integer id = actors.get(replay.getId());
            IEntity entity = this.entities.get(i);

            if (id != null && id == actor.getId() && replay.enabled.get() && entity != null
                && this.canUpdate(i, replay, entity, UpdateMode.RENDER))
            {
                return new ActorReplayPresentation.Sample(replay, entity, this.entities, this.getTransition(entity, transition), replay.getTick(this.getTick()));
            }
        }

        return null;
    }

    /** Whether the keyframes of the replay (and the modifiers over them) decide the transform of the entity, or the player does. */
    protected boolean replayDrivesEntity(IEntity entity)
    {
        return true;
    }

    public boolean canUpdate(int i, Replay replay, IEntity entity, UpdateMode updateMode)
    {
        if (this.paused && (updateMode == UpdateMode.UPDATE))
        {
            return false;
        }

        return i != this.exception && replay != null && replay.enabled.get();
    }

    public void render(WorldRenderContext context)
    {
        RenderSystem.enableDepthTest();
        Gizmo.INSTANCE.forgetPlacement();

        for (Map.Entry<Integer, IEntity> entry : this.entities.entrySet())
        {
            int i = entry.getKey();
            IEntity entity = entry.getValue();
            Replay replay = this.film.replays.getList().get(i);

            if (!this.canUpdate(i, replay, entity, UpdateMode.RENDER))
            {
                continue;
            }

            this.renderEntity(context, replay, entity);
        }

        FilmEvents.RENDER_AFTER.invoker().onFilmRender(this, context);
    }

    protected void renderEntity(WorldRenderContext context, Replay replay, IEntity entity)
    {
        PovPlaybackFrame pov = PovPlaybackFrame.current(context.tickCounter().getTickDelta(false));

        if (pov != null && pov.film() == this.film && pov.hides(replay)
            && !BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (!replay.actor.get())
        {
            FilmControllerContext filmContext = getFilmControllerContext(context, replay, entity);

            filmContext.transition = getTransition(entity, context.tickCounter().getTickDelta(false));

            renderEntity(filmContext);
        }
    }

    protected FilmControllerContext getFilmControllerContext(WorldRenderContext context, Replay replay, IEntity entity)
    {
        return FilmControllerContext.instance
            .setup(this.entities, entity, replay, context)
            .animationTick(replay.getTick(this.getTick()))
            .shadow(replay.shadow.get(), replay.shadowSize.get())
            .nameTag(replay.nameTag.get())
            .relative(replay.isCameraRelative());
    }

    public void shutdown()
    {
        this.povParticles.clear();
        FilmEvents.SHUTDOWN.invoker().onFilmShutdown(this);
    }

    public void renderPovParticles(LightmapTextureManager lightmap, Camera camera, float transition)
    {
        this.povParticles.render(this, lightmap, camera, transition);
    }

    public static enum UpdateMode
    {
        UPDATE, RENDER, PROPERTIES;
    }
}
