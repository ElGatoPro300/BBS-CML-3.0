package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.ParticleArguments;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** Resolves effect arguments and representative textures at the client boundary. */
public final class VanillaParticleEffects
{
    private VanillaParticleEffects()
    {}

    public static ParticleOptions resolve(ParticleSettings settings)
    {
        if (settings.particle == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(settings.particle))
        {
            return null;
        }

        ParticleType<?> type = GameRegistries.value(BuiltInRegistries.PARTICLE_TYPE, settings.particle);
        String args = settings.arguments == null ? "" : settings.arguments.trim();

        try
        {
            if (args.startsWith("{"))
            {
                return ParticleArguments.fromJson(type, args);
            }

            if (args.isEmpty())
            {
                if (type == ParticleTypes.DUST) return DustParticleOptions.REDSTONE;
                if (type == ParticleTypes.DUST_COLOR_TRANSITION) return DustColorTransitionOptions.SCULK_TO_REDSTONE;
                if (type == ParticleTypes.SCULK_CHARGE) return new SculkChargeParticleOptions(0F);
                if (type == ParticleTypes.SHRIEK) return new ShriekParticleOption(0);
                if (type == ParticleTypes.ITEM) return new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.STONE));

                ParticleOptions plain = ParticleArguments.withoutArguments(type);

                if (plain != null)
                {
                    return plain;
                }
            }

            ResourceLocation id = ResourceLocation.tryParse(args);

            if (ParticleArguments.isOfBlock(type))
            {
                if (args.isEmpty() || id != null && BuiltInRegistries.BLOCK.containsKey(id))
                {
                    return ofBlock(type, args.isEmpty() ? Blocks.STONE.defaultBlockState() : GameRegistries.value(BuiltInRegistries.BLOCK, id).defaultBlockState());
                }

                return ParticleArguments.fromCommand(type, args);
            }

            if (type == ParticleTypes.ITEM && id != null && BuiltInRegistries.ITEM.containsKey(id))
            {
                return new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(GameRegistries.value(BuiltInRegistries.ITEM, id)));
            }

            return type instanceof ParticleOptions effect ? effect : ParticleArguments.fromCommand(type, args);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    public static Link texture(ResourceLocation particle)
    {
        List<Link> all = textures(particle);

        return all.isEmpty() ? null : all.get(0);
    }

    public static List<Link> textures(ResourceLocation particle)
    {
        if (particle == null)
        {
            return List.of();
        }

        Minecraft client = Minecraft.getInstance();
        Optional<Resource> resource = client.getResourceManager().getResource(
            Ids.of(particle.getNamespace(), "particles/" + particle.getPath() + ".json"));

        if (resource.isEmpty())
        {
            return List.of();
        }

        try (Reader reader = resource.get().openAsReader())
        {
            JsonObject definition = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray textures = definition.getAsJsonArray("textures");

            if (textures == null || textures.isEmpty())
            {
                return List.of();
            }

            List<Link> links = new ArrayList<>();

            for (JsonElement element : textures)
            {
                if (!element.isJsonPrimitive())
                {
                    continue;
                }

                ResourceLocation sprite = ResourceLocation.tryParse(element.getAsString());

                if (sprite == null)
                {
                    continue;
                }

                ResourceLocation texture = Ids.of(sprite.getNamespace(), "textures/particle/" + sprite.getPath() + ".png");

                if (client.getResourceManager().getResource(texture).isPresent())
                {
                    links.add(new Link(texture.getNamespace(), texture.getPath()));
                }
            }

            return Collections.unmodifiableList(links);
        }
        catch (Exception e)
        {
            return List.of();
        }
    }

    public static int previewColor(ParticleSettings settings)
    {
        ParticleOptions effect = resolve(settings);

        if (effect instanceof DustParticleOptions dust)
        {
            return rgbToArgb(dust.getColor());
        }

        if (effect instanceof DustColorTransitionOptions dust)
        {
            return rgbToArgb(dust.getFromColor());
        }

        Integer potion = ParticleArguments.potionColor(effect);

        return potion == null ? Colors.WHITE : potion;
    }

    public static int previewSecondaryColor(ParticleSettings settings)
    {
        ParticleOptions effect = resolve(settings);

        if (effect instanceof DustColorTransitionOptions dust)
        {
            return rgbToArgb(dust.getToColor());
        }

        return previewColor(settings);
    }

    public static boolean supportsArguments(ResourceLocation particle)
    {
        if (particle == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(particle))
        {
            return false;
        }

        ParticleType<?> type = GameRegistries.value(BuiltInRegistries.PARTICLE_TYPE, particle);

        return !(type instanceof SimpleParticleType);
    }

    public static String argumentExample(ResourceLocation particle)
    {
        if (particle == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(particle))
        {
            return "";
        }

        ParticleType<?> type = GameRegistries.value(BuiltInRegistries.PARTICLE_TYPE, particle);

        if (type == ParticleTypes.DUST)
        {
            return "{\"color\":[1.0,0.2,0.2],\"scale\":1.0}";
        }

        if (type == ParticleTypes.DUST_COLOR_TRANSITION)
        {
            return "{\"from_color\":[1.0,0.2,0.2],\"to_color\":[0.2,0.6,1.0],\"scale\":1.0}";
        }

        if (ParticleArguments.isOfBlock(type))
        {
            return "minecraft:diamond_block";
        }

        if (type == ParticleTypes.ITEM)
        {
            return "minecraft:diamond_sword";
        }

        if (type == ParticleTypes.SCULK_CHARGE)
        {
            return "{\"roll\":0.0}";
        }

        if (type == ParticleTypes.SHRIEK)
        {
            return "{\"delay\":0}";
        }

        String example = ParticleArguments.example(type);

        return example == null ? "" : example;
    }

    @SuppressWarnings("unchecked")
    private static ParticleOptions ofBlock(ParticleType<?> type, BlockState state)
    {
        return new BlockParticleOption((ParticleType<BlockParticleOption>) type, state);
    }

    private static int rgbToArgb(Vector3f color)
    {
        return color == null ? Colors.WHITE : rgbToArgb(color.x, color.y, color.z);
    }

    private static int rgbToArgb(float r, float g, float b)
    {
        int ir = MathUtils.clamp(Math.round(r * 255F), 0, 255);
        int ig = MathUtils.clamp(Math.round(g * 255F), 0, 255);
        int ib = MathUtils.clamp(Math.round(b * 255F), 0, 255);

        return 0xff000000 | (ir << 16) | (ig << 8) | ib;
    }
}
