package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmReplayPlaces;
import mchorse.bbs_mod.film.GroupApplication;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.strip.StripPaint;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.BobberSettings;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeGrip;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.modifiers.rope.RopeSettings;
import mchorse.bbs_mod.modifiers.rope.RopeStyle;
import mchorse.bbs_mod.modifiers.rope.RopeTable;
import mchorse.bbs_mod.platform.BlockLooks;
import mchorse.bbs_mod.platform.Cameras;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import io.netty.util.collection.IntObjectMap;

import java.util.List;

/**
 * Draws the ropes of a form after the form: finds where each one starts and ends ({@link RopeAnchors})
 * and hands them to {@link RopeMesh}.
 *
 * <p>In the shadow pass of a shader pack the ropes are drawn too, so they cast shadows like the lead
 * of the game.</p>
 *
 * <p>In the world the two ends are measured from the camera, with the axes of the world, so the
 * rope hangs down however the form is turned. In an editor preview there is no world: the rope is
 * measured in the space of the form, a point is always taken as relative to it and no replay can
 * be reached. A replay that is drawn relative to the camera is measured the same way, as the world
 * does not reach it.</p>
 *
 * <p>In first person the form of the one who is looked through is not drawn: its ropes are drawn on
 * their own ({@link #renderFirstPerson}), leaving from where the game puts the lead of the player who
 * sees it, measured from the camera.</p>
 */
public final class RopeRenderer
{
    /** Where the game starts a lead in first person: to the side of the main arm, down and ahead of the eyes. */
    private static final double FIRST_PERSON_SIDE = 0.39D;
    private static final double FIRST_PERSON_DOWN = -0.6D;
    private static final double FIRST_PERSON_FORWARD = 0.3D;
    /** The tip of the rod in first person: a place of the screen, and how far into it. */
    private static final float FIRST_PERSON_ROD_X = 0.525F;
    private static final float FIRST_PERSON_ROD_Y = -0.1F;
    private static final double FIRST_PERSON_ROD_REACH = 960D;

    private RopeRenderer()
    {}

    /** {@code local} is the stack with the transform of the form on top, as it was before the form was drawn. */
    public static void render(Form form, FormRenderingContext context, Matrix4f local)
    {
        if (context.stencilMap != null || context.maskPass)
        {
            return;
        }

        RopeTable table = ModifierFrameTables.of(form).rope();

        if (table == null)
        {
            return;
        }

        boolean inWorld = !context.ui && !context.cameraRelative && (context.type == FormRenderType.ENTITY || context.type == FormRenderType.MODEL_BLOCK);

        for (RopeTable.Entry entry : table.entries())
        {
            List<Vector3f> origins = RopeAnchors.origins(form, context.entity, entry, context.transition);

            if (inWorld)
            {
                /* The stack has the view of the camera in it with a shader pack and not without one: it is taken out */
                Matrix4f fromCamera = new Matrix4f(InverseView.getView()).invert().mul(RenderSystem.getModelViewMatrix()).mul(local);
                List<Vector3f> holders = origins.stream().map((origin) -> fromCamera.transformPosition(origin, new Vector3f())).toList();

                drawInWorld(form, entry, holders, fromCamera, context);
            }
            else
            {
                drawInPreview(form, entry, origins, local, context);
            }
        }
    }

    /**
     * Draws the ropes of a replay that is seen from its own eyes, and so is not drawn: one rope per modifier, whatever
     * its anchor, as there is no body to leave from. The ropes of the body parts go too.
     *
     * @param groupTick the time the groups of the replay are read at
     */
    public static void renderFirstPerson(List<Replay> replays, IntObjectMap<IEntity> entities, Replay replay, IEntity entity,
        float groupTick, Camera camera, float transition)
    {
        Form form = entity.getForm();

        if (form == null || !GroupApplication.isVisible(replay, groupTick))
        {
            return;
        }

        FormRenderingContext context = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, new PoseStack(), 0, OverlayTexture.NO_OVERLAY, transition)
            .camera(camera);
        Vec3 eyes = Cameras.position(camera);
        /* What a point that is relative to the holder is measured from */
        Matrix4f local = BaseFilmController.getMatrixForRenderWithRotation(entity, eyes.x, eyes.y, eyes.z, transition);

        ColorReplayView.during(new FilmReplayPlaces(replays, entities, transition), () -> firstPerson(form, entity, local, camera, context));
    }

    private static void firstPerson(Form form, IEntity entity, Matrix4f parent, Camera camera, FormRenderingContext context)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null || !form.visible.get())
        {
            return;
        }

        Matrix4f local = new Matrix4f(parent).mul(renderer.formMatrix(context.transition));
        RopeTable table = ModifierFrameTables.of(form).rope();

        if (table != null)
        {
            for (RopeTable.Entry entry : table.entries())
            {
                drawInWorld(form, entry, List.of(firstPersonHolder(entity, entry.settings(), camera, context)), local, context);
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                firstPerson(part.getForm(), part.useTarget.get() ? entity : part.getEntity(), local, camera, context);
            }
        }
    }

    /** The start of a rope in first person, from the camera, as the game computes it for the player. */
    private static Vector3f firstPersonHolder(IEntity entity, RopeSettings settings, Camera camera, FormRenderingContext context)
    {
        boolean left = entity.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);
        double side = left != (settings.hand() == RopeHand.OFF) ? -1D : 1D;

        if (settings.grip() == RopeGrip.ROD)
        {
            return firstPersonRodTip(entity, side, camera, context);
        }

        /* The right of the player is -X, so the side of the lead goes the other way round */
        Vec3 point = new Vec3(FIRST_PERSON_SIDE * -side, FIRST_PERSON_DOWN, FIRST_PERSON_FORWARD)
            .xRot(-MathUtils.toRad(Cameras.pitch(camera)))
            .yRot(-MathUtils.toRad(Cameras.yaw(camera)));

        return new Vector3f((float) point.x, (float) point.y, (float) point.z);
    }

    /**
     * The tip of the rod on the screen, moved by the swing of the arm, as the game finds it from the field of view of its
     * options. The film may look with another one: the tip is spread by it, so it stays at the same place of the screen.
     *
     * @param side 1 for the right of the screen, -1 for the left
     */
    private static Vector3f firstPersonRodTip(IEntity entity, double side, Camera camera, FormRenderingContext context)
    {
        int fov = Minecraft.getInstance().options.fov().get();
        float swing = (float) Math.sin(Math.sqrt(entity.getHandSwingProgress(context.transition)) * Math.PI);
        Vec3 tip = Cameras.nearPlane(camera, fov).getPointOnPlane((float) side * FIRST_PERSON_ROD_X, FIRST_PERSON_ROD_Y)
            .scale(FIRST_PERSON_ROD_REACH / fov)
            .yRot(swing * 0.5F)
            .xRot(-swing * 0.7F);
        Vector3f point = new Vector3f((float) tip.x, (float) tip.y, (float) tip.z);
        Vector3f forward = Cameras.forward(camera);
        float ahead = point.dot(forward);
        /* The one of the projection, which a film changes on its own */
        float spread = (float) (1D / DrawLook.getProjection().m11() / Math.tan(MathUtils.toRad(fov) / 2F));

        return point.sub(forward.x * ahead, forward.y * ahead, forward.z * ahead).mul(spread)
            .add(forward.x * ahead, forward.y * ahead, forward.z * ahead);
    }

    /** @param holders where the ropes leave from, measured from the camera */
    private static void drawInWorld(Form form, RopeTable.Entry entry, List<Vector3f> holders, Matrix4f local, FormRenderingContext context)
    {
        RopeSettings settings = entry.settings();
        ClientLevel world = Minecraft.getInstance().level;
        Vector3d camera = context.camera.position;

        if (world == null)
        {
            return;
        }

        Vector3f destination = destination(settings, local, context);

        if (destination == null)
        {
            return;
        }

        IEntity target = settings.destination() == RopeDestination.ENTITY ? replayEntity(settings.replayMix() < 0.5F ? settings.replay() : settings.nextReplay()) : null;
        int endLight = target != null ? eyeLight(world, target, context.transition) : light(world, destination, camera);
        /* Like the lead of the game, an entity is lit where its eyes are, not where the rope is tied */
        boolean entityHolder = context.type == FormRenderType.ENTITY && context.entity != null;
        int entityLight = entityHolder ? eyeLight(world, context.entity, context.transition) : 0;

        BobberSettings bobbers = settings.bobbers();
        Vector3f lineEnd = destination;
        StripPaint paint = ropePaint(form, entry);
        StripPaint bobberPaint = bobbers == null ? null : bobberPaint(form, entry, bobbers);
        /* The points are measured from the camera: this takes them to where the model view of now expects them */
        Matrix4f place = new Matrix4f(RenderSystem.getModelViewMatrix()).invert().mul(InverseView.getView());

        /* One bobber at the destination, however many ropes reach it */
        if (bobbers != null && bobbers.destination())
        {
            lineEnd = RopeBobber.draw(bobbers, destination, bobbers.dip(), settings.opacity(), endLight,
                new RopeMesh.Space(null, place, context.camera.fov, endLight, endLight, context.color, false), bobberPaint);
        }

        for (Vector3f holder : holders)
        {
            int holderLight = entityHolder ? entityLight : light(world, holder, camera);
            RopeMesh.Space space = new RopeMesh.Space(null, place, context.camera.fov, holderLight, endLight, context.color, false);
            Vector3f lineStart = bobbers != null && bobbers.origin()
                ? RopeBobber.draw(bobbers, holder, 0F, settings.opacity(), holderLight, space, bobberPaint)
                : holder;

            RopeMesh.draw(settings, lineEnd, lineStart, space, paint);
        }
    }

    /** What the effects of the render layers of a rope paint it with. */
    private static StripPaint ropePaint(Form form, RopeTable.Entry entry)
    {
        return StripPaint.of(form, entry.layers().included(), entry.settings().style() == RopeStyle.THREAD);
    }

    private static StripPaint bobberPaint(Form form, RopeTable.Entry entry, BobberSettings bobbers)
    {
        return StripPaint.of(form, bobbers.layers() == null ? entry.layers().included() : bobbers.layers(), false);
    }

    /** Where the rope goes, measured from the camera; {@code null} when it cannot be reached. */
    private static Vector3f destination(RopeSettings settings, Matrix4f local, FormRenderingContext context)
    {
        Vector3f destination = end(settings.destination(), settings, local, context);

        /* A change between the point and a replay is on its way for a few ticks */
        if (settings.blend() < 1F)
        {
            RopeDestination other = settings.destination() == RopeDestination.ENTITY ? RopeDestination.POINT : RopeDestination.ENTITY;
            Vector3f from = end(other, settings, local, context);

            destination = destination == null ? from : from == null ? destination : from.lerp(destination, settings.blend());
        }

        return destination;
    }

    /**
     * Where the bobber at the destination of a fishing line is in the world, for what happens there outside the draw;
     * {@code null} when the line does not reach it.
     */
    public static Vector3d bobberPlace(Form form, IEntity entity, RopeSettings settings, FilmReplayPlaces places, float transition)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null)
        {
            return null;
        }

        /* Measured from the holder, as the draw measures from the camera: the numbers stay small */
        Vector3d from = new Vector3d(entity.getX(), entity.getY(), entity.getZ());
        FormRenderingContext context = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, new PoseStack(), 0, OverlayTexture.NO_OVERLAY, transition);

        context.camera.position.set(from);

        Matrix4f local = BaseFilmController.getMatrixForRenderWithRotation(entity, from.x, from.y, from.z, transition)
            .mul(renderer.formMatrix(transition));
        Vector3f[] end = new Vector3f[1];

        ColorReplayView.during(places, () -> end[0] = destination(settings, local, context));

        if (end[0] == null)
        {
            return null;
        }

        BobberSettings bobbers = settings.bobbers();
        Vector3d place = new Vector3d(end[0]).add(from);

        return bobbers == null ? place : place.add(bobbers.x(), bobbers.y(), bobbers.z());
    }

    /** Where one kind of destination is, measured from the camera; {@code null} when it cannot be reached. */
    private static Vector3f end(RopeDestination mode, RopeSettings settings, Matrix4f local, FormRenderingContext context)
    {
        Vector3d camera = context.camera.position;

        if (mode == RopeDestination.ENTITY)
        {
            Vector3f from = replayEnd(settings.replay(), settings, context);

            if (settings.replayMix() <= 0F || settings.replay().equals(settings.nextReplay()))
            {
                return from;
            }

            Vector3f to = replayEnd(settings.nextReplay(), settings, context);

            /* A key without a replay, or with one that is not shown, leaves the end on the other */
            return from == null ? to : to == null ? from : from.lerp(to, settings.replayMix());
        }

        if (settings.relative())
        {
            return local.transformPosition(new Vector3f((float) settings.pointX(), (float) settings.pointY(), (float) settings.pointZ()));
        }

        return new Vector3f((float) (settings.pointX() - camera.x), (float) (settings.pointY() - camera.y), (float) (settings.pointZ() - camera.z));
    }

    /** The place on the destination replay, measured from the camera; {@code null} outside a film, or when the replay is not shown. */
    private static Vector3f replayEnd(String uid, RopeSettings settings, FormRenderingContext context)
    {
        if (!(ColorReplayView.current() instanceof FilmReplayPlaces places))
        {
            return null;
        }

        IEntity entity = replayEntity(uid);

        if (entity == null)
        {
            return null;
        }

        Vector3d camera = context.camera.position;
        Matrix4f world = BaseFilmController.getMatrixForRenderWithRotation(entity, camera.x, camera.y, camera.z, context.transition);

        return world.transformPosition(RopeAnchors.destination(entity, settings, context.transition));
    }

    /** The entity of the destination replay; {@code null} outside a film, or when the replay is not shown. */
    private static IEntity replayEntity(String uid)
    {
        if (!(ColorReplayView.current() instanceof FilmReplayPlaces places))
        {
            return null;
        }

        int index = places.indexOf(uid);
        IEntity entity = places.entity(index);
        Replay replay = places.replay(index);

        return entity != null && replay != null && isShown(replay, entity) ? entity : null;
    }

    private static boolean isShown(Replay replay, IEntity entity)
    {
        return replay.enabled.get() && entity.getForm() != null && entity.getForm().visible.get()
            && GroupApplication.ancestors(replay).stream().allMatch((group) -> group.enabled.get());
    }

    /** No world and no other replays: only a point can be reached, and it is measured from the form. */
    private static void drawInPreview(Form form, RopeTable.Entry entry, List<Vector3f> origins, Matrix4f local, FormRenderingContext context)
    {
        RopeSettings settings = entry.settings();

        if (settings.destination() == RopeDestination.ENTITY)
        {
            return;
        }

        Vector3f destination = new Vector3f((float) settings.pointX(), (float) settings.pointY(), (float) settings.pointZ());
        int light = context.cameraRelative ? context.light : LightTexture.FULL_BRIGHT;
        /* A copy: a rope that is see-through is drawn after the stack has moved on */
        RopeMesh.Space space = new RopeMesh.Space(new Matrix4f(local), null, 0F, light, light, context.color, context.ui);

        BobberSettings bobbers = settings.bobbers();
        Vector3f lineEnd = destination;
        StripPaint paint = ropePaint(form, entry);
        StripPaint bobberPaint = bobbers == null ? null : bobberPaint(form, entry, bobbers);

        if (bobbers != null && bobbers.destination())
        {
            lineEnd = RopeBobber.draw(bobbers, destination, bobbers.dip(), settings.opacity(), light, space, bobberPaint);
        }

        for (Vector3f origin : origins)
        {
            Vector3f lineStart = bobbers != null && bobbers.origin()
                ? RopeBobber.draw(bobbers, origin, 0F, settings.opacity(), light, space, bobberPaint)
                : origin;

            RopeMesh.draw(settings, lineEnd, lineStart, space, paint);
        }
    }

    private static int light(ClientLevel world, Vector3f fromCamera, Vector3d camera)
    {
        BlockPos pos = BlockPos.containing(fromCamera.x + camera.x, fromCamera.y + camera.y, fromCamera.z + camera.z);

        /* An end on the ground or inside a wall takes the light from above it */
        if (BlockLooks.isSolid(world.getBlockState(pos), world, pos))
        {
            pos = pos.above();
        }

        return lightAt(world, pos);
    }

    private static int eyeLight(ClientLevel world, IEntity entity, float transition)
    {
        double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
        double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + entity.getEyeHeight();
        double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);

        return lightAt(world, BlockPos.containing(x, y, z));
    }

    private static int lightAt(ClientLevel world, BlockPos pos)
    {
        return LightTexture.pack(world.getBrightness(LightLayer.BLOCK, pos), world.getBrightness(LightLayer.SKY, pos));
    }
}
