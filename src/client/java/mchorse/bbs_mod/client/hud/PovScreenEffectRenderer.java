package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovClientBlocks;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

/** Canvas overlays only. Fog/lightmap/projection effects are evaluated by their own adapters. */
public final class PovScreenEffectRenderer
{
    public static void render(MatrixStack matrices, Batcher2D batcher, PovPlaybackFrame frame)
    {
        if (!frame.firstPerson() || frame.clip() != null && !frame.clip().actions.get())
        {
            return;
        }
        for (PovScreenEffectClip clip : frame.replay().pov.actions.getClips(PovScreenEffectClip.class))
        {
            float alpha = clip.opacity(frame.tick());
            if (alpha <= 0F || clip.type.get().equals("night_vision") || clip.type.get().equals("blindness")
                || clip.type.get().equals("darkness") || clip.type.get().equals("nausea"))
            {
                continue;
            }
            float local = clip.sourceTick(frame.tick());
            clip.layout.evaluate(local, alpha);
            if (clip.type.get().equals("totem"))
            {
                clip.layout.overlay.opacity *= Math.max(0F, Math.min(1F, clip.intensity.interpolate(local, 1F)));
            }
            clip.layout.overlay.blendMode = clip.type.get().equals("vignette") ? 5 : 0;
            HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_effect_surface"), clip.layout,
                clip.canvasWidth.get(), clip.canvasHeight.get(), draw -> draw(draw, clip, local));
        }
    }

    public static void draw(DrawContext context, PovScreenEffectClip clip, float local)
    {
        context.draw();
        float intensity = Math.max(0F, Math.min(1F, clip.intensity.interpolate(local, clip.defaultIntensity())));
        float phase = clip.phase.interpolate(local, local);
        Color color = clip.tint.interpolate(local, Color.white()).copy();
        color.a *= intensity;
        int width = clip.canvasWidth.get();
        int height = clip.canvasHeight.get();
        switch (clip.type.get())
        {
            case "fire" -> fire(context, clip, local, phase, color);
            case "frost" -> texture(context, clip, local, phase, "textures/misc/powder_snow_outline.png", 0F, 0F, width, height, 0F, 0F, 1F, 1F, color);
            case "pumpkin" -> texture(context, clip, local, phase, "textures/misc/pumpkinblur.png", 0F, 0F, width, height, 0F, 0F, 1F, 1F, color);
            case "vignette" ->
            {
                color.r *= intensity;
                color.g *= intensity;
                color.b *= intensity;
                color.a = 1F;
                texture(context, clip, local, phase, "textures/misc/vignette.png", 0F, 0F, width, height, 0F, 0F, 1F, 1F, color);
            }
            case "portal" ->
            {
                color.a = PovEffectMath.portalAlpha(intensity) * clip.tint.interpolate(local, Color.white()).a;
                texture(context, clip, local, phase, "textures/block/nether_portal.png", 0F, 0F, width, height, 0F, 0F, 1F, 1F, color);
            }
            case "underwater" -> texture(context, clip, local, phase, "textures/misc/underwater.png", 0F, 0F, width, height,
                clip.offsetX.interpolate(local, 0F), clip.offsetY.interpolate(local, 0F), 4F, 4F, color);
            case "spyglass" -> spyglass(context, clip, local, phase, color);
            case "suffocation" -> suffocation(context, clip, local, color);
            case "totem" -> totem(context, clip, local, phase);
        }
    }

    private static void texture(DrawContext context, PovScreenEffectClip clip, float local, float phase, String path, float x, float y,
        float width, float height, float u, float v, float uw, float vh, Color color)
    {
        Link link = clip.texture.interpolate(local, null);
        Texture texture = PovEffectTextures.sample(link == null ? new Link("minecraft", path) : link, phase);
        PovEffectTextures.quad(context.getMatrices().peek().getPositionMatrix(), texture, x, y, width, height, 0F, u, v, uw, vh, color);
    }

    private static void spyglass(DrawContext context, PovScreenEffectClip clip, float local, float phase, Color color)
    {
        int width = clip.canvasWidth.get();
        int height = clip.canvasHeight.get();
        int size = (int) (Math.min(width, height) * Math.max(0.01F, clip.scale.interpolate(local, 1.125F)));
        int x = (width - size) / 2;
        int y = (height - size) / 2;
        texture(context, clip, local, phase, "textures/misc/spyglass_scope.png", x, y, size, size, 0F, 0F, 1F, 1F, color);
        int black = (Math.round(color.a * 255F) << 24);
        if (y > 0)
        {
            context.fill(0, 0, width, y, black);
        }
        if (y + size < height)
        {
            context.fill(0, y + size, width, height, black);
        }
        if (x > 0)
        {
            context.fill(0, Math.max(0, y), x, Math.min(height, y + size), black);
        }
        if (x + size < width)
        {
            context.fill(x + size, Math.max(0, y), width, Math.min(height, y + size), black);
        }
    }

    private static void fire(DrawContext context, PovScreenEffectClip clip, float local, float phase, Color color)
    {
        Matrix4f previous = new Matrix4f(RenderSystem.getProjectionMatrix());
        try
        {
            RenderSystem.setProjectionMatrix(new Matrix4f().perspective((float) Math.toRadians(70D),
                clip.canvasWidth.get() / (float) clip.canvasHeight.get(), 0.05F, 100F), com.mojang.blaze3d.systems.ProjectionType.PERSPECTIVE);
            Link link = clip.texture.interpolate(local, null);
            Texture texture = PovEffectTextures.sample(link == null ? new Link("minecraft", "textures/block/fire_1.png") : link, phase);
            color.a *= 0.9F;
            for (int side : new int[] {-1, 1})
            {
                Matrix4f matrix = new Matrix4f().translate(-side * 0.24F, -0.3F, 0F).rotateY((float) Math.toRadians(side * 10D));
                PovEffectTextures.quad(matrix, texture, -0.5F, -0.5F, 1F, 1F, -0.5F, 1F, 1F, -1F, -1F, color);
            }
        }
        finally
        {
            RenderSystem.setProjectionMatrix(previous, com.mojang.blaze3d.systems.ProjectionType.ORTHOGRAPHIC);
        }
    }

    private static void suffocation(DrawContext context, PovScreenEffectClip clip, float local, Color color)
    {
        if (clip.texture.interpolate(local, null) != null)
        {
            color.r *= 0.1F;
            color.g *= 0.1F;
            color.b *= 0.1F;
            texture(context, clip, local, clip.phase.interpolate(local, local), "", 0F, 0F, clip.canvasWidth.get(), clip.canvasHeight.get(), 0F, 0F, 1F, 1F, color);
            return;
        }
        BlockState state = PovClientBlocks.resolve(clip.block.interpolate(local, "minecraft:stone"));
        Sprite sprite = MinecraftClient.getInstance().getBlockRenderManager().getModels().getModelParticleSprite(state);
        context.drawSpriteStretched(net.minecraft.client.render.RenderLayer::getGuiTextured, sprite, 0, 0, clip.canvasWidth.get(), clip.canvasHeight.get(),
            net.minecraft.util.math.ColorHelper.fromFloats(color.a, color.r * 0.1F, color.g * 0.1F, color.b * 0.1F));
    }

    private static void totem(DrawContext context, PovScreenEffectClip clip, float local, float phase)
    {
        float progress = Math.max(0F, Math.min(1F, phase / 40F));
        if (progress <= 0F || progress >= 1F)
        {
            return;
        }
        PovEffectMath.Totem motion = PovEffectMath.totem(phase, clip.offsetX.interpolate(local, -0.5F), clip.offsetY.interpolate(local, 0.5F),
            clip.canvasWidth.get(), clip.canvasHeight.get());
        float scale = motion.scale() * clip.scale.interpolate(local, 1F);
        MatrixStack matrices = new MatrixStack();
        matrices.translate(motion.x(), motion.y(), -50F);
        matrices.scale(scale, -scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(motion.yaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(motion.pitch()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(motion.roll()));
        ItemStack item = HotbarClientItems.decode(clip.item.interpolate(local, ""));
        if (item.isEmpty())
        {
            item = new ItemStack(Items.TOTEM_OF_UNDYING);
        }
        MinecraftClient client = MinecraftClient.getInstance();
        DiffuseLighting.enableGuiDepthLighting();
        try
        {
            client.getItemRenderer().renderItem(item, ModelTransformationMode.FIXED, 15728880, OverlayTexture.DEFAULT_UV,
                matrices, client.getBufferBuilders().getEntityVertexConsumers(), client.world, 0);
            context.draw();
        }
        finally
        {
            DiffuseLighting.disableGuiDepthLighting();
        }
    }

    private PovScreenEffectRenderer()
    {}
}
