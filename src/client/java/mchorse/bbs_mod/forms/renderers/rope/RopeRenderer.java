package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmReplayPlaces;
import mchorse.bbs_mod.film.GroupApplication;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeSettings;
import mchorse.bbs_mod.modifiers.rope.RopeTable;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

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
 */
public final class RopeRenderer
{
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
                drawInWorld(entry.settings(), origins, local, context);
            }
            else
            {
                drawInPreview(entry.settings(), origins, local, context);
            }
        }
    }

    private static void drawInWorld(RopeSettings settings, List<Vector3f> origins, Matrix4f local, FormRenderingContext context)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        Vector3d camera = context.camera.position;

        if (world == null)
        {
            return;
        }

        Vector3f destination = end(settings.destination(), settings, local, context);

        /* A change between the point and a replay is on its way for a few ticks */
        if (settings.blend() < 1F)
        {
            RopeDestination other = settings.destination() == RopeDestination.ENTITY ? RopeDestination.POINT : RopeDestination.ENTITY;
            Vector3f from = end(other, settings, local, context);

            destination = destination == null ? from : from == null ? destination : from.lerp(destination, settings.blend());
        }

        if (destination == null)
        {
            return;
        }

        IEntity target = settings.destination() == RopeDestination.ENTITY ? replayEntity(settings.replayMix() < 0.5F ? settings.replay() : settings.nextReplay()) : null;
        int endLight = target != null ? eyeLight(world, target, context.transition) : light(world, destination, camera);
        /* Like the lead of the game, an entity is lit where its eyes are, not where the rope is tied */
        boolean entityHolder = context.type == FormRenderType.ENTITY && context.entity != null;
        int entityLight = entityHolder ? eyeLight(world, context.entity, context.transition) : 0;

        for (Vector3f origin : origins)
        {
            Vector3f holder = local.transformPosition(origin, new Vector3f());

            RopeMesh.draw(settings, destination, holder, new RopeMesh.Space(null, context.camera.fov, entityHolder ? entityLight : light(world, holder, camera), endLight, context.color, false));
        }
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
    private static void drawInPreview(RopeSettings settings, List<Vector3f> origins, Matrix4f local, FormRenderingContext context)
    {
        if (settings.destination() == RopeDestination.ENTITY)
        {
            return;
        }

        Vector3f destination = new Vector3f((float) settings.pointX(), (float) settings.pointY(), (float) settings.pointZ());
        int light = context.cameraRelative ? context.light : LightmapTextureManager.MAX_LIGHT_COORDINATE;
        /* A copy: a rope that is see-through is drawn after the stack has moved on */
        RopeMesh.Space space = new RopeMesh.Space(new Matrix4f(local), 0F, light, light, context.color, context.ui);

        for (Vector3f origin : origins)
        {
            RopeMesh.draw(settings, destination, origin, space);
        }
    }

    private static int light(ClientWorld world, Vector3f fromCamera, Vector3d camera)
    {
        BlockPos pos = BlockPos.ofFloored(fromCamera.x + camera.x, fromCamera.y + camera.y, fromCamera.z + camera.z);

        /* An end on the ground or inside a wall takes the light from above it */
        if (world.getBlockState(pos).isOpaqueFullCube(world, pos))
        {
            pos = pos.up();
        }

        return lightAt(world, pos);
    }

    private static int eyeLight(ClientWorld world, IEntity entity, float transition)
    {
        double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
        double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + entity.getEyeHeight();
        double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);

        return lightAt(world, BlockPos.ofFloored(x, y, z));
    }

    private static int lightAt(ClientWorld world, BlockPos pos)
    {
        return LightmapTextureManager.pack(world.getLightLevel(LightType.BLOCK, pos), world.getLightLevel(LightType.SKY, pos));
    }
}
