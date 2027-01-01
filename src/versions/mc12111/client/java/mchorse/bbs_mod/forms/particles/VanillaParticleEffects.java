package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import org.joml.Vector3f;

import com.mojang.serialization.JsonOps;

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

        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(settings.particle);
        String args = settings.arguments == null ? "" : settings.arguments.trim();

        try
        {
            if (args.startsWith("{"))
            {
                return decode(type, JsonParser.parseString(args));
            }

            if (args.isEmpty())
            {
                if (type == ParticleTypes.DUST) return DustParticleOptions.REDSTONE;
                if (type == ParticleTypes.DUST_COLOR_TRANSITION) return DustColorTransitionOptions.SCULK_TO_REDSTONE;
                if (type == ParticleTypes.ENTITY_EFFECT) return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, -1);
                if (type == ParticleTypes.FLASH) return ColorParticleOption.create(ParticleTypes.FLASH, -1);
                if (type == ParticleTypes.TINTED_LEAVES) return ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, -1);
                if (type == ParticleTypes.SCULK_CHARGE) return new SculkChargeParticleOptions(0F);
                if (type == ParticleTypes.SHRIEK) return new ShriekParticleOption(0);
                if (type == ParticleTypes.ITEM) return new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.STONE));

                /* Some formerly simple effects now carry optional parameters. Let Minecraft supply their defaults. */
                ParticleOptions defaults = decode(type, new JsonObject());

                if (defaults != null)
                {
                    return defaults;
                }
            }

            Identifier id = Identifier.tryParse(args);

            if (type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST
                || type == ParticleTypes.DUST_PILLAR || type == ParticleTypes.BLOCK_CRUMBLE)
            {
                if (args.isEmpty() || id != null && BuiltInRegistries.BLOCK.containsKey(id))
                {
                    ParticleType<BlockParticleOption> blockType = type == ParticleTypes.BLOCK ? ParticleTypes.BLOCK
                        : type == ParticleTypes.BLOCK_MARKER ? ParticleTypes.BLOCK_MARKER
                        : type == ParticleTypes.FALLING_DUST ? ParticleTypes.FALLING_DUST
                        : type == ParticleTypes.DUST_PILLAR ? ParticleTypes.DUST_PILLAR : ParticleTypes.BLOCK_CRUMBLE;

                    return new BlockParticleOption(blockType, args.isEmpty() ? Blocks.STONE.defaultBlockState() : BuiltInRegistries.BLOCK.getValue(id).defaultBlockState());
                }

                return null;
            }

            if (type == ParticleTypes.ITEM && id != null && BuiltInRegistries.ITEM.containsKey(id))
            {
                return new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(BuiltInRegistries.ITEM.getValue(id)));
            }

            return type instanceof ParticleOptions effect ? effect : null;
        }
        catch (RuntimeException e)
        {
            return null;
        }
    }

    private static ParticleOptions decode(ParticleType<?> type, JsonElement arguments)
    {
        Minecraft client = Minecraft.getInstance();

        return type.codec().codec().parse(client.level == null ? JsonOps.INSTANCE : client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE),
            arguments).result().orElse(null);
    }

    public static Link texture(Identifier particle)
    {
        List<Link> all = textures(particle);

        return all.isEmpty() ? null : all.get(0);
    }

    public static List<Link> textures(Identifier particle)
    {
        if (particle == null)
        {
            return List.of();
        }

        Minecraft client = Minecraft.getInstance();
        Optional<Resource> resource = client.getResourceManager().getResource(
            Identifier.fromNamespaceAndPath(particle.getNamespace(), "particles/" + particle.getPath() + ".json"));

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

                Identifier sprite = Identifier.tryParse(element.getAsString());

                if (sprite == null)
                {
                    continue;
                }

                Identifier texture = Identifier.fromNamespaceAndPath(sprite.getNamespace(), "textures/particle/" + sprite.getPath() + ".png");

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

        if (effect instanceof ColorParticleOption entity)
        {
            return rgbToArgb(entity.getRed(), entity.getGreen(), entity.getBlue());
        }

        return Colors.WHITE;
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

    public static boolean supportsArguments(Identifier particle)
    {
        if (particle == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(particle))
        {
            return false;
        }

        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(particle);

        return !(type instanceof SimpleParticleType);
    }

    public static String argumentExample(Identifier particle)
    {
        if (particle == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(particle))
        {
            return "";
        }

        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(particle);

        if (type == ParticleTypes.DUST)
        {
            return "{\"color\":[1.0,0.2,0.2],\"scale\":1.0}";
        }

        if (type == ParticleTypes.DUST_COLOR_TRANSITION)
        {
            return "{\"from_color\":[1.0,0.2,0.2],\"to_color\":[0.2,0.6,1.0],\"scale\":1.0}";
        }

        if (type == ParticleTypes.ENTITY_EFFECT)
        {
            return "{\"color\":[0.3,0.8,1.0,1.0]}";
        }

        if (type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST || type == ParticleTypes.DUST_PILLAR)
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

        return "";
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
