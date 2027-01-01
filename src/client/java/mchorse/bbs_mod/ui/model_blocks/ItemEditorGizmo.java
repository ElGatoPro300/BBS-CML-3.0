package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Captures the item adapter's placement and hosts the shared gizmo in that coordinate frame. */
public final class ItemEditorGizmo implements GizmoViewport
{
    private final UIItemEditorPreview preview;
    private final Camera camera = new Camera();
    private final Matrix4f parent = new Matrix4f();
    private final Area cornerArea = new Area();
    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final GizmoInteraction interaction = new GizmoInteraction(this);
    private UIPropTransform editor;
    private boolean captured;
    private boolean corner;

    public static void capture(ItemStack stack, ItemDisplayContext mode, Transform transform, PoseStack matrices)
    {
        if (!BBSRendering.isIrisShadowPass() && UIScreen.getCurrentMenu() instanceof UIModelBlockEditorMenu menu)
        {
            menu.captureItemGizmo(stack, mode, transform, matrices);
        }
    }

    public ItemEditorGizmo(UIItemEditorPreview preview)
    {
        this.preview = preview;
    }

    public void select(UIPropTransform editor)
    {
        this.interaction.stop();
        this.editor = editor;
        this.captured = false;
        this.stencil.clearPicking();

        if (editor != null)
        {
            editor.hotkeyDrag(this::buildDrag);
        }
    }

    public void beginFrame()
    {
        this.captured = false;
    }

    public void capture(Transform transform, PoseStack matrices, boolean inventory, boolean firstPerson, UIContext context)
    {
        if (this.editor == null || this.editor.getTransform() != transform)
        {
            return;
        }

        this.parent.set(RenderSystem.getModelViewMatrixCopy()).mul(matrices.last().pose());
        this.camera.position.set(0D, 0D, 0D);
        this.camera.view.identity();
        this.camera.projection.set(BBSRendering.getProjectionMatrix());
        this.corner = firstPerson;

        if (inventory)
        {
            Area area = this.preview.getViewport();
            Matrix4f crop = new Matrix4f().translation(
                (context.menu.width - 2F * area.x - area.w) / area.w,
                (2F * area.y + area.h - context.menu.height) / area.h, 0F);

            crop.scale(context.menu.width / (float) area.w, context.menu.height / (float) area.h, 1F);
            crop.mul(this.camera.projection, this.camera.projection);
            this.normalizeInventoryFrame();
        }
        else if (this.corner)
        {
            /* A separate, fixed interaction frame keeps the hand pivot on screen. */
            this.parent.set(MatrixStackUtils.stripScale(this.parent)).setTranslation(0F, 0F, -5F);
            /* The engine projection above is already reverse-Z; keep this override consistent with it. */
            DepthConvention.ortho(this.camera.projection, -2F, 2F, -2F, 2F, 0.1F, 100F);
        }

        this.captured = true;
    }

    /**
     * Captures the selected hotbar slot's screen-space placement for inventory mode.
     * In 1.21.11, DrawContext.drawItem defers special item rendering into an offscreen atlas
     * after UI elements finish, so ModelBlockItemRenderer cannot supply the screen-space frame.
     */
    public void captureInventory(float slotCenterX, float slotBottomY, float slotScale, UIContext context)
    {
        if (this.editor == null)
        {
            return;
        }

        Area area = this.preview.getViewport();

        this.parent.identity()
            .translate(slotCenterX, slotBottomY, 0F)
            .scale(16F * slotScale, -16F * slotScale, 16F * slotScale);
        this.camera.position.set(0D, 0D, 0D);
        this.camera.view.identity();
        DepthConvention.ortho(this.camera.projection, 0F, context.menu.width, context.menu.height, 0F, -3000F, 3000F);
        this.corner = false;

        Matrix4f crop = new Matrix4f().translation(
            (context.menu.width - 2F * area.x - area.w) / area.w,
            (2F * area.y + area.h - context.menu.height) / area.h, 0F);

        crop.scale(context.menu.width / (float) area.w, context.menu.height / (float) area.h, 1F);
        crop.mul(this.camera.projection, this.camera.projection);
        this.normalizeInventoryFrame();
        this.captured = true;
    }

    private void normalizeInventoryFrame()
    {
        /* GUI Y points down and its eye is not at the item. Convert both matrices together
         * so screen pixels stay identical while rotation uses a conventional camera frame. */
        Matrix4f up = new Matrix4f().scaling(1F, -1F, 1F);

        up.mul(this.parent, this.parent);
        this.camera.projection.mul(up);

        Matrix4f eye = new Matrix4f().translation(-this.parent.m30(), -this.parent.m31(), -this.parent.m32() - 1000F);

        eye.mul(this.parent, this.parent);
        this.camera.projection.mul(eye.invert());
    }

    private Matrix4f placement()
    {
        Matrix4f placement = new Matrix4f(this.parent).mul(this.editor.getTransform().createMatrix());

        if (this.corner)
        {
            placement.setTranslation(0F, 0F, -5F);
        }

        return placement;
    }

    public void render(UIContext context)
    {
        if (!this.captured || this.editor == null || !UIBaseMenu.shouldRenderAxes())
        {
            this.stencil.clearPicking();

            return;
        }

        Area area = this.getGizmoArea();
        PoseStack matrices = new PoseStack();
        Matrix4f projection = new Matrix4f(BBSRendering.getProjectionMatrix());
        int[] viewport = UIUtils.currentViewport();
        int previousDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        if (this.corner)
        {
            area.render(context.batcher, 0x880C0D12);
        }

        MatrixStackUtils.multiply(matrices, this.placement());
        Gizmo.INSTANCE.reorientForSpace(matrices, this.editor.getSpace(), this.camera.view, new Matrix3f());
        Gizmo.INSTANCE.setViewportHeight(this.corner ? area.h * (4F / 3F) : area.h);
        context.batcher.flush();
        RenderSystem.getModelViewStack().pushMatrix().identity();

        try
        {
            BBSRendering.setProjectionMatrix(this.camera.projection, ProjectionType.PERSPECTIVE);
            context.batcher.clip(area, context);
            UIUtils.viewportArea(area);
            GlStateManager._disableDepthTest();
            Gizmo.INSTANCE.render(matrices);
            context.batcher.unclip(context);

            if (area.isInside(context))
            {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                this.stencil.setup(Link.bbs("item_editor_gizmo"));
                this.stencil.resizeGUI(area.w, area.h);
                this.stencil.apply();
                Gizmo.INSTANCE.renderStencil(matrices);
                this.stencil.pickGUI(context, area, BBSSettings.gizmoHoverTolerance.get(), Gizmo.STENCIL_MAX);
                this.stencil.unbind();
            }
            else
            {
                this.stencil.clearPicking();
            }
        }
        finally
        {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDrawFbo);
            UIUtils.restoreViewport(viewport);
            BBSRendering.setProjectionMatrix(projection, ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().popMatrix();
            if (scissor)
            {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
            else
            {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }

            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11.GL_ALWAYS);
        }

        this.interaction.update(context);
        this.interaction.renderSphereHighlight(context);
        this.interaction.renderReadout(context);
    }

    public boolean mouseClicked(UIContext context)
    {
        return this.captured && this.getGizmoArea().isInside(context) && this.interaction.mouseClicked(context);
    }

    public boolean mouseReleased(UIContext context)
    {
        return this.interaction.mouseReleased(context);
    }

    public void stop()
    {
        this.interaction.stop();
        this.stencil.clearPicking();
        this.captured = false;
    }

    public GizmoDrag buildDrag()
    {
        if (!this.captured || this.editor == null)
        {
            return null;
        }

        Transform transform = this.editor.getTransform();
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(this.camera, this.getGizmoArea());

        if (drag != null)
        {
            drag.setJacobian(GizmoDrag.computeTranslateJacobian(transform,
                () -> new Matrix4f(this.parent).mul(transform.createMatrix()).getTranslation(new Vector3f())));
            drag.setRotateAxes(GizmoDrag.computeRotateAxes(transform,
                () -> MatrixStackUtils.stripScale(new Matrix4f(this.parent).mul(transform.createMatrix()))));
            drag.setFrameAxes(new Matrix4f(this.parent).mul(transform.createMatrix()), this.parent);
        }

        return drag;
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.stencil;
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.camera.projection;
    }

    @Override
    public Area getGizmoArea()
    {
        if (this.corner)
        {
            Area view = this.preview.getViewport();
            int size = Math.max(1, Math.min(140, Math.min(view.w, view.h) - 20));

            this.cornerArea.set(view.ex() - size - 10, view.y + 10, size, size);

            return this.cornerArea;
        }

        return this.preview.getViewport();
    }

    @Override
    public Area getFreeArea()
    {
        return this.preview.getViewport();
    }

    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        GizmoDrag drag = this.buildDrag();

        return drag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.editor, drag);
    }

    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {}
}
