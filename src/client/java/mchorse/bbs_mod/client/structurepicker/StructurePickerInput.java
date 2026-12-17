package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.ui.structurepicker.UIStructurePickerMenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.Camera;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Mouse input for the structure picker in first-person world mode.
 * Box mode: left click sets Point 1 and right click sets Point 2 on the active region (Shift+left selects regions).
 * Block mode: right click paints blocks, left click selects regions.
 */
public class StructurePickerInput
{
    private final StructurePickerSession session;
    private final StructurePickerHistory history;

    private boolean leftDown;
    private boolean rightDown;
    private boolean middleDown;
    private boolean deleteDown;
    private boolean undoDown;
    private boolean redoDown;
    private BlockPos target;
    private Vec3d origin = Vec3d.ZERO;
    private Vec3d direction = Vec3d.ZERO;

    public StructurePickerInput(StructurePickerSession session, StructurePickerHistory history)
    {
        this.session = session;
        this.history = history;
    }

    /** The block the crosshair is on, within reach. */
    public BlockPos getTarget()
    {
        return this.target;
    }

    public static boolean isHolding(MinecraftClient mc)
    {
        return mc.player != null && mc.player.getMainHandStack().isOf(BBSMod.STRUCTURE_PICKER_ITEM);
    }

    public void tick(MinecraftClient mc)
    {
        if (mc.world == null || mc.player == null)
        {
            this.session.unrecorded(this.session::clearAll);
            this.history.clear();

            return;
        }

        long window = mc.getWindow().getHandle();
        boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean middle = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
        boolean delete = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_DELETE) == GLFW.GLFW_PRESS;
        boolean leftPressed = left && !this.leftDown;
        boolean rightPressed = right && !this.rightDown;
        boolean rightReleased = !right && this.rightDown;
        boolean middlePressed = middle && !this.middleDown;
        boolean deletePressed = delete && !this.deleteDown;

        this.leftDown = left;
        this.rightDown = right;
        this.middleDown = middle;
        this.deleteDown = delete;
        this.tickHistoryKeys(mc);

        if (!isHolding(mc) || mc.currentScreen != null || UIStructurePickerMenu.isOpened())
        {
            this.idle(UIStructurePickerMenu.isOpened());

            return;
        }

        this.aim(mc);
        this.session.setHovered(this.findRegion());

        if (deletePressed)
        {
            this.session.deleteSelected();
        }

        boolean sneaking = mc.player.isSneaking();

        if (this.session.getTool() == StructurePickerSession.Tool.BLOCK)
        {
            this.tickBlockMode(leftPressed, right, rightReleased, middlePressed, sneaking);
        }
        else
        {
            this.tickBoxMode(leftPressed, rightPressed, middlePressed, sneaking);
        }
    }

    /** Ctrl+Z undoes and Ctrl+Y (or Ctrl+Shift+Z) redoes, while the tool is in hand and no screen is open. */
    private void tickHistoryKeys(MinecraftClient mc)
    {
        boolean active = isHolding(mc) && mc.currentScreen == null && !UIStructurePickerMenu.isOpened() && Window.isCtrlPressed();
        boolean z = active && Window.isKeyPressed(GLFW.GLFW_KEY_Z);
        boolean undo = z && !Window.isShiftPressed();
        boolean redo = active && Window.isKeyPressed(GLFW.GLFW_KEY_Y) || z && Window.isShiftPressed();

        if (undo && !this.undoDown)
        {
            this.history.undo();
        }

        if (redo && !this.redoDown)
        {
            this.history.redo();
        }

        this.undoDown = undo;
        this.redoDown = redo;
    }

    /** Nothing is drawn while the tool is not in hand or a screen is open, but what was selected stays. */
    private void idle(boolean keepHover)
    {
        if (!keepHover)
        {
            this.session.setHovered(-1);
        }

        this.session.cancelInProgress();
        this.target = null;
    }

    private void aim(MinecraftClient mc)
    {
        Camera camera = mc.gameRenderer.getCamera();
        int reach = Screen.hasControlDown() ? BBSSettings.structurePickerReachExtended.get() : BBSSettings.structurePickerReach.get();

        this.origin = camera.getPos();
        this.direction = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());

        BlockHitResult hit = mc.world.raycast(new RaycastContext(this.origin, this.origin.add(this.direction.multiply(reach)),
            RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));

        this.target = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    /** The region the crosshair is on, the nearest one when several are in line; -1 when none. */
    private int findRegion()
    {
        List<StructurePickerRegion> regions = this.session.getRegions();
        int best = -1;
        double bestDistance = Double.MAX_VALUE;

        for (int i = 0; i < regions.size(); i++)
        {
            StructurePickerRegion region = regions.get(i);
            BlockPos min = region.getMin();
            BlockPos max = region.getMax();
            double t = StructurePickerRay.intersectBox(this.origin, this.direction, min.getX(), min.getY(), min.getZ(), max.getX() + 1D, max.getY() + 1D, max.getZ() + 1D);

            if (t >= 0D && t < bestDistance)
            {
                best = i;
                bestDistance = t;
            }
        }

        return best;
    }

    private void tickBoxMode(boolean leftPressed, boolean rightPressed, boolean middlePressed, boolean sneaking)
    {
        if (middlePressed)
        {
            int hovered = this.session.getHovered();

            if (hovered >= 0)
            {
                this.session.select(hovered, sneaking);
            }
            else
            {
                this.session.clearSelection();
            }

            return;
        }

        if (leftPressed && this.target != null)
        {
            this.session.setPos1(this.target);
        }

        if (rightPressed && this.target != null)
        {
            this.session.setPos2(this.target);
        }
    }

    private void tickBlockMode(boolean leftPressed, boolean rightDown, boolean rightReleased, boolean middlePressed, boolean sneaking)
    {
        if (middlePressed)
        {
            int hovered = this.session.getHovered();

            if (hovered >= 0)
            {
                this.session.select(hovered, sneaking);
            }
            else if (!sneaking)
            {
                this.session.clearSelection();
            }
        }

        if (leftPressed)
        {
            if (this.session.hasInProgress())
            {
                this.session.cancelInProgress();
            }
            else
            {
                int hovered = this.session.getHovered();

                if (hovered >= 0)
                {
                    this.session.select(hovered, sneaking);
                }
                else if (!sneaking)
                {
                    this.session.clearSelection();
                }
            }
        }

        if (rightDown && this.target != null)
        {
            this.session.paint(this.target);
        }

        if (rightReleased)
        {
            this.session.finishStroke();
        }
    }
}
