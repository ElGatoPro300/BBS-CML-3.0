package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.renderers.strip.RenderStrip;
import mchorse.bbs_mod.forms.renderers.strip.StripPaint;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.rope.BobberSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;

/**
 * The bobber at an end of a fishing line: a square picture turned to the camera, as the one of the
 * game. The line is tied to the middle of its top edge.
 */
final class RopeBobber
{
    /** Bound through the manager of the game, so the resource packs that are on apply. */
    private static final Identifier GAME_TEXTURE = Identifier.withDefaultNamespace("textures/entity/fishing/fishing_hook.png");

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
    static Vector3f draw(BobberSettings bobbers, Vector3f end, float dip, float opacity, int light, RopeMesh.Space space, StripPaint paint)
    {
        float faded = paint.alpha(opacity);
        Vector3f center = new Vector3f(end).add(bobbers.x(), bobbers.y() - dip, bobbers.z());
        float half = bobbers.size() / 2F;
        float alpha = faded * (space.tint() >>> 24) / 255F;

        if (half > 0F && alpha > 0F)
        {
            Runnable draw = () -> emit(bobbers, center, half, alpha, light, space, paint);

            if (BBSRendering.isIrisShadowPass() || !SoftFlatDraw.tryDefer(alpha, space.ui(), false, false, () -> distanceSq(center, space), draw))
            {
                draw.run();
            }
        }

        return center.add(0F, half, 0F, new Vector3f());
    }

    private static double distanceSq(Vector3f center, RopeMesh.Space space)
    {
        Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix());

        if (space.vertices() != null)
        {
            view.mul(space.vertices());
        }

        return view.transformPosition(new Vector3f(center)).lengthSquared();
    }

    private static void emit(BobberSettings bobbers, Vector3f center, float half, float alpha, int light, RopeMesh.Space space, StripPaint paint)
    {
        Vector3f right = new Vector3f(1F, 0F, 0F);
        Vector3f up = new Vector3f(0F, 1F, 0F);

        /* In the world, as the game: turned as the camera is, flat to the screen, and not towards the place of the camera */
        if (space.matrix() == null)
        {
            Quaternionf turn = Minecraft.getInstance().gameRenderer.getMainCamera().rotation();

            turn.transform(right);
            turn.transform(up);
        }

        right.mul(half);
        up.mul(half);

        int tint = space.tint();
        int color = Math.round(alpha * 255F) << 24 | tint & 0xFFFFFF;

        /* A picture of the user is not one the layers of the game can take: that bobber goes through the program that draws a strip over a texture */
        if (paint.paints() || bobbers.texture() != null)
        {
            RenderStrip strip = new RenderStrip();

            corner(strip, center, right, up, -1F, -1F, color, light);
            corner(strip, center, right, up, 1F, -1F, color, light);
            corner(strip, center, right, up, -1F, 1F, color, light);
            corner(strip, center, right, up, 1F, 1F, color, light);

            int texture = bobbers.texture() == null ? ShaderDrawScope.getTextureGlId(GAME_TEXTURE)
                : BBSModClient.getTextures().getTexture(bobbers.texture()).id;

            paint.draw(strip, texture, space.vertices(), light, alpha);

            return;
        }

        RenderType layer = RenderTypes.entityTranslucent(GAME_TEXTURE);
        BufferBuilder builder = Tesselator.getInstance().begin(RenderPipelineUtils.pipeline(layer).getPrimitiveTopology(), layer.format());

        corner(builder, space, center, right, up, -1F, -1F, color, light);
        corner(builder, space, center, right, up, 1F, -1F, color, light);
        corner(builder, space, center, right, up, 1F, 1F, color, light);
        corner(builder, space, center, right, up, -1F, 1F, color, light);

        Draw.flush(builder, layer);
    }

    private static void corner(RenderStrip strip, Vector3f center, Vector3f right, Vector3f up, float x, float y, int color, int light)
    {
        strip.add(center.x + right.x * x + up.x * y, center.y + right.y * x + up.y * y, center.z + right.z * x + up.z * y,
            (x + 1F) / 2F, (1F - y) / 2F, color, light == 0 ? LightCoordsUtil.pack(0, 0) : light);
    }

    /** @param x -1 for the left edge, 1 for the right one; {@code y} the same for the bottom and the top */
    private static void corner(BufferBuilder builder, RopeMesh.Space space, Vector3f center, Vector3f right, Vector3f up,
        float x, float y, int color, int light)
    {
        float px = center.x + right.x * x + up.x * y;
        float py = center.y + right.y * x + up.y * y;
        float pz = center.z + right.z * x + up.z * y;

        if (space.vertices() == null)
        {
            builder.addVertex(px, py, pz);
        }
        else
        {
            builder.addVertex(space.vertices(), px, py, pz);
        }

        builder.setColor(color).setUv((x + 1F) / 2F, (1F - y) / 2F).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light == 0 ? LightCoordsUtil.pack(0, 0) : light).setNormal(0F, 1F, 0F);
    }
}
