package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class TrailFormRenderer extends FormRenderer<TrailForm> implements ITickable
{
    private static final RenderPipeline TRAIL_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/trail"))
            .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/position_tex"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("minecraft", "core/position_tex"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withCull(false)
            .build()
    );

    private static RenderType trailLayer;

    private static RenderType getTrailLayer()
    {
        if (trailLayer == null)
        {
            trailLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_trail", TRAIL_PIPELINE);
        }

        return trailLayer;
    }

    private int tick;
    private final Map<FormRenderType, ArrayDeque<Trail>> record = new HashMap<>();

    public TrailFormRenderer(TrailForm form)
    {
        super(form);
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        Texture texture = context.render.getTextures().getTexture(this.form.texture.get());

        float min = Math.min(texture.width, texture.height);
        int ow = (x2 - x1) - 4;
        int oh = (y2 - y1) - 4;

        int w = (int) ((texture.width / min) * ow);
        int h = (int) ((texture.height / min) * ow);

        int x = x1 + (ow - w) / 2 + 2;
        int y = y1 + (oh - h) / 2 + 2;

        context.batcher.fullTexturedBox(texture, x, y, w, h);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        super.render3D(context);

        if (BBSRendering.isIrisShadowPass() || context.type == FormRenderType.ITEM_INVENTORY)
        {
            return;
        }

        if (context.modelRenderer || context.ui)
        {
            this.renderPreviewAxis(context.stack);

            return;
        }

        if (!BBSRendering.isRenderingWorld())
        {
            return;
        }

        PoseStack stack = context.stack;
        Matrix4f camInverse = new Matrix4f(InverseView.get());
        Camera camera = context.camera;
        double baseX = camera.position.x;
        double baseY = camera.position.y;
        double baseZ = camera.position.z;

        float current = (float) this.tick + context.transition;
        ArrayDeque<Trail> trails = this.record.computeIfAbsent(context.type, (k) -> new ArrayDeque<>());

        if (!this.form.paused.get())
        {
            trails.addLast(this.sampleTrail(stack, camInverse, baseX, baseY, baseZ, current));
        }

        float length = this.form.length.get();
        boolean render = this.pruneAndCheckVisible(trails, current - length);

        if (!render || trails.size() <= 1 || !(length > 0.001D))
        {
            return;
        }

        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), stack, context.isPicking());

        BBSModClient.getTextures().bindTexture(this.form.texture.get());

        stack.pushPose();

        Matrix4f m = stack.last().pose();

        m.set(RenderSystem.getModelViewMatrixCopy()).invert();
        m.mul(new Matrix4f(camInverse).invert());

        colors.run(() -> this.drawRibbon(m, trails, baseX, baseY, baseZ, current, length, this.form.loop.get()));

        stack.popPose();
    }

    private void renderPreviewAxis(PoseStack stack)
    {
        float scale = BBSSettings.axesScale.get();
        float axisSize = 1F;
        float axisOffset = 0.01F * scale;
        float outlineSize = 1.01F;
        float outlineOffset = 0.02F * scale;

        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.fillBox(builder, stack, -outlineOffset, -outlineSize, -outlineOffset, outlineOffset, outlineSize, outlineOffset, 0F, 0F, 0F);
        Draw.fillBox(builder, stack, -axisOffset, -axisSize, -axisOffset, axisOffset, axisSize, axisOffset, 0F, 1F, 0F);

        GlStateManager._disableDepthTest();
        Draw.flush(builder);
        GlStateManager._enableDepthTest();
    }

    private Trail sampleTrail(PoseStack stack, Matrix4f camInverse, double baseX, double baseY, double baseZ, float current)
    {
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(stack.last().pose());
        Vector4f top = new Vector4f(0F, 1F, 0F, 1F);
        Vector4f bottom = new Vector4f(0F, -1F, 0F, 1F);

        modelView.transform(top);
        modelView.transform(bottom);
        camInverse.transform(top);
        camInverse.transform(bottom);

        top.mul(1F / top.w);
        bottom.mul(1F / bottom.w);

        Trail sample = new Trail();

        sample.tick = current;
        sample.top = new Vector3d(top.x + baseX, top.y + baseY, top.z + baseZ);
        sample.bottom = new Vector3d(bottom.x + baseX, bottom.y + baseY, bottom.z + baseZ);
        sample.stop = new Vector3f(top.x - bottom.x, top.y - bottom.y, top.z - bottom.z).lengthSquared() < 1.0E-4D;

        return sample;
    }

    private boolean pruneAndCheckVisible(ArrayDeque<Trail> trails, float end)
    {
        Iterator<Trail> it = trails.iterator();
        boolean render = false;
        boolean lastStop = true;

        while (it.hasNext())
        {
            Trail trail = it.next();

            if (trail.tick < end)
            {
                it.remove();
            }
            else
            {
                render |= !trail.stop && !lastStop;
                lastStop = trail.stop;
            }
        }

        return render;
    }

    private void drawRibbon(Matrix4f m, ArrayDeque<Trail> trails, double baseX, double baseY, double baseZ, float current, float length, boolean loop)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
        Trail last = null;

        for (Trail trail : trails)
        {
            if (last != null && !last.stop && !trail.stop)
            {
                float u1 = loop ? trail.tick / length : (current - trail.tick) / length;
                float u2 = loop ? last.tick / length : (current - last.tick) / length;

                this.emitDoubleSidedSegment(builder, m, trail, last, baseX, baseY, baseZ, u1, u2);
            }
            else
            {
                length = current - trail.tick;
            }

            last = trail;
        }

        Draw.flush(builder, getTrailLayer());
    }

    private void emitDoubleSidedSegment(BufferBuilder builder, Matrix4f m, Trail trail, Trail last, double baseX, double baseY, double baseZ, float u1, float u2)
    {
        float x1 = (float) (trail.top.x - baseX);
        float x2 = (float) (trail.bottom.x - baseX);
        float x3 = (float) (last.bottom.x - baseX);
        float x4 = (float) (last.top.x - baseX);

        float y1 = (float) (trail.top.y - baseY);
        float y2 = (float) (trail.bottom.y - baseY);
        float y3 = (float) (last.bottom.y - baseY);
        float y4 = (float) (last.top.y - baseY);

        float z1 = (float) (trail.top.z - baseZ);
        float z2 = (float) (trail.bottom.z - baseZ);
        float z3 = (float) (last.bottom.z - baseZ);
        float z4 = (float) (last.top.z - baseZ);

        builder.addVertex(m, x1, y1, z1).setUv(u1, 0F);
        builder.addVertex(m, x2, y2, z2).setUv(u1, 1F);
        builder.addVertex(m, x3, y3, z3).setUv(u2, 1F);
        builder.addVertex(m, x4, y4, z4).setUv(u2, 0F);

        /* Other side */
        builder.addVertex(m, x4, y4, z4).setUv(u2, 0F);
        builder.addVertex(m, x3, y3, z3).setUv(u2, 1F);
        builder.addVertex(m, x2, y2, z2).setUv(u1, 1F);
        builder.addVertex(m, x1, y1, z1).setUv(u1, 0F);
    }

    @Override
    public void tick(IEntity entity)
    {
        this.tick += 1;
    }

    public static class Trail
    {
        public float tick;
        public Vector3d top;
        public Vector3d bottom;
        public boolean stop;
    }
}
