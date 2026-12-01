package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustColorTransitionParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SculkChargeParticleEffect;
import net.minecraft.particle.ShriekParticleEffect;
import net.minecraft.particle.TintedParticleEffect;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import com.mojang.serialization.JsonOps;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.Optional;

/** Resolves effect arguments and representative textures at the client boundary. */
public final class VanillaParticleEffects
{
    private VanillaParticleEffects()
    {}

    public static ParticleEffect resolve(ParticleSettings settings)
    {
        if (settings.particle == null || !Registries.PARTICLE_TYPE.containsId(settings.particle))
        {
            return null;
        }

        ParticleType<?> type = Registries.PARTICLE_TYPE.get(settings.particle);
        String args = settings.arguments == null ? "" : settings.arguments.trim();

        try
        {
            if (args.startsWith("{"))
            {
                return decode(type, JsonParser.parseString(args));
            }

            if (args.isEmpty())
            {
                if (type == ParticleTypes.DUST) return DustParticleEffect.DEFAULT;
                if (type == ParticleTypes.DUST_COLOR_TRANSITION) return DustColorTransitionParticleEffect.DEFAULT;
                if (type == ParticleTypes.ENTITY_EFFECT) return TintedParticleEffect.create(ParticleTypes.ENTITY_EFFECT, -1);
                if (type == ParticleTypes.FLASH) return TintedParticleEffect.create(ParticleTypes.FLASH, -1);
                if (type == ParticleTypes.TINTED_LEAVES) return TintedParticleEffect.create(ParticleTypes.TINTED_LEAVES, -1);
                if (type == ParticleTypes.SCULK_CHARGE) return new SculkChargeParticleEffect(0F);
                if (type == ParticleTypes.SHRIEK) return new ShriekParticleEffect(0);
                if (type == ParticleTypes.ITEM) return new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.STONE));

                /* Some formerly simple effects now carry optional parameters. Let Minecraft supply their defaults. */
                ParticleEffect defaults = decode(type, new JsonObject());

                if (defaults != null)
                {
                    return defaults;
                }
            }

            Identifier id = Identifier.tryParse(args);

            if (type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST
                || type == ParticleTypes.DUST_PILLAR || type == ParticleTypes.BLOCK_CRUMBLE)
            {
                if (args.isEmpty() || id != null && Registries.BLOCK.containsId(id))
                {
                    ParticleType<BlockStateParticleEffect> blockType = type == ParticleTypes.BLOCK ? ParticleTypes.BLOCK
                        : type == ParticleTypes.BLOCK_MARKER ? ParticleTypes.BLOCK_MARKER
                        : type == ParticleTypes.FALLING_DUST ? ParticleTypes.FALLING_DUST
                        : type == ParticleTypes.DUST_PILLAR ? ParticleTypes.DUST_PILLAR : ParticleTypes.BLOCK_CRUMBLE;

                    return new BlockStateParticleEffect(blockType, args.isEmpty() ? Blocks.STONE.getDefaultState() : Registries.BLOCK.get(id).getDefaultState());
                }

                return null;
            }

            if (type == ParticleTypes.ITEM && id != null && Registries.ITEM.containsId(id))
            {
                return new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Registries.ITEM.get(id)));
            }

            return type instanceof ParticleEffect effect ? effect : null;
        }
        catch (RuntimeException e)
        {
            return null;
        }
    }

    private static ParticleEffect decode(ParticleType<?> type, JsonElement arguments)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        return type.getCodec().codec().parse(client.world == null ? JsonOps.INSTANCE : client.world.getRegistryManager().getOps(JsonOps.INSTANCE),
            arguments).result().orElse(null);
    }

    public static Link texture(Identifier particle)
    {
        if (particle == null)
        {
            return null;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        Optional<Resource> resource = client.getResourceManager().getResource(
            Identifier.of(particle.getNamespace(), "particles/" + particle.getPath() + ".json"));

        if (resource.isEmpty())
        {
            return null;
        }

        try (Reader reader = resource.get().getReader())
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

            Identifier texture = Identifier.of(sprite.getNamespace(), "textures/particle/" + sprite.getPath() + ".png");

            return client.getResourceManager().getResource(texture).isPresent()
                ? new Link(texture.getNamespace(), texture.getPath()) : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }
}
