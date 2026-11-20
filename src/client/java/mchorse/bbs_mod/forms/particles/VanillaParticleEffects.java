package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.resources.Link;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import com.mojang.serialization.JsonOps;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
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
                Minecraft client = Minecraft.getInstance();
                return type.codec().codec().parse(client.level == null ? JsonOps.INSTANCE : client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE),
                    JsonParser.parseString(args)).result().orElse(null);
            }

            if (args.isEmpty())
            {
                if (type == ParticleTypes.DUST) return DustParticleOptions.REDSTONE;
                if (type == ParticleTypes.DUST_COLOR_TRANSITION) return DustColorTransitionOptions.SCULK_TO_REDSTONE;
                if (type == ParticleTypes.ENTITY_EFFECT) return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, -1);
                if (type == ParticleTypes.SCULK_CHARGE) return new SculkChargeParticleOptions(0F);
                if (type == ParticleTypes.SHRIEK) return new ShriekParticleOption(0);
                if (type == ParticleTypes.ITEM) return new ItemParticleOption(ParticleTypes.ITEM, Items.STONE);
            }

            Identifier id = Identifier.tryParse(args);

            if (type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST || type == ParticleTypes.DUST_PILLAR)
            {
                if (args.isEmpty() || id != null && BuiltInRegistries.BLOCK.containsKey(id))
                {
                    ParticleType<BlockParticleOption> blockType = type == ParticleTypes.BLOCK ? ParticleTypes.BLOCK
                        : type == ParticleTypes.BLOCK_MARKER ? ParticleTypes.BLOCK_MARKER
                        : type == ParticleTypes.FALLING_DUST ? ParticleTypes.FALLING_DUST : ParticleTypes.DUST_PILLAR;

                    return new BlockParticleOption(blockType, args.isEmpty() ? Blocks.STONE.defaultBlockState() : BuiltInRegistries.BLOCK.getValue(id).defaultBlockState());
                }

                return null;
            }

            if (type == ParticleTypes.ITEM && id != null && BuiltInRegistries.ITEM.containsKey(id))
            {
                return new ItemParticleOption(ParticleTypes.ITEM, BuiltInRegistries.ITEM.getValue(id));
            }

            return type instanceof ParticleOptions effect ? effect : null;
        }
        catch (RuntimeException e)
        {
            return null;
        }
    }

    public static Link texture(Identifier particle)
    {
        if (particle == null)
        {
            return null;
        }

        Minecraft client = Minecraft.getInstance();
        Optional<Resource> resource = client.getResourceManager().getResource(
            Identifier.fromNamespaceAndPath(particle.getNamespace(), "particles/" + particle.getPath() + ".json"));

        if (resource.isEmpty())
        {
            return null;
        }

        try (Reader reader = resource.get().openAsReader())
        {
            JsonObject definition = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray textures = definition.getAsJsonArray("textures");

            if (textures == null || textures.isEmpty())
            {
                return null;
            }

            Identifier sprite = Identifier.tryParse(textures.get(0).getAsString());

            if (sprite == null)
            {
                return null;
            }

            Identifier texture = Identifier.fromNamespaceAndPath(sprite.getNamespace(), "textures/particle/" + sprite.getPath() + ".png");

            return client.getResourceManager().getResource(texture).isPresent()
                ? new Link(texture.getNamespace(), texture.getPath()) : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }
}
