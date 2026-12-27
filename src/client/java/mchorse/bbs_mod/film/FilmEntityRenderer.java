package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.client.renderer.TextHelper;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.mob.MobBoneFrame;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.ui.film.controller.ReplayGizmoRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.LightLayer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import io.netty.util.collection.IntObjectMap;

/**
 * Static entity, gizmo axis, anchor matrix, shadow, and nametag rendering helpers
 * used by {@link BaseFilmController}.
 */
final class FilmEntityRenderer
{
    private FilmEntityRenderer()
    {}

    static void renderEntity(FilmControllerContext context)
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
        PoseStack stack = context.stack;
        float transition = context.transition;
        Form form = entity.getForm();

        if (form == null)
        {
            return;
        }

        /* The time the groups are read at: the one of the replay, with the transition of the frame */
        float groupTick = (Float.isNaN(context.animationTick) ? Float.isNaN(context.stepTick) ? 0F : context.stepTick : context.animationTick) + context.transition;

        if (context.replay != null && !GroupApplication.isVisible(context.replay, groupTick))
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

        /* A rider can sit half a block into the ground (a mob in a boat on the water): the light is the brightest of the places along its body, or it would be drawn in the dark */
        BlockPos pos = BlockPos.containing(position.x, position.y + 0.5D, position.z);
        BlockPos high = BlockPos.containing(position.x, position.y + 1.2D, position.z);
        int sky = Math.max(entity.getWorld().getBrightness(LightLayer.SKY, pos), entity.getWorld().getBrightness(LightLayer.SKY, high));
        int torch = Math.max(entity.getWorld().getBrightness(LightLayer.BLOCK, pos), entity.getWorld().getBrightness(LightLayer.BLOCK, high));
        int light = LightTexture.pack(torch, sky);
        int overlay = OverlayTexture.pack(OverlayTexture.u(0F), OverlayTexture.v(context.hurtOverlay && entity.getHurtTimer() > 0));

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, Float.isNaN(context.heldTransition) ? transition : context.heldTransition)
            .camera(camera)
            .animationTick(Float.isNaN(context.heldAnimationTick) ? context.animationTick : context.heldAnimationTick)
            .stencilMap(context.map)
            .color(context.color);

        formContext.stepGroups = context.stepGroups;
        formContext.cameraRelative = relative;

        FilmReplayPlaces places = context.replay != null && context.replay.getParent() instanceof Replays replays
            ? new FilmReplayPlaces(replays.getList(), entities, transition)
            : null;

        boolean drawn = !(context.replayGizmo && context.replay.actor.get() && context.map == null);
        FilmMotion motion = drawn ? FilmMotion.prepare(context, form, target, cx, cy, cz, relative, groupTick) : null;

        if (!(context.replayGizmo && context.replay != null && context.replay.actor.get()))
        {
            double copyX = cx;
            double copyY = cy;
            double copyZ = cz;

            ColorReplayView.during(places, () -> CopyFilmRenderer.renderCopies(context, form, motion, copyX, copyY, copyZ, relative));
        }

        stack.pushPose();

        if (relative)
        {
            stack.last().pose().rotate(context.camera.rotation());
            stack.last().normal().rotate(context.camera.rotation());
        }

        MatrixStackUtils.multiply(stack, target);
        GroupApplication.applyTransforms(stack, context.replay, groupTick);

        if (drawn)
        {
            if (motion != null)
            {
                motion.begin();
            }

            try
            {
                ColorReplayView.during(places, () -> FormUtilsClient.render(form, formContext));
            }
            finally
            {
                if (motion != null)
                {
                    MotionBakes.end(form);
                }
            }
        }

        if (UIBaseMenu.renderAxes)
        {
            if (context.bone != null)
            {
                renderAxes(context.bone, context.local, context.space, context.map, form, entity, transition, stack, context.view);
            }

            if (context.bone2 != null && context.map == null)
            {
                renderAxes(context.bone2, context.local2, TransformSpace.LOCAL, context.map, form, entity, transition, stack, context.view);
            }

            if (context.replayGizmo)
            {
                ReplayGizmoRenderer.render(stack, context.map, context.view);
            }
        }

        stack.popPose();

        /* The shadow belongs to a form that is drawn: one that is not visible yet (a mob that has not appeared) or is not rendered casts none, as in 2.2 */
        float shadowRadius = context.replay == null ? context.shadowRadius : GroupApplication.shadowRadius(context.replay, groupTick, context.shadowRadius);
        float shadowRadiusZ = context.replay == null ? context.shadowRadiusZ : GroupApplication.shadowRadiusZ(context.replay, groupTick, context.shadowRadiusZ);
        float shadowOpacity = context.replay == null ? opacity : GroupApplication.shadowOpacity(context.replay, groupTick, opacity * context.shadowOpacity);

        if (!relative && context.map == null && shadowOpacity > 0F && (shadowRadius > 0F || shadowRadiusZ > 0F) && form.visible.get())
        {
            float offsetX = context.replay == null ? context.shadowOffsetX : GroupApplication.shadowOffset(context.replay, groupTick, 0, context.shadowOffsetX);
            float offsetY = context.replay == null ? context.shadowOffsetY : GroupApplication.shadowOffset(context.replay, groupTick, 1, context.shadowOffsetY);
            float offsetZ = context.replay == null ? context.shadowOffsetZ : GroupApplication.shadowOffset(context.replay, groupTick, 2, context.shadowOffsetZ);
            double sx = position.x + offsetX;
            double sz = position.z + offsetZ;

            /* The X and Z offsets move the ground that is sampled; the Y offset lifts the blob, as putting it into the entity would only fade it */
            stack.pushPose();
            stack.translate(sx - cx, position.y - cy, sz - cz);
            ModelBlockEntityRenderer.renderShadow(context.consumers, stack, transition, sx, position.y, sz, 0F, offsetY, 0F, shadowRadius, shadowRadiusZ, shadowOpacity);
            stack.popPose();
        }

        if (!relative && !context.nameTag.isEmpty() && context.map == null)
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

        /* A form without a renderer has no bones to attach the gizmo to; FormUtilsClient has already reported it */
        if (FormUtilsClient.getRenderer(root) == null)
        {
            return;
        }

        MatrixCache map = FormUtilsClient.collectMatrices(root, entity, transition);
        MatrixCacheEntry entry = map.get(mapKey);
        Matrix4f matrix = entry == null ? null : MobBoneFrame.gizmo(root, mapKey, local ? entry.matrix() : entry.origin());

        if (matrix != null)
        {
            stack.pushPose();

            if (stencilMap == null)
            {
                Gizmo.bakeModelViewForCapture(stack.last().pose());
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

            GlStateManager._enableDepthTest();
            stack.popPose();
        }
    }

    static Pair<Matrix4f, Float> getTotalMatrix(IntObjectMap<IEntity> entities, Anchor value, Matrix4f defaultMatrix, double cx, double cy, double cz, float transition, int i)
    {
        AnchorResolver.Result result = AnchorResolver.resolve(new FilmAnchorResolver(entities, cx, cy, cz, transition), value, defaultMatrix);
        Matrix4f matrix = result.shadow() == 1F && result.matrix().equals(defaultMatrix) ? null : result.matrix();

        return new Pair<>(matrix, result.shadow());
    }

    static Matrix4f getEntityMatrix(IntObjectMap<IEntity> entities, double cameraX, double cameraY, double cameraZ, Anchor anchor, Matrix4f defaultMatrix, float transition, int i)
    {
        Anchor endpoint = anchor.copy();

        return AnchorResolver.resolve(new FilmAnchorResolver(entities, cameraX, cameraY, cameraZ, transition), endpoint, defaultMatrix).matrix();
    }

    static Matrix4f getMatrixForRenderWithRotation(IEntity entity, double cameraX, double cameraY, double cameraZ, float tickDelta)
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
}
