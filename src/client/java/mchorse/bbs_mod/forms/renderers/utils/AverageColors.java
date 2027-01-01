package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.graphics.texture.tween.PaintedFaces;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.mixin.client.ModelPartCuboidAccessor;
import mchorse.bbs_mod.mixin.client.SpriteContentsAccessor;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.blaze3d.platform.NativeImage;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntUnaryOperator;

/** The average of what a form is painted with, packed RGB, or -1 when it cannot be told ({@code FormRenderer#averageColor}). Render thread only. */
public final class AverageColors
{
    /** The sprites are made again when the resources are loaded. */
    private static final Map<SpriteContents, Integer> SPRITES = new WeakHashMap<>();
    private static final Map<ModelPart.Cube, PaintedFaces> CUBOIDS = new WeakHashMap<>();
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

    /** @param tint packed RGB */
    public static int faces(Link texture, PaintedFaces faces, int tint)
    {
        return texture == null ? -1 : tinted(TextureTweenManager.get().getAverageColor(texture, faces), tint);
    }

    /** What is seen on a cube of a model of the game. */
    public static int cuboid(ResourceLocation texture, ModelPart.Cube cuboid, int tint)
    {
        return cuboid(new Link(texture.getNamespace(), texture.getPath()), cuboid, tint);
    }

    public static int cuboid(Link texture, ModelPart.Cube cuboid, int tint)
    {
        return faces(texture, CUBOIDS.computeIfAbsent(cuboid, AverageColors::facesOf), tint);
    }

    /**
     * What is seen on several groups of faces.
     *
     * @param colors the average of each one, or -1
     * @param areas  how big each one is
     */
    public static int together(int[] colors, float[] areas)
    {
        Mix mix = new Mix();

        for (int i = 0; i < colors.length; i++)
        {
            mix.add(colors[i], areas[i]);
        }

        return mix.color();
    }

    public static int item(ItemStack stack, Color tint)
    {
        if (stack.isEmpty())
        {
            return -1;
        }

        Minecraft client = Minecraft.getInstance();
        BakedModel model = client.getItemRenderer().getModel(stack, client.level, null, 0);

        return tinted(model(model, null, (index) -> itemTint(stack, index)), tint.getRGBColor());
    }

    public static int block(BlockState state, Color tint)
    {
        Minecraft client = Minecraft.getInstance();

        return tinted(block(state, client.level, client.player == null ? BlockPos.ZERO : client.player.blockPosition()), tint.getRGBColor());
    }

    /** @param world where the block is, for the ones that take a color from there */
    public static int block(BlockState state, BlockAndTintGetter world, BlockPos pos)
    {
        Minecraft client = Minecraft.getInstance();

        return model(client.getBlockRenderer().getBlockModel(state), state, (index) -> client.getBlockColors().getColor(state, world, pos, index));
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

    private static PaintedFaces facesOf(ModelPart.Cube cuboid)
    {
        ModelPart.Polygon[] quads = ((ModelPartCuboidAccessor) cuboid).bbs$sides();
        float[] positions = new float[quads.length * 18];
        float[] uvs = new float[quads.length * 12];
        int at = 0;

        for (ModelPart.Polygon quad : quads)
        {
            for (int corner : new int[] {0, 1, 2, 0, 2, 3})
            {
                ModelPart.Vertex vertex = quad.vertices[corner];

                positions[at * 3] = vertex.pos.x;
                positions[at * 3 + 1] = vertex.pos.y;
                positions[at * 3 + 2] = vertex.pos.z;
                uvs[at * 2] = vertex.u;
                uvs[at * 2 + 1] = vertex.v;
                at += 1;
            }
        }

        return new PaintedFaces(positions, uvs);
    }

    private static int itemTint(ItemStack stack, int index)
    {
        ItemColor provider = ColorProviderRegistry.ITEM.get(stack.getItem());

        return provider == null ? WHITE : provider.getColor(stack, index);
    }

    /** Every face counts the same. What the game draws in its own way (a chest, a shield) has none, and gives the color of its particles. */
    private static int model(BakedModel model, BlockState state, IntUnaryOperator tints)
    {
        Mix mix = new Mix();
        RandomSource random = RandomSource.create(0L);

        for (int side = 0; side <= Direction.values().length; side++)
        {
            for (BakedQuad quad : model.getQuads(state, side == 0 ? null : Direction.values()[side - 1], random))
            {
                mix.add(tinted(sprite(quad.getSprite()), quad.isTinted() ? tints.applyAsInt(quad.getTintIndex()) : WHITE), 1D);
            }
        }

        int color = mix.color();

        return color < 0 ? sprite(model.getParticleIcon()) : color;
    }

    private static int sprite(TextureAtlasSprite sprite)
    {
        return SPRITES.computeIfAbsent(sprite.contents(), AverageColors::read);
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
                int color = image.getPixelRGBA(x, y);

                mix.add((color & 0xFF) << 16 | color & 0xFF00 | color >> 16 & 0xFF, color >>> 24);
            }
        }

        return mix.color();
    }
}
