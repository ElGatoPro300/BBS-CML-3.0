package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.utils.TrailSpline;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class TrailFormRenderer extends FormRenderer<TrailForm> implements ITickable
{
    /** How faint the end of a trail is taken to be, against the form. */
    private static final float TAIL = 0.1F;

    private static final RenderPipeline TRAIL_PIPELINE = BbsRenderPipelines.register(
        RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/trail"))
            .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/position_tex_color"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("minecraft", "core/position_tex_color"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withCull(false)
            .build()
    );

    private int tick;
    private final Map<FormRenderType, ArrayDeque<Trail>> record = new HashMap<>();

    static
    {
        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(TRAIL_PIPELINE, null);
        }
    }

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

        /* A shadow bake of an addon would add a sample of its own matrices to the record shared with the main draw */
        if (BBSRendering.isIrisShadowPass() || BBSRendering.isExternalShadowPass() || context.type == FormRenderType.ITEM_INVENTORY)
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
        Camera camera = context.camera;
        /* UI previews and earlier world passes may have replaced the shared inverse view. */
        Matrix4f camInverse = new Matrix4f(camera.view);
        double baseX = camera.position.x;
        double baseY = camera.position.y;
        double baseZ = camera.position.z;

        float current = (float) this.tick + context.transition;
        ArrayDeque<Trail> trails = this.record.computeIfAbsent(context.type, (k) -> new ArrayDeque<>());

        if (!this.form.paused.get())
        {
            trails.addLast(this.sampleTrail(context.posedMatrix(), camInverse, baseX, baseY, baseZ, current));
        }

        float length = this.form.length.get();
        boolean render = this.pruneAndCheckVisible(trails, current - length);

        if (!render || trails.size() <= 1 || !(length > 0.001D))
        {
            return;
        }

        Ribbon ribbon = this.computeRibbon(trails, baseX, baseY, baseZ, current, length, context.color);

        if (ribbon == null)
        {
            return;
        }

        Matrix4f m = new Matrix4f(BBSRendering.getModelViewMatrix()).invert().mul(new Matrix4f(camInverse).invert());
        Link texture = this.form.texture.get();
        boolean additive = this.form.additive.get();
        float alpha = new Color().set(context.color).a;
        /* The tail is fainter than the form */
        Runnable draw = () -> BBSModClient.getSoftTransparency().getFade().during(alpha * TAIL, () -> drawRibbon(ribbon, m, texture, additive));

        /* A trail is translucent: it is drawn back to front with the other translucent forms, sorted by its head (the newest sample) */
        if (!SoftFlatDraw.tryDeferTranslucent(alpha, context.ui, context.isPicking(), () -> SoftFlatDraw.eyeDistanceSq(stack), draw))
        {
            draw.run();
        }
    }

    private static void drawRibbon(Ribbon ribbon, Matrix4f m, Link texture, boolean additive)
    {
        MeshData built = ribbon.build(m);

        if (built == null)
        {
            return;
        }

        BBSModClient.getTextures().bindTexture(texture);

        try (RenderPassState state = new RenderPassState(); GlState.WriteScope writes = GlState.overrideWrites(!additive, null))
        {
            GlState._enableBlend();
            GlState._enableDepthTest();

            if (additive)
            {
                GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.SRC_ALPHA, BlendFactor.ONE);
            }
            else
            {
                GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO);
            }

            ImmediateDraw.draw(built, TRAIL_PIPELINE, true);
        }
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

        try (RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            GlState._disableDepthTest();
            Draw.flush(builder);
        }
    }

    private Trail sampleTrail(Matrix4f matrix, Matrix4f camInverse, double baseX, double baseY, double baseZ, float current)
    {
        Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(matrix);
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

    /** Computes the vertices of the ribbon from the samples and the current values of the form, apart from the draw so the draw can be queued. */
    private Ribbon computeRibbon(ArrayDeque<Trail> trails, double baseX, double baseY, double baseZ, float current, float maxLength, int overlayColor)
    {
        List<TrailSpline.RibbonPoint> raw = new ArrayList<>(trails.size());

        for (Trail trail : trails)
        {
            raw.add(new TrailSpline.RibbonPoint(
                trail.top.x, trail.top.y, trail.top.z,
                trail.bottom.x, trail.bottom.y, trail.bottom.z,
                trail.tick, trail.stop
            ));
        }

        List<TrailSpline.RibbonPoint> points = TrailSpline.buildPoints(raw, this.form.smoothness.get());

        if (points.size() < 2)
        {
            return null;
        }

        boolean loop = this.form.loop.get();
        boolean billboard = this.form.billboard.get();
        float startW = this.form.startWidth.get();
        float endW = this.form.endWidth.get();
        Color overlay = new Color().set(overlayColor);
        Color startCol = this.form.startColor.get().copy();
        Color endCol = this.form.endColor.get().copy();

        startCol.mul(overlay);
        endCol.mul(overlay);

        int count = points.size();
        float[] tx = new float[count];
        float[] ty = new float[count];
        float[] tz = new float[count];
        float[] bx = new float[count];
        float[] by = new float[count];
        float[] bz = new float[count];
        int[] colors = new int[count];
        float[] us = new float[count];
        float activeLength = maxLength;

        for (int i = 0; i < count; i++)
        {
            TrailSpline.RibbonPoint p = points.get(i);

            if (p.stop())
            {
                continue;
            }

            if (i == 0 || points.get(i - 1).stop())
            {
                activeLength = Math.max(0.001F, current - p.tick());
            }

            float age = MathUtils.clamp((current - p.tick()) / Math.max(0.001F, maxLength), 0F, 1F);
            float widthScale = Lerps.lerp(startW, endW, age);

            us[i] = loop ? p.tick() / maxLength : (current - p.tick()) / activeLength;
            colors[i] = lerpColor(startCol, endCol, age);

            double midX = (p.topX() + p.botX()) * 0.5D;
            double midY = (p.topY() + p.botY()) * 0.5D;
            double midZ = (p.topZ() + p.botZ()) * 0.5D;
            double halfX = (p.topX() - p.botX()) * 0.5D;
            double halfY = (p.topY() - p.botY()) * 0.5D;
            double halfZ = (p.topZ() - p.botZ()) * 0.5D;

            if (billboard)
            {
                double halfLen = Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ) * widthScale;
                Vector3f side = this.computeBillboardSide(points, i, midX, midY, midZ, baseX, baseY, baseZ);

                if (side != null)
                {
                    halfX = side.x * halfLen;
                    halfY = side.y * halfLen;
                    halfZ = side.z * halfLen;
                }
                else
                {
                    halfX *= widthScale;
                    halfY *= widthScale;
                    halfZ *= widthScale;
                }
            }
            else
            {
                halfX *= widthScale;
                halfY *= widthScale;
                halfZ *= widthScale;
            }

            tx[i] = (float) (midX + halfX - baseX);
            ty[i] = (float) (midY + halfY - baseY);
            tz[i] = (float) (midZ + halfZ - baseZ);
            bx[i] = (float) (midX - halfX - baseX);
            by[i] = (float) (midY - halfY - baseY);
            bz[i] = (float) (midZ - halfZ - baseZ);
        }

        boolean[] stops = new boolean[count];

        for (int i = 0; i < count; i++)
        {
            stops[i] = points.get(i).stop();
        }

        return new Ribbon(count, tx, ty, tz, bx, by, bz, us, colors, stops);
    }

    private Vector3f computeBillboardSide(List<TrailSpline.RibbonPoint> points, int index, double midX, double midY, double midZ, double camX, double camY, double camZ)
    {
        int prev = index > 0 && !points.get(index - 1).stop() ? index - 1 : index;
        int next = index + 1 < points.size() && !points.get(index + 1).stop() ? index + 1 : index;

        if (prev == next)
        {
            return null;
        }

        TrailSpline.RibbonPoint a = points.get(prev);
        TrailSpline.RibbonPoint b = points.get(next);
        float tanX = (float) (((b.topX() + b.botX()) - (a.topX() + a.botX())) * 0.5D);
        float tanY = (float) (((b.topY() + b.botY()) - (a.topY() + a.botY())) * 0.5D);
        float tanZ = (float) (((b.topZ() + b.botZ()) - (a.topZ() + a.botZ())) * 0.5D);
        float viewX = (float) (camX - midX);
        float viewY = (float) (camY - midY);
        float viewZ = (float) (camZ - midZ);
        Vector3f side = new Vector3f(tanX, tanY, tanZ).cross(viewX, viewY, viewZ);

        if (side.lengthSquared() < 1.0E-6F)
        {
            return null;
        }

        return side.normalize();
    }

    private static int lerpColor(Color start, Color end, float t)
    {
        int a = MathUtils.clamp((int) (Lerps.lerp(start.a, end.a, t) * 255F), 0, 255);
        int r = MathUtils.clamp((int) (Lerps.lerp(start.r, end.r, t) * 255F), 0, 255);
        int g = MathUtils.clamp((int) (Lerps.lerp(start.g, end.g, t) * 255F), 0, 255);
        int b = MathUtils.clamp((int) (Lerps.lerp(start.b, end.b, t) * 255F), 0, 255);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void emitDoubleSidedSegment(
        BufferBuilder builder,
        Matrix4f m,
        float x1,
        float y1,
        float z1,
        float x2,
        float y2,
        float z2,
        float u1,
        int c1,
        float x4,
        float y4,
        float z4,
        float x3,
        float y3,
        float z3,
        float u2,
        int c2
    )
    {
        builder.addVertex(m, x1, y1, z1).setUv(u1, 0F).setColor(c1);
        builder.addVertex(m, x2, y2, z2).setUv(u1, 1F).setColor(c1);
        builder.addVertex(m, x3, y3, z3).setUv(u2, 1F).setColor(c2);
        builder.addVertex(m, x4, y4, z4).setUv(u2, 0F).setColor(c2);

        /* Other side */
        builder.addVertex(m, x4, y4, z4).setUv(u2, 0F).setColor(c2);
        builder.addVertex(m, x3, y3, z3).setUv(u2, 1F).setColor(c2);
        builder.addVertex(m, x2, y2, z2).setUv(u1, 1F).setColor(c1);
        builder.addVertex(m, x1, y1, z1).setUv(u1, 0F).setColor(c1);
    }

    @Override
    public void tick(IEntity entity)
    {
        this.tick += 1;
    }

    /** The vertices of a ribbon, kept until it is drawn (at once, or when the soft queue is flushed). */
    private record Ribbon(int count, float[] tx, float[] ty, float[] tz, float[] bx, float[] by, float[] bz, float[] us, int[] colors, boolean[] stops)
    {
        public MeshData build(Matrix4f m)
        {
            BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

            for (int i = 1; i < this.count; i++)
            {
                if (this.stops[i] || this.stops[i - 1])
                {
                    continue;
                }

                emitDoubleSidedSegment(
                    builder, m,
                    this.tx[i], this.ty[i], this.tz[i], this.bx[i], this.by[i], this.bz[i], this.us[i], this.colors[i],
                    this.tx[i - 1], this.ty[i - 1], this.tz[i - 1], this.bx[i - 1], this.by[i - 1], this.bz[i - 1], this.us[i - 1], this.colors[i - 1]
                );
            }

            return builder.build();
        }
    }

    public static class Trail
    {
        public float tick;
        public Vector3d top;
        public Vector3d bottom;
        public boolean stop;
    }
}
