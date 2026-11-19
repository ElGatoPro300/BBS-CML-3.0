package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.ScreenCanvas;
import mchorse.bbs_mod.camera.clips.misc.VideoOverlay;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.video.VideoPlayer;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.List;

public class UIImageRenderer
{
    private static final Quad uvQuad = new Quad();
    private static final Matrix4f matrix = new Matrix4f();

    public static void renderImages(MatrixStack stack, Batcher2D batcher, List<ImageOverlay> images)
    {
        if (images.isEmpty())
        {
            return;
        }

        batcher.flush();
        try (HudRenderScope scope = new HudRenderScope(stack))
        {
            int width = UISubtitleRenderer.getCanvasWidth();
            int height = UISubtitleRenderer.getCanvasHeight();

            float zExtent = Math.max(1000F, Math.max(width, height) * 8F);
            Matrix4f ortho = new Matrix4f().ortho(0, width, height, 0, -zExtent, zExtent);

            RenderSystem.setProjectionMatrix(ortho, ProjectionType.ORTHOGRAPHIC);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);

            BBSModClient.getVideos().startFrame();

            for (ImageOverlay overlay : images)
            {
                if (overlay.texture == null || overlay.color.a <= 0F || overlay.opacity <= 0F)
                {
                    continue;
                }

                float fw = ScreenCanvas.overlayWidth(overlay.width);
                float fh = ScreenCanvas.overlayHeight(overlay.height);

                if (fw == 0F || fh == 0F)
                {
                    continue;
                }

                float x = width * overlay.windowX + overlay.x;
                float y = height * overlay.windowY + overlay.y;

                Texture texture;

                if (overlay instanceof VideoOverlay video)
                {
                    VideoPlayer player = BBSModClient.getVideos().getPlayer(video, video.video);

                    texture = player != null ? player.getFrame(video.seconds) : null;
                }
                else
                {
                    texture = BBSModClient.getTextures().getTexture(overlay.texture);
                }

                if (texture == null)
                {
                    continue;
                }

                float[] uv = computeUV(overlay, texture);
                Color drawColor = overlay.color.copy();

                drawColor.a *= overlay.opacity;

                int color = drawColor.getARGBColor();
                float drawX = -fw * overlay.anchorX;
                float drawY = -fh * overlay.anchorY;

                /* Record rendered bounds in ortho frame units for 2D placement gizmo */
                overlay.box.set(x - fw * overlay.anchorX, y - fh * overlay.anchorY, fw, fh, width, height);

                stack.push();
                stack.translate(x, y, 0);

                if (overlay.rotationX != 0F)
                {
                    stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(overlay.rotationX));
                }

                if (overlay.rotationY != 0F)
                {
                    stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(overlay.rotationY));
                }

                if (overlay.rotation != 0F)
                {
                    stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(overlay.rotation));
                }

                texture.setFilterMipmap(overlay.linear, overlay.mipmap);

                ShaderProgram program = BBSShaders.getImageOverlayProgram();

                if (program != null)
                {
                    GlUniform blendModeUniform = program.getUniform("BlendMode");
                    GlUniform premultipliedUniform = program.getUniform("Premultiplied");

                    if (premultipliedUniform != null)
                    {
                        premultipliedUniform.set(overlay.premultipliedTexture ? 1 : 0);
                    }

                    if (blendModeUniform != null)
                    {
                        blendModeUniform.set(overlay.blendMode);
                    }
                }


                if (overlay.blendMode != 0)
                {
                    batcher.flush();

                    configureBlendMode(overlay.blendMode);
                }

                if (program != null)
                {
                    batcher.texturedBox(program, texture.id, color, drawX, drawY, fw, fh, uv[0], uv[1], uv[2], uv[3], texture.width, texture.height);
                }
                else
                {
                    batcher.texturedBox(texture.id, color, drawX, drawY, fw, fh, uv[0], uv[1], uv[2], uv[3], texture.width, texture.height);
                }

                if (overlay.blendMode != 0)
                {
                    batcher.flush();
                    RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
                }

                batcher.flush();
                texture.setFilterMipmap(false, false);

                stack.pop();
            }

            batcher.flush();
        }
    }

    public static void renderImage(MatrixStack stack, Batcher2D batcher, ImageOverlay overlay)
    {
        if (overlay == null)
        {
            return;
        }

        renderImages(stack, batcher, Collections.singletonList(overlay));
    }


    private static void configureBlendMode(int mode)
    {
        switch (mode)
        {
            case 1: /* Multiply */
                RenderSystem.blendFunc(GL11.GL_DST_COLOR, GL11.GL_ZERO);
                break;
            case 2: /* Screen */
                RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR);
                break;
            case 3: /* Add / Linear Dodge */
                RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE);
                break;
            case 4: /* Saturation */
                RenderSystem.blendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE_MINUS_SRC_COLOR);
                break;
            case 5: /* Incrustation (Silhouette Luma) */
                RenderSystem.blendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_COLOR);
                break;
            case 6: /* Exclusion */
                RenderSystem.blendFunc(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE_MINUS_SRC_COLOR);
                break;
            case 7: /* Overlay */
                RenderSystem.blendFunc(GL11.GL_DST_COLOR, GL11.GL_SRC_COLOR);
                break;
            case 8: /* Color Dodge */
                RenderSystem.blendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE);
                break;
        }
    }

    private static float[] computeUV(ImageOverlay overlay, Texture texture)
    {
        float w = texture.width;
        float h = texture.height;
        float ow = w;
        float oh = h;
        Vector4f crop = overlay.crop;
        float uvTLx = crop.x / w;
        float uvTLy = crop.y / h;
        float uvBRx = 1F - crop.z / w;
        float uvBRy = 1F - crop.w / h;

        uvQuad.p1.set(uvTLx, uvTLy, 0);
        uvQuad.p2.set(uvBRx, uvTLy, 0);
        uvQuad.p3.set(uvTLx, uvBRy, 0);
        uvQuad.p4.set(uvBRx, uvBRy, 0);

        if (overlay.resizeCrop)
        {
            uvTLx = 0F;
            uvTLy = 0F;
            uvBRx = 1F;
            uvBRy = 1F;

            uvQuad.p1.set(uvTLx, uvTLy, 0);
            uvQuad.p2.set(uvBRx, uvTLy, 0);
            uvQuad.p3.set(uvTLx, uvBRy, 0);
            uvQuad.p4.set(uvBRx, uvBRy, 0);
        }

        if (overlay.offsetX != 0F || overlay.offsetY != 0F)
        {
            matrix.identity()
                .translate(overlay.offsetX / ow, overlay.offsetY / oh, 0);

            uvQuad.transform(matrix);
        }

        float u1 = Math.min(Math.min(uvQuad.p1.x, uvQuad.p2.x), Math.min(uvQuad.p3.x, uvQuad.p4.x)) * w;
        float v1 = Math.min(Math.min(uvQuad.p1.y, uvQuad.p2.y), Math.min(uvQuad.p3.y, uvQuad.p4.y)) * h;
        float u2 = Math.max(Math.max(uvQuad.p1.x, uvQuad.p2.x), Math.max(uvQuad.p3.x, uvQuad.p4.x)) * w;
        float v2 = Math.max(Math.max(uvQuad.p1.y, uvQuad.p2.y), Math.max(uvQuad.p3.y, uvQuad.p4.y)) * h;

        return overlay.flipTextureY ? new float[] {u1, v2, u2, v1} : new float[] {u1, v1, u2, v2};
    }
}
