package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeSettings;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Draws the ropes of a form after the form: finds where each one starts and ends and hands them to
 * {@link RopeMesh}.
 *
 * <p>In the world the two ends are measured from the camera, with the axes of the world, so the
 * rope hangs down however the form is turned. In an editor preview there is no world: the rope is
 * measured in the space of the form and a point is always taken as relative to it.</p>
 *
 * <p>For now a rope starts at the base of the form, and a destination replay is reached at its
 * position: the anchors (the offsets of the game, the hand and the bones) are not applied yet.</p>
 */
public final class RopeRenderer
{
    private RopeRenderer()
    {}

    /** The stack of the context holds the transform of the form. */
    public static void render(Form form, FormRenderingContext context)
    {
        if (context.stencilMap != null || context.maskPass || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        RopeTable table = ModifierFrameTables.of(form).rope();

        if (table == null)
        {
            return;
        }

        Matrix4f local = context.stack.peek().getPositionMatrix();
        boolean inWorld = !context.ui && (context.type == FormRenderType.ENTITY || context.type == FormRenderType.MODEL_BLOCK);

        for (RopeTable.Entry entry : table.entries())
        {
            if (inWorld)
            {
                drawInWorld(entry.settings(), local, context);
            }
            else
            {
                drawInPreview(entry.settings(), local);
            }
        }
    }

    private static void drawInWorld(RopeSettings settings, Matrix4f local, FormRenderingContext context)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        Vector3d camera = context.camera.position;
        Vector3f holder = local.transformPosition(new Vector3f(settings.originX(), settings.originY(), settings.originZ()));
        Vector3f destination;

        if (world == null)
        {
            return;
        }

        if (settings.destination() == RopeDestination.ENTITY)
        {
            Matrix4d replay = ColorReplayView.replayToWorld("", settings.replay(), 1F, true);

            if (replay == null)
            {
                return;
            }

            Vector3d place = replay.transformPosition(new Vector3d(settings.offsetX(), settings.offsetY(), settings.offsetZ()));

            destination = new Vector3f((float) (place.x - camera.x), (float) (place.y - camera.y), (float) (place.z - camera.z));
        }
        else if (settings.relative())
        {
            destination = local.transformPosition(new Vector3f((float) settings.pointX(), (float) settings.pointY(), (float) settings.pointZ()));
        }
        else
        {
            destination = new Vector3f((float) (settings.pointX() - camera.x), (float) (settings.pointY() - camera.y), (float) (settings.pointZ() - camera.z));
        }

        RopeMesh.draw(settings, destination, holder, new RopeMesh.Space(null, context.camera.fov, light(world, holder, camera), light(world, destination, camera)));
    }

    /** No world and no other replays: only a point can be reached, and it is measured from the form. */
    private static void drawInPreview(RopeSettings settings, Matrix4f local)
    {
        if (settings.destination() == RopeDestination.ENTITY)
        {
            return;
        }

        Vector3f holder = new Vector3f(settings.originX(), settings.originY(), settings.originZ());
        Vector3f destination = new Vector3f((float) settings.pointX(), (float) settings.pointY(), (float) settings.pointZ());
        int bright = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        RopeMesh.draw(settings, destination, holder, new RopeMesh.Space(local, 0F, bright, bright));
    }

    private static int light(ClientWorld world, Vector3f fromCamera, Vector3d camera)
    {
        BlockPos pos = BlockPos.ofFloored(fromCamera.x + camera.x, fromCamera.y + camera.y, fromCamera.z + camera.z);

        return LightmapTextureManager.pack(world.getLightLevel(LightType.BLOCK, pos), world.getLightLevel(LightType.SKY, pos));
    }
}
