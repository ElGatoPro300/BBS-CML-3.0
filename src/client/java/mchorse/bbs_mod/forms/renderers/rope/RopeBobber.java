package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.modifiers.rope.BobberSettings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/**
 * The bobber at an end of a fishing line: a square picture turned to the camera, as the one of the
 * game. The line is tied to the middle of its top edge.
 */
final class RopeBobber
{
    /** Bound through the manager of the game, so the resource packs that are on apply. */
    private static final Identifier GAME_TEXTURE = Identifier.ofVanilla("textures/entity/fishing_hook.png");

    private RopeBobber()
    {}

    /**
     * Draws the bobber of one end of the line.
     *
     * @param end   where the line ends, in the space {@code space} describes
     * @param light the packed light there
     * @param dip   how far down the bite has it, in blocks
     * @return where the line is tied to the bobber
     */
    static Vector3f draw(BobberSettings bobbers, Vector3f end, float dip, float opacity, int light, RopeMesh.Space space)
    {
        Vector3f center = new Vector3f(end).add(bobbers.x(), bobbers.y() - dip, bobbers.z());
        float half = bobbers.size() / 2F;
        float alpha = opacity * (space.tint() >>> 24) / 255F;

        if (half > 0F && alpha > 0F)
        {
            Runnable draw = () -> emit(bobbers, center, half, alpha, light, space);

            if (BBSRendering.isIrisShadowPass() || !SoftFlatDraw.tryDefer(alpha, space.ui(), false, false, () -> distanceSq(center, space), draw))
            {
                draw.run();
            }
        }

        return center.add(0F, half, 0F, new Vector3f());
    }

    private static double distanceSq(Vector3f center, RopeMesh.Space space)
    {
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());

        if (space.matrix() != null)
        {
            view.mul(space.matrix());
        }

        return view.transformPosition(new Vector3f(center)).lengthSquared();
    }

    private static void emit(BobberSettings bobbers, Vector3f center, float half, float alpha, int light, RopeMesh.Space space)
    {
        Vector3f right = new Vector3f(1F, 0F, 0F);
        Vector3f up = new Vector3f(0F, 1F, 0F);

        /* In the world the points are measured from the camera: the picture faces it */
        if (space.matrix() == null && center.lengthSquared() > 1.0E-8F)
        {
            Vector3f forward = new Vector3f(center).normalize();

            forward.cross(up, right);

            if (right.lengthSquared() < 1.0E-8F)
            {
                right.set(1F, 0F, 0F);
            }

            right.normalize();
            right.cross(forward, up);
        }

        right.mul(half);
        up.mul(half);

        int tint = space.tint();
        int color = Math.round(alpha * 255F) << 24 | tint & 0xFFFFFF;
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        corner(builder, space, center, right, up, -1F, -1F, color, light);
        corner(builder, space, center, right, up, 1F, -1F, color, light);
        corner(builder, space, center, right, up, 1F, 1F, color, light);
        corner(builder, space, center, right, up, -1F, 1F, color, light);

        GameRenderer renderer = MinecraftClient.getInstance().gameRenderer;
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.setShader(GameRenderer::getRenderTypeEntityTranslucentProgram);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

        if (bobbers.texture() == null)
        {
            RenderSystem.setShaderTexture(0, GAME_TEXTURE);
        }
        else
        {
            BBSModClient.getTextures().bindTexture(bobbers.texture());
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        renderer.getLightmapTextureManager().enable();
        renderer.getOverlayTexture().setupOverlayColor();

        BufferRenderer.drawWithGlobalProgram(builder.end());

        renderer.getOverlayTexture().teardownOverlayColor();
        renderer.getLightmapTextureManager().disable();

        if (cull)
        {
            RenderSystem.enableCull();
        }

        if (!blend)
        {
            RenderSystem.disableBlend();
        }
    }

    /** @param x -1 for the left edge, 1 for the right one; {@code y} the same for the bottom and the top */
    private static void corner(BufferBuilder builder, RopeMesh.Space space, Vector3f center, Vector3f right, Vector3f up,
        float x, float y, int color, int light)
    {
        float px = center.x + right.x * x + up.x * y;
        float py = center.y + right.y * x + up.y * y;
        float pz = center.z + right.z * x + up.z * y;

        if (space.matrix() == null)
        {
            builder.vertex(px, py, pz);
        }
        else
        {
            builder.vertex(space.matrix(), px, py, pz);
        }

        builder.color(color).texture((x + 1F) / 2F, (1F - y) / 2F).overlay(OverlayTexture.DEFAULT_UV)
            .light(light == 0 ? LightmapTextureManager.pack(0, 0) : light).normal(0F, 1F, 0F);
    }
}
