package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.mixin.client.SpriteContentsAccessor;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.BlockState;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.color.item.ItemColorProvider;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntUnaryOperator;

/** The average of what a form is painted with, packed RGB, or -1 when it cannot be told ({@code FormRenderer#averageColor}). Render thread only. */
public final class AverageColors
{
    /** The sprites are made again when the resources are loaded. */
    private static final Map<SpriteContents, Integer> SPRITES = new WeakHashMap<>();
    private static final int WHITE = 0xFFFFFF;

    /** Some colors that are mixed, each by how much there is of it. */
    private static final class Mix
    {
        private double r;
        private double g;
        private double b;
        private double all;

        private void add(int rgb, double much)
        {
            if (rgb >= 0)
            {
                this.r += (rgb >> 16 & 0xFF) * much;
                this.g += (rgb >> 8 & 0xFF) * much;
                this.b += (rgb & 0xFF) * much;
                this.all += much;
            }
        }

        private int color()
        {
            return !(this.all > 0D) ? -1 : (int) Math.round(this.r / this.all) << 16 | (int) Math.round(this.g / this.all) << 8 | (int) Math.round(this.b / this.all);
        }
    }

    private AverageColors()
    {}

    /** @param tint the color of the form */
    public static int texture(Link texture, Color tint)
    {
        return texture == null ? -1 : tinted(TextureTweenManager.get().getAverageColor(texture), tint.getRGBColor());
    }

    public static int item(ItemStack stack, Color tint)
    {
        if (stack.isEmpty())
        {
            return -1;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        BakedModel model = client.getItemRenderer().getModel(stack, client.world, null, 0);

        return tinted(model(model, null, (index) -> itemTint(stack, index)), tint.getRGBColor());
    }

    public static int block(BlockState state, Color tint)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        return tinted(model(client.getBlockRenderManager().getModel(state), state, (index) -> client.getBlockColors().getColor(state, client.world, client.player == null ? BlockPos.ORIGIN : client.player.getBlockPos(), index)), tint.getRGBColor());
    }

    /** @param blocks how many there are of each one */
    public static int blocks(Map<BlockState, Integer> blocks)
    {
        Mix mix = new Mix();

        blocks.forEach((state, count) -> mix.add(state.isAir() ? -1 : block(state, Color.white()), count));

        return mix.color();
    }

    public static int tinted(int rgb, int tint)
    {
        if (rgb < 0 || (tint & WHITE) == WHITE)
        {
            return rgb;
        }

        return (rgb >> 16 & 0xFF) * (tint >> 16 & 0xFF) / 0xFF << 16 | (rgb >> 8 & 0xFF) * (tint >> 8 & 0xFF) / 0xFF << 8 | (rgb & 0xFF) * (tint & 0xFF) / 0xFF;
    }

    private static int itemTint(ItemStack stack, int index)
    {
        ItemColorProvider provider = ColorProviderRegistry.ITEM.get(stack.getItem());

        return provider == null ? WHITE : provider.getColor(stack, index);
    }

    /** Every face counts the same. What the game draws in its own way (a chest, a shield) has none, and gives the color of its particles. */
    private static int model(BakedModel model, BlockState state, IntUnaryOperator tints)
    {
        Mix mix = new Mix();
        Random random = Random.create(0L);

        for (int side = 0; side <= Direction.values().length; side++)
        {
            for (BakedQuad quad : model.getQuads(state, side == 0 ? null : Direction.values()[side - 1], random))
            {
                mix.add(tinted(sprite(quad.getSprite()), quad.hasColor() ? tints.applyAsInt(quad.getColorIndex()) : WHITE), 1D);
            }
        }

        int color = mix.color();

        return color < 0 ? sprite(model.getParticleSprite()) : color;
    }

    private static int sprite(Sprite sprite)
    {
        return SPRITES.computeIfAbsent(sprite.getContents(), AverageColors::read);
    }

    private static int read(SpriteContents contents)
    {
        NativeImage image = ((SpriteContentsAccessor) (Object) contents).bbs$image();
        Mix mix = new Mix();

        if (image == null)
        {
            return -1;
        }

        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                /* A native image is ABGR */
                int color = image.getColor(x, y);

                mix.add((color & 0xFF) << 16 | color & 0xFF00 | color >> 16 & 0xFF, color >>> 24);
            }
        }

        return mix.color();
    }
}
