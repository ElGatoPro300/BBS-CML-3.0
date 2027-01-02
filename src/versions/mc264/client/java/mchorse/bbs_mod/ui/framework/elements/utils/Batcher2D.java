package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GuiQuadMesh;
import mchorse.bbs_mod.graphics.GuiShadowMesh;
import mchorse.bbs_mod.graphics.GuiTextMesh;
import mchorse.bbs_mod.graphics.GuiTriangleMesh;
import mchorse.bbs_mod.graphics.GuiTriangleStripMesh;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.PickerPreviewRenderState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.platform.GuiFill;
import mchorse.bbs_mod.text.RtlAwtTextRenderer;
import mchorse.bbs_mod.text.RtlFontManager;
import mchorse.bbs_mod.text.RtlTextEngine;
import mchorse.bbs_mod.text.render.StyledTextArt;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreenScale;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * 2D immediate-mode UI drawing rewritten for 1.21.11.
 */
public class Batcher2D
{
    private static final BlendFunction BLEND = BlendFunction.TRANSLUCENT;

    private static final RenderPipeline GUI_QUADS = BbsRenderPipelines.register(
        guiColorBuilder("gui_color_quads", VertexFormat.Mode.QUADS).build()
    );

    private static final RenderPipeline GUI_TRIANGLES = BbsRenderPipelines.register(
        guiColorBuilder("gui_color_triangles", VertexFormat.Mode.TRIANGLES).build()
    );

    private static final RenderPipeline GUI_TRIANGLE_FAN = BbsRenderPipelines.register(
        guiColorBuilder("gui_color_triangle_fan", VertexFormat.Mode.TRIANGLE_FAN).build()
    );

    private static RenderType guiQuadsLayer;
    private static RenderType guiTrianglesLayer;
    private static RenderType guiTriangleFanLayer;

    private static FontRenderer fontRenderer = new FontRenderer();
    private static FontRenderer vanillaFontRenderer = new FontRenderer();

    private Runnable flushAction;
    private GuiGraphicsExtractor context;
    private FontRenderer font;
    private float opacity = 1F;

    private static RenderPipeline.Builder guiColorBuilder(String name, VertexFormat.Mode mode)
    {
        return RenderPipeline.builder(BbsRenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/" + name))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(mode)
            .withColorTargetState(new ColorTargetState(BLEND))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false);
    }

    private static RenderType layer(RenderPipeline pipeline, String name, RenderType cached)
    {
        if (cached != null)
        {
            return cached;
        }

        return RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_" + name, pipeline);
    }

    private static RenderType getQuadsLayer()
    {
        return guiQuadsLayer = layer(GUI_QUADS, "gui_color_quads", guiQuadsLayer);
    }

    private static RenderType getTrianglesLayer()
    {
        return guiTrianglesLayer = layer(GUI_TRIANGLES, "gui_color_triangles", guiTrianglesLayer);
    }

    private static RenderType getTriangleFanLayer()
    {
        return guiTriangleFanLayer = layer(GUI_TRIANGLE_FAN, "gui_color_triangle_fan", guiTriangleFanLayer);
    }

    private static void flush(BufferBuilder builder, RenderType renderLayer)
    {
        MeshData built = builder.build();

        if (built != null)
        {
            ImmediateDraw.draw(built, RenderPipelineUtils.pipeline(renderLayer));
        }
    }

    public static FontRenderer getDefaultTextRenderer()
    {
        /* The font chosen in the settings draws the whole UI; the game's own one when there is none or it is missing */
        String font = BBSSettings.uiFont == null ? "" : BBSSettings.uiFont.get();
        Font renderer = null;

        if (!font.isBlank() && BBSModClient.getFonts() != null)
        {
            renderer = BBSModClient.getFonts().getTextRenderer(font, BBSSettings.uiFontSize.get());
        }

        fontRenderer.setRenderer(renderer != null ? renderer : Minecraft.getInstance().font);

        return fontRenderer;
    }

    /**
     * Minecraft's default font - used for subtitles and other in-world HUD that must not follow the
     * custom BBS UI font setting.
     */
    public static FontRenderer getVanillaTextRenderer()
    {
        vanillaFontRenderer.setRenderer(Minecraft.getInstance().font);

        return vanillaFontRenderer;
    }

    public Batcher2D(GuiGraphicsExtractor context)
    {
        this.context = context;
        this.font = Batcher2D.getDefaultTextRenderer();
    }

    public void setFlushAction(Runnable flushAction)
    {
        this.flushAction = flushAction;
    }

    public GuiGraphicsExtractor getContext()
    {
        return this.context;
    }

    public void setContext(GuiGraphicsExtractor context)
    {
        this.context = context;
    }

    public void drawQuadMesh(GuiQuadMesh mesh)
    {
        if (mesh == null || mesh.isEmpty() || this.opacity <= 0F)
        {
            return;
        }

        ScreenRectangle scissor = this.context.scissorStack.peek();
        ScreenRectangle bounds = mesh.computeBounds(scissor);

        if (bounds == null)
        {
            return;
        }

        int[] colors = mesh.colors();
        if (this.opacity < 1F)
        {
            colors = colors.clone();
            for (int i = 0; i < mesh.count(); i++)
            {
                colors[i] = this.applyOpacity(colors[i]);
            }
        }
        this.context.guiRenderState.addGuiElement(new GuiQuadMesh.State(
            BbsRenderPipelines.GUI, TextureSetup.noTexture(),
            mesh.xs(), mesh.ys(), colors, mesh.count(),
            scissor, bounds));
    }

    public void drawTriangleStripMesh(GuiTriangleStripMesh mesh)
    {
        this.drawTriangleMesh(mesh);
    }

    public void drawTriangleMesh(GuiTriangleMesh mesh)
    {
        if (mesh == null || mesh.isEmpty() || this.opacity <= 0F)
        {
            return;
        }

        Matrix3x2fc matrix = this.context.pose();
        ScreenRectangle scissor = this.context.scissorStack.peek();
        ScreenRectangle bounds = mesh.computeBounds(matrix, scissor);

        if (bounds == null)
        {
            return;
        }

        int[] colors = mesh.colors();

        if (this.opacity < 1F)
        {
            colors = colors.clone();

            for (int i = 0; i < mesh.count(); i++)
            {
                colors[i] = this.applyOpacity(colors[i]);
            }
        }

        this.context.guiRenderState.addGuiElement(new GuiTriangleMesh.State(
            BbsRenderPipelines.GUI, TextureSetup.noTexture(),
            MatrixStackUtils.guiDrawMatrix(matrix),
            mesh.xs(), mesh.ys(), colors, mesh.count(), mesh.isStrip(),
            scissor, bounds));
    }

    public OpacityScope opacity(float multiplier)
    {
        return new OpacityScope(Float.isFinite(multiplier) ? Math.max(0F, Math.min(1F, multiplier)) : 0F);
    }

    private int applyOpacity(int color)
    {
        return (color & Colors.RGB) | ((int) ((color >>> 24) * this.opacity) << 24);
    }

    public final class OpacityScope implements AutoCloseable
    {
        private final float previous = Batcher2D.this.opacity;
        private boolean closed;

        private OpacityScope(float multiplier)
        {
            Batcher2D.this.opacity *= multiplier;
        }

        @Override
        public void close()
        {
            if (!this.closed)
            {
                Batcher2D.this.opacity = this.previous;
                this.closed = true;
            }
        }
    }

    public void newRootLayer()
    {
        this.context.nextStratum();
    }

    public FontRenderer getFont()
    {
        return this.font;
    }

    private Matrix3x2fc matrix()
    {
        return this.context.pose();
    }

    public float getOpacity()
    {
        return this.opacity;
    }

    public void setOpacity(float opacity)
    {
        this.opacity = Math.max(0F, Math.min(1F, opacity));
    }

    /* Screen space clipping */

    public void clip(Area area, UIContext context)
    {
        this.clip(area.x, area.y, area.w, area.h, context);
    }

    public void clip(int x, int y, int w, int h, UIContext context)
    {
        this.clip(context.globalX(x), context.globalY(y), w, h, context.menu.width, context.menu.height);
    }

    public void clip(int x, int y, int w, int h, int sw, int sh)
    {
        Matrix3x2fStack matrices = this.context.pose();

        matrices.pushMatrix();
        matrices.identity();
        this.context.enableScissor(x, y, x + w, y + h);
        matrices.popMatrix();
    }

    public void unclip(UIContext context)
    {
        this.unclip(context.menu.width, context.menu.height);
    }

    public void unclip(int sw, int sh)
    {
        this.context.disableScissor();
    }

    /* Solid rectangles */

    public void normalizedBox(float x1, float y1, float x2, float y2, int color)
    {
        float temp = x1;

        x1 = Math.min(x1, x2);
        x2 = Math.max(temp, x2);

        temp = y1;

        y1 = Math.min(y1, y2);
        y2 = Math.max(temp, y2);

        this.box(x1, y1, x2, y2, color);
    }

    public void box(float x1, float y1, float x2, float y2, int color)
    {
        this.box(x1, y1, x2 - x1, y2 - y1, color, color, color, color);
    }

    public void line(int x1, int y1, int x2, int y2, float width, int color)
    {
        this.line((float) x1, (float) y1, (float) x2, (float) y2, width, color);
    }

    public void line(float x1, float y1, float x2, float y2, float width, int color)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);

        if (len <= 0F)
        {
            return;
        }

        float half = width / 2F;
        float nx = -dy / len * half;
        float ny = dx / len * half;

        GuiQuadMesh mesh = new GuiQuadMesh();
        Matrix3x2fc matrix = this.matrix();

        mesh.addVertexWith2DPose(matrix, x1 - nx, y1 - ny).setColor(color);
        mesh.addVertexWith2DPose(matrix, x1 + nx, y1 + ny).setColor(color);
        mesh.addVertexWith2DPose(matrix, x2 + nx, y2 + ny).setColor(color);
        mesh.addVertexWith2DPose(matrix, x2 - nx, y2 - ny).setColor(color);

        this.drawQuadMesh(mesh);
    }

    public void box(float x, float y, float w, float h, int color1, int color2, int color3, int color4)
    {
        int x1 = (int) x;
        int y1 = (int) y;
        int x2 = (int) (x + w);
        int y2 = (int) (y + h);

        if (color1 == color2 && color1 == color3 && color1 == color4)
        {
            this.context.fill(x1, y1, x2, y2, this.applyOpacity(color1));
        }
        else if (color1 == color2 && color3 == color4)
        {
            this.context.fillGradient(x1, y1, x2, y2, this.applyOpacity(color1), this.applyOpacity(color3));
        }
        else
        {
            GuiQuadMesh mesh = new GuiQuadMesh();
            Matrix3x2fc matrix = this.matrix();

            this.fillRect(mesh, matrix, x, y, w, h, color1, color2, color3, color4);
            this.drawQuadMesh(mesh);
        }
    }

    public void fillRect(VertexConsumer builder, Matrix3x2fc matrix, float x, float y, float w, float h, int color1, int color2, int color3, int color4)
    {
        builder.addVertexWith2DPose(matrix, x, y).setColor(color1);
        builder.addVertexWith2DPose(matrix, x, y + h).setColor(color3);
        builder.addVertexWith2DPose(matrix, x + w, y + h).setColor(color4);
        builder.addVertexWith2DPose(matrix, x + w, y).setColor(color2);
    }

    public void bevelBox(int x1, int y1, int x2, int y2, int fill, boolean shadow, boolean border)
    {
        if (border)
        {
            this.box(x1, y1, x2, y2, Colors.A100);

            x1++;
            y1++;
            x2--;
            y2--;
        }

        this.box(x1, y1, x2, y2, fill);

        int light = Colors.lerp(fill, Colors.WHITE, 0.35F);

        this.box(x1, y1, x2, y1 + 1, light);
        this.box(x1, y1, x1 + 1, y2, light);

        if (shadow)
        {
            this.box(x1, y2 - 2, x2, y2, Colors.lerp(fill, Colors.A100, 0.4F));
        }
    }

    public void dropShadow(int left, int top, int right, int bottom, int offset, int opaque, int shadow)
    {
        if (offset <= 0)
        {
            return;
        }

        this.drawQuadMesh(GuiShadowMesh.rectangle(this.matrix(), left, top, right, bottom, offset, opaque, shadow));
    }

    /* Gradients */

    public void gradientHBox(float x1, float y1, float x2, float y2, int leftColor, int rightColor)
    {
        this.box(x1, y1, x2 - x1, y2 - y1, leftColor, rightColor, leftColor, rightColor);
    }

    public void gradientVBox(float x1, float y1, float x2, float y2, int topColor, int bottomColor)
    {
        this.box(x1, y1, x2 - x1, y2 - y1, topColor, topColor, bottomColor, bottomColor);
    }

    public void dropCircleShadow(int x, int y, int radius, int segments, int opaque, int shadow)
    {
        this.dropCircleShadow(x, y, radius, 0, segments, opaque, shadow);
    }

    public void dropCircleShadow(int x, int y, int radius, int offset, int segments, int opaque, int shadow)
    {
        /* Legacy callers use offset >= radius to request a center-to-edge gradient. */
        int inner = offset >= radius ? 0 : offset;
        this.drawQuadMesh(GuiShadowMesh.circle(this.matrix(), x, y, radius, inner, segments, opaque, shadow));
    }

    /* Outline methods */

    public void outlineCenter(float x, float y, float offset, int color)
    {
        this.outlineCenter(x, y, offset, color, 1);
    }

    public void outlineCenter(float x, float y, float offset, int color, int border)
    {
        this.outline(x - offset, y - offset, x + offset, y + offset, color, border);
    }

    public void outline(float x1, float y1, float x2, float y2, int color)
    {
        this.outline(x1, y1, x2, y2, color, 1);
    }

    public void outline(float x1, float y1, float x2, float y2, int color, int border)
    {
        this.box(x1, y1, x1 + border, y2, color);
        this.box(x2 - border, y1, x2, y2, color);
        this.box(x1 + border, y1, x2 - border, y1 + border, color);
        this.box(x1 + border, y2 - border, x2 - border, y2, color);
    }

    /* Icon */

    private static int darkenWhite(int color)
    {
        return (color & 0xFFFFFF) == 0xFFFFFF ? (color & 0xFF000000) : color;
    }

    public void icon(Icon icon, float x, float y)
    {
        this.icon(icon, Colors.WHITE, x, y);
    }

    public void icon(Icon icon, int color, float x, float y)
    {
        this.icon(icon, color, x, y, 0F, 0F);
    }

    public void icon(Icon icon, float x, float y, float ax, float ay)
    {
        this.icon(icon, Colors.WHITE, x, y, ax, ay);
    }

    public void icon(Icon icon, int color, float x, float y, float ax, float ay)
    {
        this.icon(icon, color, x, y, icon.w, icon.h, ax, ay);
    }

    public void icon(Icon icon, float x, float y, int w, int h)
    {
        this.icon(icon, Colors.WHITE, x, y, w, h, 0F, 0F);
    }

    public void icon(Icon icon, int color, float x, float y, int w, int h)
    {
        this.icon(icon, color, x, y, w, h, 0F, 0F);
    }

    public void icon(Icon icon, int color, float x, float y, int w, int h, float ax, float ay)
    {
        if (icon.texture == null)
        {
            return;
        }

        x -= w * ax;
        y -= h * ay;

        Texture texture = BBSModClient.getTextures().getTexture(icon.texture);

        if (UIScreenScale.isFractional() && BBSShaders.uiSharpBilinearGui != null)
        {
            this.sharpTexturedBox(texture, color, x, y, w, h, icon.x, icon.y, icon.x + icon.w, icon.y + icon.h, icon.textureW, icon.textureH);
        }
        else
        {
            this.texturedBox(texture, color, x, y, w, h, icon.x, icon.y, icon.x + icon.w, icon.y + icon.h, icon.textureW, icon.textureH);
        }
    }

    private void sharpTexturedBox(Texture texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        if (texture == null || textureW <= 0 || textureH <= 0 || w <= 0F || h <= 0F)
        {
            return;
        }

        Identifier id = AdoptedTexture.identifier(texture.id, textureW, textureH, true);

        if (id == null)
        {
            return;
        }

        if (Colors.getA(color) <= 0F)
        {
            color = Colors.opaque(color);
        }

        this.context.blit(BBSShaders.uiSharpBilinearGui, id,
            (int) x, (int) y, u1, v1, (int) w, (int) h,
            (int) (u2 - u1), (int) (v2 - v1), textureW, textureH, this.applyOpacity(color));
    }

    public void sizedIcon(Icon icon, int color, float x, float y, float width, float height)
    {
        if (icon.texture != null)
        {
            this.texturedBox(BBSModClient.getTextures().getTexture(icon.texture), color, x, y, width, height,
                icon.x, icon.y, icon.x + icon.w, icon.y + icon.h, icon.textureW, icon.textureH);
        }
    }

    public void iconArea(Icon icon, float x, float y, float w, float h)
    {
        this.iconArea(icon, Colors.WHITE, x, y, w, h);
    }

    public void iconArea(Icon icon, int color, float x, float y, float w, float h)
    {
        this.texturedArea(BBSModClient.getTextures().getTexture(icon.texture), color, x, y, w, h, icon.x, icon.y, icon.w, icon.h, icon.textureW, icon.textureH);
    }

    public void outlinedIcon(Icon icon, float x, float y, float ax, float ay)
    {
        this.outlinedIcon(icon, x, y, Colors.WHITE, ax, ay);
    }

    /**
     * Draw an icon with a black outline.
     */
    public void outlinedIcon(Icon icon, float x, float y, int color, float ax, float ay)
    {
        this.icon(icon, Colors.A100, x - 1, y, ax, ay);
        this.icon(icon, Colors.A100, x + 1, y, ax, ay);
        this.icon(icon, Colors.A100, x, y - 1, ax, ay);
        this.icon(icon, Colors.A100, x, y + 1, ax, ay);
        this.icon(icon, color, x, y, ax, ay);
    }

    /* Textured box */

    public void fullTexturedBox(Texture texture, float x, float y, float w, float h)
    {
        this.fullTexturedBox(texture, Colors.WHITE, x, y, w, h);
    }

    public void fullTexturedBox(Texture texture, int color, float x, float y, float w, float h)
    {
        this.texturedBox(texture, color, x, y, w, h, 0, 0, w, h, (int) w, (int) h);
    }

    public void texturedBox(Texture texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2)
    {
        this.texturedBox(texture, color, x, y, w, h, u1, v1, u2, v2, texture.width, texture.height);
    }

    public void texturedBox(Texture texture, int color, float x, float y, float w, float h, float u, float v)
    {
        this.texturedBox(texture, color, x, y, w, h, u, v, u + w, v + h, texture.width, texture.height);
    }

    public void texturedBox(Texture texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        Identifier id = AdoptedTexture.identifier(texture);

        if (id == null)
        {
            return;
        }

        if (Colors.getA(color) <= 0F)
        {
            color = Colors.opaque(color);
        }

        this.context.blit(BbsRenderPipelines.GUI_TEXTURED, id,
            (int) x, (int) y, u1, v1, (int) w, (int) h,
            (int) (u2 - u1), (int) (v2 - v1), textureW, textureH, this.applyOpacity(color));
    }

    public void texturedBox(GpuTextureView texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        this.texturedBox(texture, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH, false);
    }

    public void texturedBox(GpuTextureView texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH, boolean linear)
    {
        if (texture == null || texture.isClosed() || textureW <= 0 || textureH <= 0 || w <= 0F || h <= 0F)
        {
            return;
        }

        FilterMode filter = linear ? FilterMode.LINEAR : FilterMode.NEAREST;
        TextureSetup setup = TextureSetup.singleTexture(texture, RenderSystem.getSamplerCache().getSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, filter, filter, false));
        BlitRenderState state = new BlitRenderState(BbsRenderPipelines.GUI_TEXTURED,
            setup, new Matrix3x2f(this.context.pose()), (int) x, (int) y, (int) (x + w), (int) (y + h),
            u1 / textureW, u2 / textureW, v1 / textureH, v2 / textureH, this.applyOpacity(color), this.context.scissorStack.peek());

        if (state.bounds() != null)
        {
            this.context.guiRenderState.addGuiElement(state);
        }
    }

    public void texturedBox(int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        this.drawAdoptedGlTexture(texture, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH, false);
    }

    public void texturedBox(int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH, boolean linear)
    {
        this.drawAdoptedGlTexture(texture, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH, linear);
    }

    @Deprecated
    public void texturedBox(Supplier<GpuProgram> shader, int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        this.drawAdoptedGlTexture(texture, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH, false);
    }

    private void drawAdoptedGlTexture(int glId, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH, boolean linear)
    {
        Identifier id = AdoptedTexture.identifier(glId, textureW, textureH, linear);

        if (id == null)
        {
            TextureHandle handle = GpuTextureRegistry.getHandle(glId);
            GpuTextureView view = handle == null ? null : handle.textureView();

            if (view != null && !view.isClosed())
            {
                if (Colors.getA(color) <= 0F)
                {
                    color = Colors.opaque(color);
                }

                this.texturedBox(view, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH, linear);
            }

            return;
        }

        if (Colors.getA(color) <= 0F)
        {
            color = Colors.opaque(color);
        }

        this.context.blit(BbsRenderPipelines.GUI_TEXTURED, id,
            (int) x, (int) y, u1, v1, (int) w, (int) h,
            (int) (u2 - u1), (int) (v2 - v1), textureW, textureH, this.applyOpacity(color));
    }

    private void fillTexturedBox(BufferBuilder builder, Matrix3x2fc matrix, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        builder.addVertexWith2DPose(matrix, x, y + h).setUv(u1 / (float) textureW, v2 / (float) textureH).setColor(color);
        builder.addVertexWith2DPose(matrix, x + w, y + h).setUv(u2 / (float) textureW, v2 / (float) textureH).setColor(color);
        builder.addVertexWith2DPose(matrix, x + w, y).setUv(u2 / (float) textureW, v1 / (float) textureH).setColor(color);
        builder.addVertexWith2DPose(matrix, x, y + h).setUv(u1 / (float) textureW, v2 / (float) textureH).setColor(color);
        builder.addVertexWith2DPose(matrix, x + w, y).setUv(u2 / (float) textureW, v1 / (float) textureH).setColor(color);
        builder.addVertexWith2DPose(matrix, x, y).setUv(u1 / (float) textureW, v1 / (float) textureH).setColor(color);
    }

    /* Repeatable textured box */

    public void texturedArea(Texture texture, int color, float x, float y, float w, float h, float u, float v, float tileW, float tileH, int tw, int th)
    {
        if (!(w > 0F) || !(h > 0F) || !(tileW > 0F) || !(tileH > 0F))
        {
            return;
        }

        for (float dy = 0; dy < h; dy += tileH)
        {
            float ph = Math.min(tileH, h - dy);

            for (float dx = 0; dx < w; dx += tileW)
            {
                float pw = Math.min(tileW, w - dx);

                this.texturedBox(texture, color, x + dx, y + dy, pw, ph, u, v, u + pw, v + ph, tw, th);
            }
        }
    }

    /* Text with default font */

    public void text(String label, float x, float y, int color)
    {
        this.text(label, x, y, color, false);
    }

    public void flushDraw()
    {
        this.context.extractDeferredElements();
    }

    public void text(String label, float x, float y)
    {
        this.text(label, x, y, Colors.WHITE, false);
    }

    public void textShadow(String label, float x, float y)
    {
        this.text(label, x, y, Colors.WHITE, true);
    }

    public void textShadow(String label, float x, float y, int color)
    {
        this.text(label, x, y, color, true);
    }

    public void textShadow(FontRenderer font, String label, float x, float y, int color)
    {
        this.text(font, label, x, y, color, true);
    }

    public void text(String label, float x, float y, int color, boolean shadow)
    {
        this.drawTextDirect(label, x, y, color, shadow);
    }

    private void drawTextDirect(String label, float x, float y, int color, boolean shadow)
    {
        this.text(this.font, label, x, y, color, shadow);
    }

    /** Draws letters that were placed one by one. */
    public void text(StyledTextArt art, float x, float y, int color, float brightness)
    {
        this.drawLetters((matrix, consumers) -> art.draw(x, y, this.applyOpacity(color), brightness, matrix, consumers, LightTexture.FULL_BRIGHT));
    }

    /** Draws the letters with the gradient of their style, if they have one. */
    public void textFill(StyledTextArt art, float x, float y, int color)
    {
        int gradient = this.applyOpacity(art.getStyle().get(TextStyleFields.GRADIENT_COLOR).getARGBColor());

        this.drawLetters((matrix, consumers) -> art.drawFill(x, y, this.applyOpacity(color), gradient, matrix, consumers, LightTexture.FULL_BRIGHT));
    }

    /** Draws a stroke or a shadow of the letters. */
    public void textLayer(StyledTextArt art, float x, float y, TextLayer layer)
    {
        int color = this.applyOpacity(layer.color().getARGBColor());

        this.drawLetters((matrix, consumers) -> art.drawLayer(x, y, layer, color, matrix, consumers, LightTexture.FULL_BRIGHT));
    }

    /** The interface is drawn later: what is written now is kept as one more thing of it. */
    private void drawLetters(BiConsumer<Matrix4f, MultiBufferSource> letters)
    {
        Map<RenderType, GuiTextMesh> meshes = new LinkedHashMap<>();
        ScreenRectangle scissor = this.context.scissorStack.peek();

        letters.accept(new Matrix4f().mul(this.matrix()), (layer) -> meshes.computeIfAbsent(layer, (key) -> new GuiTextMesh()));
        meshes.forEach((layer, mesh) ->
        {
            GuiTextMesh.State state = mesh.toState(layer, scissor);

            if (state != null)
            {
                this.context.guiRenderState.addGuiElement(state);
            }
        });
    }

    /** @param quads the x and y of the corners of each one: top right, top left, bottom left, bottom right */
    public void quads(List<float[]> quads, int color)
    {
        GuiQuadMesh mesh = new GuiQuadMesh();
        Matrix3x2fc matrix = this.matrix();

        for (float[] quad : quads)
        {
            for (int i = 0; i < quad.length; i += 2)
            {
                mesh.addVertexWith2DPose(matrix, quad[i], quad[i + 1]).setColor(color);
            }
        }

        this.drawQuadMesh(mesh);
    }

    /* Text helpers */

    public int wallText(String text, int x, int y, int color, int width)
    {
        return this.wallText(text, x, y, color, width, 12);
    }

    public int wallText(String text, int x, int y, int color, int width, int lineHeight)
    {
        return this.wallText(text, x, y, color, width, lineHeight, 0F, 0F);
    }

    public int wallText(String text, int x, int y, int color, int width, int lineHeight, float ax, float ay)
    {
        return this.wallText(text, x, y, color, width, lineHeight, ax, ay, true);
    }

    public int wallText(String text, int x, int y, int color, int width, int lineHeight, float ax, float ay, boolean shadow)
    {
        List<String> list = this.font.wrap(text, width);
        int h = (lineHeight * (list.size() - 1)) + this.font.getHeight();

        y -= h * ay;

        for (String string : list)
        {
            this.text(string.toString(), (int) (x + (width - this.font.getWidth(string)) * ax), y, color, shadow);

            y += lineHeight;
        }

        return h;
    }

    public void textCard(String text, float x, float y)
    {
        this.textCard(text, x, y, Colors.WHITE, Colors.A50);
    }

    public void textCard(String text, float x, float y, int color, int background)
    {
        this.textCard(text, x, y, color, background, 3);
    }

    public void textCard(String text, float x, float y, int color, int background, float offset)
    {
        this.textCard(text, x, y, color, background, offset, true);
    }

    public void textCard(String text, float x, float y, int color, int background, float offset, boolean shadow)
    {
        this.textCard(this.font, text, x, y, color, background, offset, shadow);
    }

    public void textCard(FontRenderer font, String text, float x, float y, int color, int background, float offset, boolean shadow)
    {
        int a = background >> 24 & 0xff;

        if (a != 0)
        {
            this.box(x - offset, y - offset, x + this.font.getWidth(text) + offset - 1, y + this.font.getHeight() + offset, background);
        }

        this.text(font, text, x, y, color, shadow);
    }

    public void text(FontRenderer font, String label, float x, float y, int color, boolean shadow)
    {
        if (Colors.getA(color) <= 0F)
        {
            color = Colors.opaque(color);
        }

        int effectiveColor = this.applyOpacity(color);
        /* TextRenderer promotes alpha below four back to opaque. */
        if ((effectiveColor >>> 24) >= 4)
        {
            FontRenderer target = font == null ? this.font : font;

            if (RtlTextEngine.isActive())
            {
                RtlFontManager.ensureLoaded();

                if (RtlAwtTextRenderer.draw(this, label, x, y, color, shadow))
                {
                    return;
                }
            }

            this.context.text(target.getRenderer(), label, (int) x, (int) y, effectiveColor, shadow);
        }
    }

    public void highlight(Area area, Direction direction)
    {
        this.highlight(area, direction, Colors.HIGHLIGHT, 2);
    }

    public void highlight(Area area, Direction direction, int color)
    {
        this.highlight(area, direction, color, 2);
    }

    public void highlight(Area area, Direction direction, int color, int thickness)
    {
        if (direction == Direction.TOP)
        {
            this.box(area.x, area.y, area.ex(), area.y + thickness, color);
        }
        else if (direction == Direction.BOTTOM)
        {
            this.box(area.x, area.ey() - thickness, area.ex(), area.ey(), color);
        }
        else if (direction == Direction.LEFT)
        {
            this.box(area.x, area.y, area.x + thickness, area.ey(), color);
        }
        else if (direction == Direction.RIGHT)
        {
            this.box(area.ex() - thickness, area.y, area.ex(), area.ey(), color);
        }
    }

    public void drawPickerPreview(Texture texture, int index, int highlightColor, int x, int y, int w, int h)
    {
        this.drawPickerPreview(texture, index, highlightColor, x, y, w, h,
            texture == null ? 0 : texture.width, texture == null ? 0 : texture.height);
    }

    /** Draws the used lower-left region of a reusable picking texture, flipped for GUI coordinates. */
    public void drawPickerPreview(Texture texture, int index, int highlightColor, int x, int y, int w, int h, int sourceWidth, int sourceHeight)
    {
        if (texture == null || !texture.isValid())
        {
            return;
        }

        GpuTextureView view = AdoptedTexture.view(texture);

        if (view != null)
        {
            this.drawPickerPreview(view, index, highlightColor, x, y, w, h,
                sourceWidth / (float) texture.width, sourceHeight / (float) texture.height);
        }
    }

    public void drawPickerPreview(GpuTextureView texture, int index, int highlightColor, int x, int y, int w, int h)
    {
        this.drawPickerPreview(texture, index, highlightColor, x, y, w, h, 1F, 1F);
    }

    public void drawPickerPreview(GpuTextureView texture, int index, int highlightColor, int x, int y, int w, int h, float uMax, float vMax)
    {
        if (texture == null || texture.isClosed() || index <= 0 || w <= 0 || h <= 0)
        {
            return;
        }

        TextureSetup setup = TextureSetup.singleTexture(texture, RenderSystem.getSamplerCache().getSampler(
            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, false));
        /* The old shader ignored this RGB-only default and displayed blue. */
        if (highlightColor == 0xddddff)
        {
            highlightColor = 0xff0080ff;
        }
        PickerPreviewRenderState state = new PickerPreviewRenderState(setup, this.context.pose(),
            x, y, w, h, uMax, vMax, index, highlightColor, this.context.scissorStack.peek());

        if (state.bounds() != null)
        {
            this.context.guiRenderState.addGuiElement(state);
        }
    }

    public void flush()
    {
        if (this.flushAction != null)
        {
            this.flushAction.run();
            return;
        }
        if (this.context == null)
        {
            return;
        }

        this.context.extractDeferredElements();
        Minecraft client = Minecraft.getInstance();
        GameRendererAccessor renderer = (GameRendererAccessor) client.gameRenderer;
        try (RenderPassState state = new RenderPassState())
        {
            ((HudGuiRenderer.Target) renderer.bbs$getGuiRenderer()).bbs$renderPreservingOversizedItems();
        }
        this.applyScissor();
    }

    public void applyScissor()
    {
        Minecraft client = Minecraft.getInstance();
        /* GuiGraphicsExtractor scissors are deferred; immediate form meshes need the same clip now. */
        ScreenRectangle clip = this.context.scissorStack.peek();
        if (clip == null)
        {
            GlState._disableScissorTest();
            RenderTypeDrawScissor.disable();
        }
        else
        {
            double scale = client.getWindow().getGuiScale();
            int x = (int) (clip.left() * scale);
            int y = client.getWindow().getHeight() - (int) (clip.bottom() * scale);
            int width = (int) (clip.width() * scale);
            int height = (int) (clip.height() * scale);
            GlState._enableScissorTest();
            GlState._scissorBox(x, y, width, height);
            RenderTypeDrawScissor.enable(x, y, width, height);
        }
    }

    /** Adds a rectangle to a shape that is drawn later. */
    public void fillRect(GuiFill fill, float x, float y, float w, float h, int color1, int color2, int color3, int color4)
    {
        /* c1 ---- c2
         * |        |
         * c3 ---- c4 */
        fill.corner(x, y, this.applyOpacity(color1));
        fill.corner(x, y + h, this.applyOpacity(color3));
        fill.corner(x + w, y + h, this.applyOpacity(color4));
        fill.corner(x + w, y, this.applyOpacity(color2));
    }
}
