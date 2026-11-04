package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.vertex.PoseStack;

public class FormRenderingContext
{
    public FormRenderType type;
    public IEntity entity;
    public PoseStack stack;
    public int light;
    public int overlay;
    public float transition;
    public float animationTick = Float.NaN;
    public float previewTick = Float.NaN;
    public final Camera camera = new Camera();
    public StencilMap stencilMap;
    public boolean ui;
    /** Children are being flattened into a framebuffer, rather than drawn into the inventory target. */
    public boolean framebufferContent;
    public int color;
    public boolean modelRenderer;
    public boolean captureAlbedo;
    /**
     * F7 / world-preview gizmos: orbit stack still has {@code camera.view}, but look-at
     * content (Framebuffer camera-content, etc.) must match the live world ENTITY draw.
     */
    public boolean matchWorldLookAt;

    public FormRenderingContext()
    {}

    public FormRenderingContext set(FormRenderType type, IEntity entity, PoseStack stack, int light, int overlay, float transition)
    {
        this.type = type == null ? FormRenderType.ENTITY : type;
        this.entity = entity;
        this.stack = stack;
        this.light = light;
        this.overlay = overlay;
        this.transition = transition;
        this.animationTick = Float.NaN;
        this.previewTick = Float.NaN;
        this.stencilMap = null;
        this.ui = entity != null && entity.isRenderingInUI();
        this.framebufferContent = false;
        this.captureAlbedo = false;
        this.color = 0xffffffff;
        this.modelRenderer = false;
        this.matchWorldLookAt = false;

        return this;
    }

    public FormRenderingContext animationTick(float tick)
    {
        this.animationTick = tick;

        return this;
    }

    public FormRenderingContext previewTick(float tick)
    {
        this.previewTick = tick;

        return this;
    }

    public FormRenderingContext camera(Camera camera)
    {
        this.camera.copy(camera);
        this.camera.updateView();

        return this;
    }

    public FormRenderingContext camera(net.minecraft.client.Camera camera)
    {
        this.camera.position.set(camera.position().x, camera.position().y, camera.position().z);
        this.camera.rotation.set(MathUtils.toRad(-camera.xRot()), MathUtils.toRad(camera.yRot()), 0F);
        this.camera.fov = MathUtils.toRad(Minecraft.getInstance().options.fov().get());
        this.camera.view.identity().rotate(camera.rotation());

        return this;
    }

    public FormRenderingContext stencilMap(StencilMap stencilMap)
    {
        this.stencilMap = stencilMap;

        return this;
    }

    public FormRenderingContext inUI()
    {
        this.ui = true;

        return this;
    }

    public FormRenderingContext color(int color)
    {
        this.color = color;

        return this;
    }

    public FormRenderingContext modelRenderer()
    {
        this.modelRenderer = true;

        return this;
    }

    public FormRenderingContext matchWorldLookAt()
    {
        this.matchWorldLookAt = true;

        return this;
    }

    public float getTransition()
    {
        return this.transition;
    }

    public boolean isPicking()
    {
        return this.stencilMap != null;
    }

    public int getPickingIndex()
    {
        return this.stencilMap == null ? -1 : this.stencilMap.objectIndex;
    }
}
