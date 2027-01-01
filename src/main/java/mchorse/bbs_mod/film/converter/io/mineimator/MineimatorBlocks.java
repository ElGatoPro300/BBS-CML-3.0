package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.platform.GameRegistries;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The blocks of the game that the ones of a project are. */
final class MineimatorBlocks
{
    private static final String VARIANT = "variant";

    private MineimatorBlocks()
    {}

    /** @return {@code null} when the game has nothing like it */
    static BlockState getState(MineimatorInstallation installation, JsonObject block)
    {
        String name = MineimatorProjectReader.string(block, "name", "");
        Map<String, String> state = new HashMap<>();

        for (Map.Entry<String, JsonElement> entry : MineimatorProjectReader.object(block, "state").entrySet())
        {
            if (entry.getValue().isJsonPrimitive())
            {
                state.put(entry.getKey(), entry.getValue().getAsString());
            }
        }

        String id = installation.getBlock(name, state);
        Block found = id == null ? null : getBlock(id);

        if (found == null)
        {
            /* Without the lists of Mine-imator, most of its blocks are named as the ones of the game */
            String variant = state.getOrDefault(VARIANT, "");

            for (String guess : List.of(variant + "_" + name, variant, name))
            {
                found = found == null ? getBlock(guess) : found;
            }
        }

        if (found == null)
        {
            return null;
        }

        BlockState result = found.defaultBlockState();

        for (Property<?> property : result.getProperties())
        {
            result = with(result, property, state.get(property.getName()));
        }

        return result;
    }

    private static Block getBlock(String name)
    {
        ResourceLocation id = name.isEmpty() ? null : ResourceLocation.tryParse(name);

        return id != null && BuiltInRegistries.BLOCK.containsKey(id) ? GameRegistries.value(BuiltInRegistries.BLOCK, id) : null;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value)
    {
        return value == null ? state : property.getValue(value).map((parsed) -> state.setValue(property, parsed)).orElse(state);
    }
}
