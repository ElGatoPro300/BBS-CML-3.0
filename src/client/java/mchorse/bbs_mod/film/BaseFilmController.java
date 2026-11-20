package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.ItemUseRenderState;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.client.renderer.TextHelper;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.entity.ActorAnimationAdapter;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.pov.PovParticlePlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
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
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.mixin.client.ClientPlayerEntityAccessor;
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
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        IntObjectMap<IEntity> entities = context.entities;
        IEntity entity = context.entity;
        Camera camera = context.camera;
        PoseStack stack = context.stack;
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

        double cx = camera.position().x;
        double cy = camera.position().y;
        double cz = camera.position().z;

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

        BlockPos pos = BlockPos.containing(position.x, position.y + 0.5D, position.z);
        int sky = entity.getWorld().getBrightness(LightLayer.SKY, pos);
        int torch = entity.getWorld().getBrightness(LightLayer.BLOCK, pos);
        int light = LightTexture.pack(torch, sky);
        int overlay = OverlayTexture.pack(OverlayTexture.u(0F), OverlayTexture.v(context.hurtOverlay && entity.getHurtTimer() > 0));

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, transition)
            .camera(camera)
            .animationTick(context.animationTick)
            .stencilMap(context.map)
            .color(context.color);

        stack.pushPose();

        if (relative)
        {
            stack.last().pose().rotate(context.camera.rotation());
            stack.last().normal().rotate(context.camera.rotation());
        }

        MatrixStackUtils.multiply(stack, target);
        boolean actorPresentation = context.replayGizmo && context.replay.actor.get() && context.map == null;

        if (!actorPresentation)
        {
            FormUtilsClient.render(form, formContext);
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

        stack.popPose();

        /* Bound actors own both their form and shadow through ActorReplayPresentation. */
        if (!actorPresentation && !relative && context.map == null && opacity > 0F && context.shadowRadius > 0F)
        {
            stack.pushPose();
            stack.translate(position.x - cx, position.y - cy, position.z - cz);

            ModelBlockEntityRenderer.renderShadow(context.consumers, stack, transition, position.x, position.y, position.z, 0F, 0F, 0F, context.shadowRadius, opacity);

            stack.popPose();
        }

        if (!relative && !context.nameTag.isEmpty() && context.map == null && !BBSRendering.isIrisShadowPass())
        {
            stack.pushPose();
            stack.translate(position.x - cx, position.y - cy, position.z - cz);

            renderNameTag(entity, Component.literal(StringUtils.processColoredText(context.nameTag)), stack, context.consumers, light);

            stack.popPose();
        }

        GlStateManager._enableDepthTest();
    }

    private static void renderAxes(String bone, boolean local, TransformSpace space, StencilMap stencilMap, Form form, IEntity entity, float transition, PoseStack stack, Matrix4f cameraView)
    {
        PerLimbService.PoseBonePath poseBone = PerLimbService.parsePoseBonePath(bone);
        String mapKey = poseBone == null ? bone : poseBone.formPath().isEmpty() ? poseBone.bone() : poseBone.formPath() + "/" + poseBone.bone();
        Form root = FormUtils.getRoot(form);
        MatrixCache map = FormUtilsClient.getRenderer(root).collectMatrices(entity, transition);
        MatrixCacheEntry entry = map.get(mapKey);
        Matrix4f matrix = entry == null ? null : (local ? entry.matrix() : entry.origin());

        if (matrix != null)
        {
            stack.pushPose();

            if (stencilMap == null)
            {
                /* Vanilla keeps the camera view outside this stack; Iris may already bake it.
                 * Safe compose avoids double-MV (halves keep-screen-size distance). */
                Gizmo.bakeModelViewForCapture(stack.last().pose());
            }

            MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));

            Gizmo.INSTANCE.reorientForSpace(stack, space, cameraView, Matrices.EMPTY_3F);

            if (stencilMap == null)
            {
                Gizmo.INSTANCE.captureVisual(stack);
            }
            else
            {
                Gizmo.INSTANCE.renderStencil(stack, stencilMap);
            }

            GlStateManager._enableDepthTest();
            stack.popPose();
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

    private static void renderNameTag(IEntity entity, Component text, PoseStack matrices, MultiBufferSource vertexConsumers, int light)
    {
        boolean sneaking = !entity.isSneaking();
        float hitboxH = (float) entity.getPickingHitbox().h + 0.5F;

        matrices.pushPose();
        matrices.translate(0F, hitboxH, 0F);
        matrices.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        matrices.scale(0.025F, -0.025F, 0.025F);

        Matrix4f matrix4f = matrices.last().pose();
        Font textRenderer = Minecraft.getInstance().font;
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        float opacity = Minecraft.getInstance().options.getBackgroundOpacity(0.25F);
        int background = (int) (opacity * 255F) << 24;
        float h = (float) (-textRenderer.width(text) / 2);

        GlStateManager._disableCull();

        TextHelper.drawInBatch(textRenderer, text, h, 0, 0x20ffffff, false, matrix4f, consumers, sneaking ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, background, light);

        if (sneaking)
        {
            TextHelper.drawInBatch(textRenderer, text, h, 0, -1, false, matrix4f, consumers, Font.DisplayMode.NORMAL, 0, light);
        }

        consumers.endBatch();

        GlStateManager._enableCull();

        matrices.popPose();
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
                ClientLevel world = Minecraft.getInstance().level;
                IEntity entity = new StubEntity(world);

                entity.setForm(FormUtils.copy(replay.form.get()));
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

                this.updateEntityAndForm(entity, localTick);
                this.applyReplay(replay, localTick, entity);

                Map<String, Integer> actors = this.getActors();

                if (actors != null)
                {
                    Integer entityId = actors.get(replay.getId());

                    if (entityId != null)
                    {
                        Entity anEntity = Minecraft.getInstance().level.getEntity(entityId);

                        if (anEntity instanceof ActorEntity actor && actor.isAlive())
                        {
                            /* Force synchronize entity angles */
                            actor.setYRot(replay.keyframes.yaw.interpolate(localTick).floatValue());
                            actor.setYHeadRot(replay.keyframes.headYaw.interpolate(localTick).floatValue());
                            actor.setYBodyRot(replay.keyframes.bodyYaw.interpolate(localTick).floatValue());
                            actor.setXRot(replay.keyframes.pitch.interpolate(localTick).floatValue());
                            actor.setShiftKeyDown(replay.keyframes.sneaking.interpolate(localTick) > 0);
                            actor.setSprinting(replay.keyframes.sprinting.interpolate(localTick) > 0);

                            /* The film draws the dust from the keyframes, so the body must not spray its own */
                            actor.setSuppressSprintParticles(true);
                            ActorAnimationAdapter.applyReplay(localTick, replay.keyframes, actor);
                            replay.applyClientActions(localTick, actor.getWrappingEntity(), this.film);
                        }
                        else if (anEntity instanceof Player player)
                        {
                            double x = replay.keyframes.x.interpolate(localTick);
                            double y = replay.keyframes.y.interpolate(localTick);
                            double z = replay.keyframes.z.interpolate(localTick);
                            double prevX = replay.keyframes.x.interpolate(localTick - 1);
                            double prevY = replay.keyframes.y.interpolate(localTick - 1);
                            double prevZ = replay.keyframes.z.interpolate(localTick - 1);

                            player.setDeltaMovement(x - prevX, y - prevY, z - prevZ);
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
    private void syncFirstPersonHurt(LocalPlayer player, IEntity entity)
    {
        int hurt = entity.getHurtTimer();

        player.hurtTime = BBSSettings.replayActorDamageFlash.get() || BBSSettings.replayActorDamageAnimation.get() ? Math.max(player.hurtTime, hurt) : hurt;

        if (player.hurtTime > 0 && player.hurtDuration < player.hurtTime)
        {
            player.hurtDuration = Math.max(10, player.hurtTime);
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
        ClientLevel world = Minecraft.getInstance().level;
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (this.paused || world == null || Minecraft.getInstance().player == null || !replay.enabled.get() || !state.has(PlayerAnimationState.USING_ITEM) || state.useTicks() < 7)
        {
            return;
        }

        ItemUseAnimation action = PlayerAnimationAdapter.getUseAction(entity);
        ItemStack stack = entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);

        if (stack.isEmpty() || (action != ItemUseAnimation.EAT && action != ItemUseAnimation.DRINK))
        {
            return;
        }

        /* Vanilla spawns the consumption effects every 4 ticks of the remaining use time,
         * from the seventh tick of the use on */
        int remaining = stack.getUseDuration(Minecraft.getInstance().player) - state.useTicks();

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

        Consumable consumable = stack.get(DataComponents.CONSUMABLE);

        if (consumable == null)
        {
            return;
        }

        double soundY = entity.getY() + entity.getEyeHeight();

        if (action == ItemUseAnimation.DRINK)
        {
            world.playLocalSound(entity.getX(), soundY, entity.getZ(), consumable.sound().value(), SoundSource.NEUTRAL, 0.5F, world.getRandom().nextFloat() * 0.1F + 0.9F, false);
        }
        else
        {
            world.playLocalSound(entity.getX(), soundY, entity.getZ(), consumable.sound().value(), SoundSource.NEUTRAL, 0.5F + 0.5F * world.getRandom().nextInt(2), (world.getRandom().nextFloat() - world.getRandom().nextFloat()) * 0.2F + 1F, false);
        }

        ItemParticleOption effect = new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(stack));

        for (int i = 0; i < 5; i++)
        {
            /* Same local offset and velocity as LivingEntity.spawnItemParticles, rotated by the look */
            Vec3 velocity = new Vec3(((double) world.getRandom().nextFloat() - 0.5D) * 0.1D, world.getRandom().nextDouble() * 0.1D + 0.1D, 0D)
                .xRot(-MathUtils.toRad(entity.getPitch())).yRot(-MathUtils.toRad(entity.getYaw()));
            Vec3 position = new Vec3(((double) world.getRandom().nextFloat() - 0.5D) * 0.3D, (double) (-world.getRandom().nextFloat()) * 0.6D - 0.3D, 0.6D)
                .xRot(-MathUtils.toRad(entity.getPitch())).yRot(-MathUtils.toRad(entity.getYaw()))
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
        ClientLevel world = Minecraft.getInstance().level;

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
        BlockPos pos = BlockPos.containing(xPos, yPos - 0.2D, zPos);

        if (world.isEmptyBlock(pos))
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
                SoundType group = world.getBlockState(pos).getSoundType();

                walked -= 1F;
                world.playLocalSound(xPos, yPos, zPos, group.getStepSound(), SoundSource.PLAYERS, group.getVolume() * 0.15F, group.getPitch(), false);
            }

            this.stepDistances.put(id, walked);
        }

        if (sprint && replay.keyframes.sprinting.interpolate(ticks) > 0D && speed >= 0.001D && !PovParticleClip.hasRecorded(replay, ticks, "minecraft:block"))
        {
            Form form = replay.form.get();
            double width = form != null ? form.hitboxWidth.get() : 0.6D;
            double x = xPos + (world.getRandom().nextDouble() - 0.5D) * width;
            double z = zPos + (world.getRandom().nextDouble() - 0.5D) * width;

            world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, world.getBlockState(pos)), x, yPos + 0.1D, z, 0D, 0.1D, 0D);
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
                        Entity anEntity = Minecraft.getInstance().level.getEntity(entityId);

                        if (anEntity instanceof Player player)
                        {
                            double x = replay.keyframes.x.interpolate(localTick);
                            double y = replay.keyframes.y.interpolate(localTick);
                            double z = replay.keyframes.z.interpolate(localTick);
                            boolean sneaking = replay.keyframes.sneaking.interpolate(localTick) > 0;

                            Vec3 pos = player.position();

                            player.move(MoverType.SELF, new Vec3(x - pos.x, y - pos.y, z - pos.z));
                            player.setPos(x, y, z);

                            player.setShiftKeyDown(sneaking);
                            player.setOnGround(replay.keyframes.grounded.interpolate(localTick) > 0);

                            if (player instanceof ClientPlayerEntityAccessor accessor)
                            {
                                accessor.bbs$setIsSneakingPose(sneaking);
                            }

                            if (player instanceof LocalPlayer playerEntity && playerEntity.input != null)
                            {
                                Input current = playerEntity.input.keyPresses != null ? playerEntity.input.keyPresses : Input.EMPTY;
                                playerEntity.input.keyPresses = new Input(current.forward(), current.backward(), current.left(), current.right(), current.jump(), sneaking, current.sprint());
                            }

                            player.fallDistance = replay.keyframes.fall.interpolate(localTick).floatValue();

                            if (replay.fp.get() && player instanceof LocalPlayer local)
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
        replay.keyframes.apply(ticks, entity);
        replay.applyClientActions(ticks, entity, this.film);
    }

    public void startRenderFrame(float transition)
    {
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
            replay.properties.applyProperties(form1, tick + delta);

            Map<String, Integer> actors = this.getActors();

            if (actors != null)
            {
                Integer entityId = actors.get(replay.getId());

                if (entityId != null)
                {
                    Entity anEntity = Minecraft.getInstance().level.getEntity(entityId);

                    if (anEntity instanceof ActorEntity actor && actor.isAlive())
                    {
                        Form form = actor.getForm();
                        replay.properties.applyProperties(form, tick + delta);
                    }
                    else if (anEntity instanceof Player player)
                    {
                        Morph morph = Morph.getMorph(player);

                        if (morph != null)
                        {
                            Form form = morph.getForm();
                            replay.properties.applyProperties(form, tick + delta);
                        }

                        float yawHead = replay.keyframes.headYaw.interpolate(tick + delta).floatValue();
                        float yawBody = replay.keyframes.bodyYaw.interpolate(tick + delta).floatValue();
                        float pitch = replay.keyframes.pitch.interpolate(tick + delta).floatValue();

                        player.setYRot(yawHead);
                        player.setYHeadRot(yawHead);
                        player.setXRot(pitch);
                        player.setYBodyRot(yawBody);
                        player.yRotO = yawHead;
                        player.yHeadRotO = yawHead;
                        player.xRotO = pitch;
                        player.yBodyRotO = yawBody;
                    }
                }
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
                return new ActorReplayPresentation.Sample(replay, entity, this.entities, this.getTransition(entity, transition));
            }
        }

        return null;
    }

    public boolean canUpdate(int i, Replay replay, IEntity entity, UpdateMode updateMode)
    {
        if (this.paused && (updateMode == UpdateMode.UPDATE))
        {
            return false;
        }

        return i != this.exception && replay != null && replay.enabled.get();
    }

    public void render(LevelRenderContext context)
    {
        GlStateManager._enableDepthTest();
        Gizmo.INSTANCE.forgetPlacement();

        this.renderShadowCasters(context);
        FilmEvents.RENDER_AFTER.invoker().onFilmRender(this, context);
    }

    public void renderShadowCasters(LevelRenderContext context)
    {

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

    }

    protected void renderEntity(LevelRenderContext context, Replay replay, IEntity entity)
    {
        PovPlaybackFrame pov = PovPlaybackFrame.current(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

        if (pov != null && pov.film() == this.film && pov.hides(replay)
            && !BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (!replay.actor.get())
        {
            FilmControllerContext filmContext = getFilmControllerContext(context, replay, entity);

            filmContext.transition = getTransition(entity, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

            renderEntity(filmContext);
        }
    }

    protected FilmControllerContext getFilmControllerContext(LevelRenderContext context, Replay replay, IEntity entity)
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

    public void renderPovParticles(Lightmap lightmap, Camera camera, float transition)
    {
        this.povParticles.render(this, lightmap, camera, transition);
    }

    public static enum UpdateMode
    {
        UPDATE, RENDER, PROPERTIES;
    }
}
