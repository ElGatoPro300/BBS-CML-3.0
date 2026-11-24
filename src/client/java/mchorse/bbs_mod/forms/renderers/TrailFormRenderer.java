package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class TrailFormRenderer extends FormRenderer<TrailForm> implements ITickable
{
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

        MatrixStack stack = context.stack;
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

        BBSModClient.getTextures().bindTexture(this.form.texture.get());

        stack.push();

        Matrix4f m = stack.peek().getPositionMatrix();

        m.set(RenderSystem.getModelViewMatrix()).invert();
        m.mul(new Matrix4f(camInverse).invert());

        BuiltBuffer built = this.buildRibbon(m, trails, baseX, baseY, baseZ, current, length, this.form.loop.get());

        if (built != null)
        {
            RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableBlend();
            BufferRenderer.drawWithGlobalProgram(built);
            RenderSystem.enableDepthTest();
        }

        stack.pop();
    }

    private void renderPreviewAxis(MatrixStack stack)
    {
        float scale = BBSSettings.axesScale.get();
        float axisSize = 1F;
        float axisOffset = 0.01F * scale;
        float outlineSize = 1.01F;
        float outlineOffset = 0.02F * scale;

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        Draw.fillBox(builder, stack, -outlineOffset, -outlineSize, -outlineOffset, outlineOffset, outlineSize, outlineOffset, 0F, 0F, 0F);
        Draw.fillBox(builder, stack, -axisOffset, -axisSize, -axisOffset, axisOffset, axisSize, axisOffset, 0F, 1F, 0F);

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableDepthTest();

        BufferRenderer.drawWithGlobalProgram(builder.end());

        RenderSystem.enableDepthTest();
    }

    private Trail sampleTrail(MatrixStack stack, Matrix4f camInverse, double baseX, double baseY, double baseZ, float current)
    {
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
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

    private BuiltBuffer buildRibbon(Matrix4f m, ArrayDeque<Trail> trails, double baseX, double baseY, double baseZ, float current, float length, boolean loop)
    {
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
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

        return builder.endNullable();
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

        builder.vertex(m, x1, y1, z1).texture(u1, 0F).color(-1);
        builder.vertex(m, x2, y2, z2).texture(u1, 1F).color(-1);
        builder.vertex(m, x3, y3, z3).texture(u2, 1F).color(-1);
        builder.vertex(m, x4, y4, z4).texture(u2, 0F).color(-1);

        /* Other side */
        builder.vertex(m, x4, y4, z4).texture(u2, 0F).color(-1);
        builder.vertex(m, x3, y3, z3).texture(u2, 1F).color(-1);
        builder.vertex(m, x2, y2, z2).texture(u1, 1F).color(-1);
        builder.vertex(m, x1, y1, z1).texture(u1, 0F).color(-1);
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
