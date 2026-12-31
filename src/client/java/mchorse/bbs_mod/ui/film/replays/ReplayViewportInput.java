package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.MarkedBonePicking;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.RayTracing;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Package-private viewport picking, raytracing context menu, and player
 * teleportation collaborator for {@link UIReplaysEditor}.
 */
public final class ReplayViewportInput
{
    private ReplayViewportInput()
    {}

    static boolean clickViewport(UIReplaysEditor editor, UIFilmPanel filmPanel, UIContext context, Area area)
    {
        if (filmPanel.isFlying() && area.isInside(context))
        {
            if (context.mouseButton == 0 && filmPanel.getController().orbit.enabled)
            {
                filmPanel.getController().orbit.start(context);

                return true;
            }

            if (context.mouseButton == 2)
            {
                if (Window.isKeyPressed(Keys.FLIGHT_ORBIT.getMainKey())
                    && filmPanel.getController().orbit.enabled)
                {
                    filmPanel.getController().orbit.start(context);
                }
                else
                {
                    filmPanel.dashboard.orbit.start(2, context.mouseX, context.mouseY);
                }

                return true;
            }
        }

        if (filmPanel.isFlying())
        {
            return false;
        }

        if (filmPanel.getController().picking.mouseClicked(context))
        {
            return true;
        }

        if (editor.getCategory().isPov() || filmPanel.getController().handEditor.active())
        {
            return false;
        }

        StencilFormFramebuffer stencil = filmPanel.getController().getStencil();

        Pair<Form, String> picked = stencil.getPicked();

        if (stencil.hasPicked() && (picked == null || MarkedBonePicking.allows(picked.a, picked.b)))
        {
            if (handleStencilPick(editor, filmPanel, context, picked))
            {
                return true;
            }
        }
        else if (context.mouseButton == 1)
        {
            /* The menu to place or move a form does not depend on the panel of the replays being the one in view: with the dock layout it is a panel of its own and is often behind another tab, which left the
             * viewport with no menu at all */
            if (handleWorldRightClick(editor, filmPanel, context, area))
            {
                return true;
            }
        }

        if (area.isInside(context) && filmPanel.getController().orbit.enabled)
        {
            filmPanel.getController().orbit.start(context);

            return true;
        }

        return false;
    }

    static void teleport(UIFilmPanel filmPanel, Replay replay)
    {
        if (filmPanel.getData() == null || replay == null)
        {
            return;
        }

        int tick = filmPanel.getCursor();
        double x = replay.keyframes.x.interpolate(tick);
        double y = replay.keyframes.y.interpolate(tick);
        double z = replay.keyframes.z.interpolate(tick);
        float yaw = replay.keyframes.yaw.interpolate(tick).floatValue();
        float headYaw = replay.keyframes.headYaw.interpolate(tick).floatValue();
        float bodyYaw = replay.keyframes.bodyYaw.interpolate(tick).floatValue();
        float pitch = replay.keyframes.pitch.interpolate(tick).floatValue();
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (!PlayerUtils.teleport(x, y, z, headYaw, pitch))
        {
            return;
        }

        player.setYaw(yaw);
        player.setHeadYaw(headYaw);
        player.setBodyYaw(bodyYaw);
        player.setPitch(pitch);
    }

    private static boolean handleStencilPick(UIReplaysEditor editor, UIFilmPanel filmPanel, UIContext context, Pair<Form, String> pair)
    {
        if (pair == null || context.mouseButton >= 2)
        {
            return false;
        }

        if (!editor.isVisible())
        {
            filmPanel.showPanel(editor);
        }

        if (context.mouseButton == 0)
        {
            if (Window.isCtrlPressed())
            {
                UIReplaysEditorUtils.offerAdjacent(
                    editor.getContext(),
                    pair.a,
                    pair.b,
                    bone -> editor.pickForm(pair.a, bone)
                );
            }
            else if (Window.isShiftPressed())
            {
                UIReplaysEditorUtils.offerHierarchy(
                    editor.getContext(),
                    pair.a,
                    pair.b,
                    bone -> editor.pickForm(pair.a, bone)
                );
            }
            else
            {
                editor.pickForm(pair.a, pair.b);
                filmPanel.getController().picking.grab(context, pair);
            }

            return true;
        }

        if (context.mouseButton == 1)
        {
            if (Window.isCtrlPressed())
            {
                UIReplaysEditorUtils.offerAdjacent(editor.getContext(), pair.a, pair.b, bone
                    -> UIReplaysEditorUtils.pickForm(editor.keyframeEditor, filmPanel, pair.a, bone, true)
                );

                return true;
            }
            else if (Window.isShiftPressed())
            {
                UIReplaysEditorUtils.offerHierarchy(editor.getContext(), pair.a, pair.b, bone
                    -> UIReplaysEditorUtils.pickForm(editor.keyframeEditor, filmPanel, pair.a, bone, true)
                );

                return true;
            }
            else
            {
                UIReplaysEditorUtils.pickForm(editor.keyframeEditor, filmPanel, pair.a, pair.b, true);

                return true;
            }
        }

        return false;
    }

    /** The point of the world under the pointer, snapped to the block with Shift, or null when there is only sky. */
    public static Vector3d traceWorld(UIFilmPanel filmPanel, UIContext context, Area area)
    {
        Vector3d vec = traceBlock(filmPanel, context, area);

        if (vec != null && Window.isShiftPressed())
        {
            vec = new Vector3d(
                Math.floor(vec.x) + 0.5D,
                Math.round(vec.y),
                Math.floor(vec.z) + 0.5D
            );
        }

        return vec;
    }

    /** The point of the world under the pointer, or null when there is only sky. */
    public static Vector3d traceBlock(UIFilmPanel filmPanel, UIContext context, Area area)
    {
        World world = MinecraftClient.getInstance().world;
        Camera camera = filmPanel.getCamera();

        Vector3f offset = new Vector3f();
        Vector3f direction = CameraUtils.getMouseRay(camera.projection, camera.view, context.mouseX, context.mouseY, area.x, area.y, area.w, area.h, offset);
        BlockHitResult blockHitResult = RayTracing.rayTrace(world, RayTracing.fromVector3d(new Vector3d(camera.position).add(offset)), RayTracing.fromVector3f(direction), 256F);

        if (blockHitResult.getType() == HitResult.Type.MISS)
        {
            return null;
        }

        return new Vector3d(
            blockHitResult.getPos().x,
            blockHitResult.getPos().y,
            blockHitResult.getPos().z
        );
    }

    private static boolean handleWorldRightClick(UIReplaysEditor editor, UIFilmPanel filmPanel, UIContext context, Area area)
    {
        Camera camera = filmPanel.getCamera();
        Vector3d vec = traceWorld(filmPanel, context, area);

        if (vec == null)
        {
            return false;
        }

        final Vector3d finalVec = vec;

        context.replaceContextMenu(menu ->
        {
            float pitch = 0F;
            float yaw = MathUtils.toDeg(camera.rotation.y);

            menu.action(Icons.ADD, UIKeys.FILM_REPLAY_CONTEXT_ADD, ()
                -> editor.replaysList.replays.addReplay(finalVec, pitch, yaw)
            );
            menu.action(Icons.POINTER, UIKeys.FILM_REPLAY_CONTEXT_MOVE_HERE, ()
                -> editor.moveReplay(finalVec.x, finalVec.y, finalVec.z)
            );
        });

        return true;
    }
}
