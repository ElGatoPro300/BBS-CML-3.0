package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.ui.items.UIStructurePickerPanel;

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
 * The mouse of the structure picker, read every tick because it has to work on the air and at a distance, where the game sends no
 * click. Right button: draw (and open the panel when sneaking); left button: mark a region, or drag a handle of the gizmo.
 */
public class StructurePickerInput
{
    private final StructurePickerSession session;
    private final StructurePickerGizmo gizmo;
    private final StructurePickerHistory history;

    private boolean leftDown;
    private boolean rightDown;
    private boolean deleteDown;
    private boolean undoDown;
    private boolean redoDown;
    private boolean selectArmed;
    private BlockPos target;
    private Vec3d origin = Vec3d.ZERO;
    private Vec3d direction = Vec3d.ZERO;

    public StructurePickerInput(StructurePickerSession session, StructurePickerGizmo gizmo, StructurePickerHistory history)
    {
        this.session = session;
        this.gizmo = gizmo;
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
            this.gizmo.release();

            return;
        }

        long window = mc.getWindow().getHandle();
        boolean left = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean delete = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_DELETE) == GLFW.GLFW_PRESS;
        boolean leftPressed = left && !this.leftDown;
        boolean leftReleased = !left && this.leftDown;
        boolean rightReleased = !right && this.rightDown;
        boolean deletePressed = delete && !this.deleteDown;

        this.leftDown = left;
        this.rightDown = right;
        this.deleteDown = delete;
        this.tickHistoryKeys(mc);

        if (!isHolding(mc) || mc.currentScreen != null || UIStructurePickerPanel.isOpened())
        {
            this.idle();

            return;
        }

        this.aim(mc);
        this.session.setHovered(this.findRegion());

        int index = this.session.getScalableIndex();
        StructurePickerRegion scalable = index < 0 ? null : this.session.getRegions().get(index);

        this.gizmo.follow(index);

        if (deletePressed)
        {
            this.session.deleteSelected();
        }

        this.tickLeft(scalable, index, leftPressed, leftReleased, mc.player.isSneaking());
        this.tickRight(mc, right, rightReleased);
    }

    /** Ctrl+Z undoes and Ctrl+Y (or Ctrl+Shift+Z) redoes, while the tool is in hand and no screen is open: the panel has its own buttons. */
    private void tickHistoryKeys(MinecraftClient mc)
    {
        boolean active = isHolding(mc) && mc.currentScreen == null && !UIStructurePickerPanel.isOpened() && Window.isCtrlPressed();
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
    private void idle()
    {
        this.session.setHovered(-1);
        this.session.cancelInProgress();
        this.gizmo.release();
        this.selectArmed = false;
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

    private void tickLeft(StructurePickerRegion scalable, int index, boolean pressed, boolean released, boolean sneaking)
    {
        if (pressed)
        {
            if (this.session.hasInProgress())
            {
                /* A click while drawing is the way out of it */
                this.session.cancelInProgress();
                this.selectArmed = false;
            }
            else if (scalable != null && this.gizmo.press(this.origin, this.direction, scalable))
            {
                this.selectArmed = false;

                if (this.gizmo.isDragging())
                {
                    this.session.beginEdit();
                }
            }
            else
            {
                this.selectArmed = true;
            }
        }

        if (this.leftDown && this.gizmo.isDragging() && scalable != null)
        {
            this.session.replace(index, this.gizmo.drag(this.origin, this.direction, scalable));
        }

        if (!released)
        {
            return;
        }

        this.gizmo.release();
        this.session.endEdit();

        if (this.selectArmed)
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

        this.selectArmed = false;
    }

    private void tickRight(MinecraftClient mc, boolean down, boolean released)
    {
        boolean sneaking = mc.player.isSneaking();
        boolean paint = this.session.getTool() == StructurePickerSession.Tool.BLOCK;

        if (paint && down && !sneaking && this.target != null)
        {
            this.session.paint(this.target);
        }

        if (!released)
        {
            return;
        }

        if (sneaking && !this.session.hasInProgress())
        {
            UIStructurePickerPanel.open();

            return;
        }

        if (paint)
        {
            this.session.finishStroke();
        }
        else if (this.target != null)
        {
            if (this.session.getFirstCorner() == null)
            {
                this.session.beginBox(this.target);
            }
            else
            {
                this.session.finishBox(this.target);
            }
        }
    }
}
