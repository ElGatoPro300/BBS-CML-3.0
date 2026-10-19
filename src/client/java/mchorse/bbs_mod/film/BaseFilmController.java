package mchorse.bbs_mod.film;

import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.entity.ActorAnimationAdapter;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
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
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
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

import java.util.List;
import java.util.Map;
import java.util.Objects;

public abstract class BaseFilmController
{
    public final Film film;

    protected IntObjectMap<IEntity> entities = new IntObjectHashMap<>();

    public boolean paused;
    public int exception = -1;

    /* Rendering helpers */

    public static void renderEntity(FilmControllerContext context)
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
        int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(entity.getHurtTimer() > 0));

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, transition)
            .camera(camera)
            .animationTick(context.animationTick)
            .stencilMap(context.map)
            .color(context.color);

        /* Trail copies go behind the original (oldest first). */
        TrailFilmRenderer.renderCopies(context, form, cx, cy, cz, relative);

        stack.push();

        if (relative)
        {
            stack.peek().getPositionMatrix().rotate(context.camera.getRotation());
            stack.peek().getNormalMatrix().rotate(context.camera.getRotation());
        }

        MatrixStackUtils.multiply(stack, target);
        if (!(context.replayGizmo && context.replay.actor.get() && context.map == null))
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
        Matrix4f matrix = entry == null ? null : (local ? entry.matrix() : entry.origin());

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

            Gizmo.INSTANCE.reorientForSpace(stack, space, cameraView, Matrices.EMPTY_3F);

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
        /* Stupid recursion stop, I don't think anyone would need more than that */
        if (i > 5)
        {
            return new Pair<>(defaultMatrix, 1F);
        }

        boolean same = value.previous == null || Objects.equals(value, value.previous);
        boolean only = value.x <= 0F && value.previous != null;
        Pair<Matrix4f, Float> result = new Pair<>(null, 1F);

        if (same || only)
        {
            Matrix4f matrix = getEntityMatrix(entities, cx, cy, cz, same ? value : value.previous, defaultMatrix, transition, i);

            if (matrix != defaultMatrix)
            {
                result.a = matrix;
                result.b = 0F;
            }
        }
        else
        {
            Matrix4f matrix = getEntityMatrix(entities, cx, cy, cz, value, defaultMatrix, transition, i);
            Matrix4f lastMatrix = getEntityMatrix(entities, cx, cy, cz, value.previous, defaultMatrix, transition, i);

            result.a = value.x >= 1F ? matrix : Matrices.lerp(lastMatrix, matrix, value.x);

            if (value.isFadeOut()) result.b = value.x;
            else if (value.isFadeIn()) result.b = 1F - value.x;
            else result.b = 0F;
        }

        return result;
    }

    public static Matrix4f getEntityMatrix(IntObjectMap<IEntity> entities, double cameraX, double cameraY, double cameraZ, Anchor anchor, Matrix4f defaultMatrix, float transition, int i)
    {
        IEntity entity = entities.get(anchor.replay);

        if (entity != null)
        {
            Matrix4f basic = getMatrixForRenderWithRotation(entity, cameraX, cameraY, cameraZ, transition);

            Form form = entity.getForm();

            if (form != null)
            {
                Pair<Matrix4f, Float> totalMatrix = getTotalMatrix(entities, form.anchor.get(), basic, cameraX, cameraY, cameraZ, transition, i + 1);

                if (totalMatrix.a != null)
                {
                    basic = totalMatrix.a;
                }

                MatrixCache map = FormUtilsClient.getRenderer(form).collectMatrices(entity, transition);
                Matrix4f matrix = map.get(anchor.attachment).matrix();

                if (matrix != null)
                {
                    basic.mul(matrix);

                    if (anchor.scale)
                    {
                        Matrix3f mat = new Matrix3f();
                        Vector3f v = new Vector3f();
                        basic.get3x3(mat);

                        mat.getColumn(0, v); v.normalize(); mat.setColumn(0, v);
                        mat.getColumn(1, v); v.normalize(); mat.setColumn(1, v);
                        mat.getColumn(2, v); v.normalize(); mat.setColumn(2, v);

                        basic.set3x3(mat);
                    }

                    if (anchor.translate)
                    {
                        Vector3f t = new Vector3f();
                        basic.getTranslation(t);
                        basic.set(defaultMatrix);
                        basic.setTranslation(t);
                    }
                }
            }

            return basic;
        }

        return defaultMatrix;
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
            }
        }

        FilmEvents.TICK_AFTER.invoker().onFilmTick(this, ticks);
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

            replay.properties.applyProperties(form1, propertyTick);
            FilmModifierPlayback.apply(form1, replay, propertyTick);
            /* Replay entity-channel Shake at the same fractional tick as Form/Limb. */
            FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, propertyTick);

            if (actors != null)
            {
                Integer entityId = actors.get(replay.getId());

                if (entityId != null)
                {
                    Entity anEntity = MinecraftClient.getInstance().world.getEntityById(entityId);

                    if (anEntity instanceof ActorEntity actor && actor.isAlive())
                    {
                        Form form = actor.getForm();

                        replay.properties.applyProperties(form, propertyTick);
                        FilmModifierPlayback.apply(form, replay, propertyTick);
                        this.syncActorAngles(actor, replay, propertyTick);
                    }
                    else if (anEntity instanceof PlayerEntity player)
                    {
                        Morph morph = Morph.getMorph(player);

                        if (morph != null)
                        {
                            Form form = morph.getForm();

                            replay.properties.applyProperties(form, propertyTick);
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

    protected float getTransition(IEntity entity, float transition)
    {
        return this.paused ? 0F : transition;
    }

    public ActorReplayPresentation.Sample getActorSample(ActorEntity actor, float transition)
    {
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

    protected boolean canUpdate(int i, Replay replay, IEntity entity, UpdateMode updateMode)
    {
        if (this.paused && (updateMode == UpdateMode.UPDATE))
        {
            return false;
        }

        return i != this.exception;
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
            .relative(replay.relative.get());
    }

    public void shutdown()
    {
        FilmEvents.SHUTDOWN.invoker().onFilmShutdown(this);
    }

    public static enum UpdateMode
    {
        UPDATE, RENDER, PROPERTIES;
    }
}
