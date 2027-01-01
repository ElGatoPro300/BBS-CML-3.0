package mchorse.bbs_mod.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.List;

/** The patterns and the materials a trim can have, by their ids. */
public final class TrimChoices
{
    private TrimChoices()
    {}

    /** @param icon the item that gives it, which can be empty */
    public record Choice(Identifier id, Component description, ItemStack icon)
    {}

    public static List<Choice> patterns(RegistryAccess registries)
    {
        return GameRegistries.holders(GameRegistries.ofWorld(registries, Registries.TRIM_PATTERN))
            .map((entry) -> new Choice(entry.key().identifier(), entry.value().description(), icon(Ids.of(entry.key().identifier().getNamespace(), entry.key().identifier().getPath() + "_armor_trim_smithing_template"))))
            .toList();
    }

    public static List<Choice> materials(RegistryAccess registries)
    {
        return GameRegistries.holders(GameRegistries.ofWorld(registries, Registries.TRIM_MATERIAL))
            .map((entry) -> new Choice(entry.key().identifier(), entry.value().description(), icon(ingredient(entry.key().identifier()))))
            .toList();
    }

    /** The materials do not say their item any more: the ones of the game are known, and the others are called as their item. */
    private static Identifier ingredient(Identifier id)
    {
        String path = id.getPath();
        String item = switch (path)
        {
            case "iron", "gold", "copper", "netherite" -> path + "_ingot";
            case "amethyst" -> "amethyst_shard";
            case "lapis" -> "lapis_lazuli";
            case "resin" -> "resin_brick";
            default -> path;
        };

        return Ids.of(id.getNamespace(), item);
    }

    private static ItemStack icon(Identifier id)
    {
        Item item = BuiltInRegistries.ITEM.getValue(id);

        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** @return the id of the pattern of the stack, or an empty text */
    public static String pattern(ItemStack stack, RegistryAccess registries)
    {
        ArmorTrim trim = Trims.of(stack, registries);

        return trim == null ? "" : id(trim.pattern());
    }

    public static String material(ItemStack stack, RegistryAccess registries)
    {
        ArmorTrim trim = Trims.of(stack, registries);

        return trim == null ? "" : id(trim.material());
    }

    private static String id(Holder<?> entry)
    {
        return entry.unwrapKey().map((key) -> key.identifier().toString()).orElse("");
    }

    /** Changes the pattern; a stack without a trim takes the first material. Returns whether there is one with the id. */
    public static boolean setPattern(ItemStack stack, Identifier id, RegistryAccess registries)
    {
        Registry<TrimMaterial> materials = GameRegistries.ofWorld(registries, Registries.TRIM_MATERIAL);
        Holder<TrimPattern> pattern = id == null ? null : GameRegistries.holder(GameRegistries.ofWorld(registries, Registries.TRIM_PATTERN), id).orElse(null);
        ArmorTrim trim = Trims.of(stack, registries);
        Holder<TrimMaterial> material = trim != null ? trim.material() : GameRegistries.holders(materials).findFirst().orElse(null);

        return set(stack, material, pattern, registries);
    }

    /** Changes the material; a stack without a trim takes the first pattern. Returns whether there is one with the id. */
    public static boolean setMaterial(ItemStack stack, Identifier id, RegistryAccess registries)
    {
        Registry<TrimPattern> patterns = GameRegistries.ofWorld(registries, Registries.TRIM_PATTERN);
        Holder<TrimMaterial> material = id == null ? null : GameRegistries.holder(GameRegistries.ofWorld(registries, Registries.TRIM_MATERIAL), id).orElse(null);
        ArmorTrim trim = Trims.of(stack, registries);
        Holder<TrimPattern> pattern = trim != null ? trim.pattern() : GameRegistries.holders(patterns).findFirst().orElse(null);

        return set(stack, material, pattern, registries);
    }

    private static boolean set(ItemStack stack, Holder<TrimMaterial> material, Holder<TrimPattern> pattern, RegistryAccess registries)
    {
        if (material == null || pattern == null)
        {
            return false;
        }

        Trims.set(stack, new ArmorTrim(material, pattern), registries);

        return true;
    }
}
