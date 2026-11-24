package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;

/**
 * Manages 3D world-space model-block ray picking, bounding-box overlays,
 * stencil gizmo rendering, and gizmo interaction for {@link UIModelBlockPanel}.
 */
final class ModelBlockWorldOverlay
{
    private final UIModelBlockPanel panel;
    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final StencilMap stencilMap = new StencilMap();
    private final GizmoInteraction gizmo;

    private final Matrix4f lastProjection = new Matrix4f();
    private final Matrix4f lastView = new Matrix4f();
    private final Matrix4f gizmoPlacement = new Matrix4f();
    private final Matrix4f gizmoComposed = new Matrix4f();
    private boolean hasGizmoPlacement;

    private final Vector3f mouseDirection = new Vector3f();
    private ModelBlockEntity hovered;
    private WorldRenderContext worldRenderContext;

    ModelBlockWorldOverlay(UIModelBlockPanel panel)
    {
        this.panel = panel;
        this.gizmo = new GizmoInteraction(panel);
    }

    StencilFormFramebuffer getStencil()
    {
        return this.stencil;
    }

    Matrix4f getLastProjection()
    {
        return this.lastProjection;
    }

    Matrix4f getLastView()
    {
        return this.lastView;
    }

    Vector3f getMouseDirection()
    {
        return this.mouseDirection;
    }

    boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.panel.getModelBlock() == null || !this.panel.canUseGizmo())
        {
            return false;
        }

        GizmoDrag drag = new ModelBlockGizmoDrag(this.panel).build(this.panel.transform);

        return drag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.panel.transform, drag);
    }

    boolean mouseClicked(UIContext context)
    {
        if (this.panel.canUseGizmo() && (this.gizmo.mouseClickedHandle(context)
            || (!Window.isCtrlPressed() && !Window.isShiftPressed() && this.gizmo.mouseClickedSphere(context))))
        {
            return true;
        }

        if (this.hovered != null && context.mouseButton == 0 && BBSSettings.clickModelBlocks.get())
        {
            this.panel.fill(this.hovered, true);
        }

        return false;
    }

    void mouseReleased(UIContext context)
    {
        if (context.mouseButton == 0)
        {
            this.gizmo.mouseReleased(context);
            this.gizmo.stop();
        }
    }

    void renderPickingPreview(UIContext context)
    {
        if (this.worldRenderContext == null)
        {
            this.stencil.clearPicking();
            this.gizmo.stop();

            return;
        }

        if (this.panel.canUseGizmo() && this.hasGizmoPlacement)
        {
            this.applyGizmoPlacementToSingleton();
            this.renderStencil(context);

            this.gizmo.renderGizmo(context);
            this.gizmo.update(context);
            this.gizmo.renderSphereHighlight(context);

            if (this.stencil.hasPicked())
            {
                this.stencil.renderPreview(context, this.panel.getGizmoArea());
            }

            this.gizmo.renderReadout(context);
        }
        else
        {
            this.stencil.clearPicking();
            this.gizmo.stop();
            Gizmo.INSTANCE.setSphereHovered(false);
        }
    }

    void renderInWorld(WorldRenderContext context)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        this.worldRenderContext = context;
        this.lastProjection.set(BBSRendering.getProjectionMatrix());
        this.lastView.set(BBSRendering.getModelViewMatrix());
        if (context.matrices() != null)
        {
            this.lastView.mul(context.matrices().peek().getPositionMatrix());
        }

        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d pos = camera.getCameraPos();
        MinecraftClient mc = MinecraftClient.getInstance();
        double x = mc.mouse.getX();
        double y = mc.mouse.getY();

        this.mouseDirection.set(CameraUtils.getMouseDirection(
            this.lastProjection,
            this.lastView,
            (int) x, (int) y, 0, 0, mc.getWindow().getWidth(), mc.getWindow().getHeight()
        ));
        this.hovered = this.getClosestObject(new Vector3d(pos.x, pos.y, pos.z), this.mouseDirection);

        GlStateManager._enableDepthTest();

        ModelBlockEntity selected = this.panel.getModelBlock();

        for (ModelBlockEntity entity : this.panel.modelBlocks.getList())
        {
            BlockPos blockPos = entity.getPos();

            if (!this.panel.isEditing(entity))
            {
                context.matrices().push();
                context.matrices().translate(blockPos.getX() - pos.x, blockPos.getY() - pos.y, blockPos.getZ() - pos.z);

                if (this.hovered == entity || entity == selected)
                {
                    Draw.renderBox(context.matrices(), 0D, 0D, 0D, 1D, 1D, 1D, 0, 0.5F, 1F);
                }
                else
                {
                    Draw.renderBox(context.matrices(), 0D, 0D, 0D, 1D, 1D, 1D);
                }

                context.matrices().pop();
            }
        }

        if (this.panel.canUseGizmo())
        {
            this.captureGizmoPlacement(pos);
            this.applyGizmoPlacementToSingleton();
        }
        else
        {
            this.hasGizmoPlacement = false;
            Gizmo.INSTANCE.forgetPlacement();
        }

        GlStateManager._disableDepthTest();
    }

    private void renderStencil(UIContext context)
    {
        Area viewport = this.panel.getGizmoArea();

        if (!viewport.isInside(context) || this.panel.getModelBlock() == null || !this.hasGizmoPlacement)
        {
            this.stencil.clearPicking();

            return;
        }

        this.ensureStencilFramebuffer();

        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();

        this.stencilMap.setup();
        this.stencilMap.setIncrement(false);
        this.stencil.apply();

        MatrixStackUtils.cacheMatrices();
        BBSRendering.setProjectionMatrix(this.lastProjection, ProjectionType.PERSPECTIVE);

        MatrixStack stack = new MatrixStack();

        Gizmo.INSTANCE.setViewportHeight(viewport.h);
        MatrixStackUtils.multiply(stack, this.gizmoComposed);
        Gizmo.INSTANCE.reorientForSpace(stack, this.panel.transform.getSpace(), this.lastView, new Matrix3f());
        Gizmo.INSTANCE.renderStencil(stack);

        MatrixStackUtils.restoreMatrices();

        int x = (int) ((context.mouseX - viewport.x) / (float) viewport.w * mainTexture.width);
        int y = (int) ((1F - (context.mouseY - viewport.y) / (float) viewport.h) * mainTexture.height);
        int radius = Math.round(BBSSettings.gizmoHoverTolerance.get() * mainTexture.width / (float) viewport.w);

        this.stencil.pick(x, y, radius, Gizmo.STENCIL_MAX);
        this.stencil.unbind(this.stencilMap);
    }

    private void ensureStencilFramebuffer()
    {
        this.stencil.setup(Link.bbs("stencil_model_block"));

        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();
        int w = BBSRendering.getVideoWidth();
        int h = BBSRendering.getVideoHeight();

        if (mainTexture.width != w || mainTexture.height != h)
        {
            this.stencil.resize(w, h);
        }
    }

    private void captureGizmoPlacement(Vec3d cameraPos)
    {
        ModelBlockEntity block = this.panel.getModelBlock();
        BlockPos blockPos = block.getPos();
        Transform transform = block.getProperties().getTransform();
        double px = blockPos.getX() + 0.5D + transform.translate.x;
        double py = blockPos.getY() + transform.translate.y;
        double pz = blockPos.getZ() + 0.5D + transform.translate.z;

        MatrixStack gizmoStack = new MatrixStack();

        gizmoStack.translate(px - cameraPos.x, py - cameraPos.y, pz - cameraPos.z);
        gizmoStack.multiply(transform.createRotation());
        this.gizmoPlacement.set(gizmoStack.peek().getPositionMatrix());

        this.hasGizmoPlacement = true;
    }

    private void applyGizmoPlacementToSingleton()
    {
        if (!this.hasGizmoPlacement)
        {
            Gizmo.INSTANCE.forgetPlacement();

            return;
        }

        this.gizmoComposed.set(this.lastView).mul(this.gizmoPlacement);

        MatrixStack stack = new MatrixStack();

        MatrixStackUtils.multiply(stack, this.gizmoComposed);
        Gizmo.INSTANCE.setViewportHeight(this.panel.getGizmoArea().h);
        Gizmo.INSTANCE.reorientForSpace(stack, this.panel.transform.getSpace(), this.lastView, new Matrix3f());
        Gizmo.INSTANCE.captureVisual(stack);
    }

    private ModelBlockEntity getClosestObject(Vector3d finalPosition, Vector3f mouseDirection)
    {
        ModelBlockEntity closest = null;

        for (ModelBlockEntity object : this.panel.modelBlocks.getList())
        {
            AABB aabb = this.getHitbox(object);

            if (aabb.intersectsRay(finalPosition, mouseDirection))
            {
                if (closest == null)
                {
                    closest = object;
                }
                else
                {
                    AABB aabb2 = this.getHitbox(closest);

                    if (finalPosition.distanceSquared(aabb.x, aabb.y, aabb.z) < finalPosition.distanceSquared(aabb2.x, aabb2.y, aabb2.z))
                    {
                        closest = object;
                    }
                }
            }
        }

        return closest;
    }

    private AABB getHitbox(ModelBlockEntity closest)
    {
        BlockPos pos = closest.getPos();

        return new AABB(pos.getX(), pos.getY(), pos.getZ(), 1D, 1D, 1D);
    }
}
