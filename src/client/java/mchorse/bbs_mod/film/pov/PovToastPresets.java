package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Reference template coverage expressed through native, exportable translation/keybind components. */
public final class PovToastPresets
{
    public record Entry(String id, String type, String messageKey, String item, String frame, String icon)
    {}

    private static final List<Entry> ENTRIES = List.of(
        advancement("story/mine_stone", "wooden_pickaxe", "task"),
        advancement("story/upgrade_tools", "stone_pickaxe", "task"),
        advancement("story/smelt_iron", "iron_ingot", "task"),
        advancement("story/obtain_armor", "iron_chestplate", "task"),
        advancement("story/lava_bucket", "lava_bucket", "task"),
        advancement("story/iron_tools", "iron_pickaxe", "task"),
        advancement("story/deflect_arrow", "shield", "task"),
        advancement("story/form_obsidian", "obsidian", "task"),
        advancement("story/mine_diamond", "diamond", "task"),
        advancement("story/enter_the_nether", "flint_and_steel", "task"),
        advancement("story/shiny_gear", "diamond_chestplate", "goal"),
        advancement("story/enchant_item", "enchanting_table", "task"),
        advancement("story/cure_zombie_villager", "golden_apple", "goal"),
        advancement("story/follow_ender_eye", "ender_eye", "task"),
        advancement("story/enter_the_end", "end_stone", "task"),
        advancement("end/kill_dragon", "dragon_head", "challenge"),
        advancement("adventure/kill_a_mob", "iron_sword", "task"),
        advancement("adventure/kill_all_mobs", "diamond_sword", "challenge"),
        advancement("nether/return_to_sender", "ghast_tear", "challenge"),
        advancement("nether/uneasy_alliance", "ghast_tear", "challenge"),
        advancement("adventure/sniper_duel", "bow", "challenge"),
        advancement("adventure/bullseye", "target", "challenge"),
        advancement("nether/all_effects", "beacon", "challenge"),
        advancement("adventure/hero_of_the_village", "totem_of_undying", "challenge"),
        advancement("adventure/totem_of_undying", "totem_of_undying", "goal"),
        advancement("end/levitate", "shulker_shell", "challenge"),
        advancement("nether/fast_travel", "netherrack", "challenge"),
        recipe("crafting_table"), recipe("furnace"), recipe("chest"), recipe("oak_planks"),
        recipe("bread"), recipe("golden_apple"), recipe("iron_pickaxe"), recipe("diamond_sword"),
        tutorial("move", "MOVEMENT_KEYS"), tutorial("look", "MOUSE"), tutorial("punch_tree", "TREE"),
        tutorial("open_inventory", "RECIPE_BOOK"),
        new Entry("craft_workbench", "tutorial", "block.minecraft.crafting_table", "", "", "WOODEN_PLANKS"),
        new Entry("screenshot", "system", "screenshot.success", "painting", "", ""),
        new Entry("world_saved", "system", "commands.save.success", "writable_book", "", ""),
        new Entry("narrator", "system", "narrator.toast.enabled", "bell", "", ""));

    private static Entry advancement(String id, String item, String frame)
    {
        return new Entry(id, "advancement", "advancements." + id.replace('/', '.') + ".title", item, frame, "");
    }

    private static Entry recipe(String item)
    {
        return new Entry(item, "recipe", "", item, "", "");
    }

    private static Entry tutorial(String id, String icon)
    {
        return new Entry(id, "tutorial", "tutorial." + id + ".title", "", "", icon);
    }

    public static List<Entry> entries()
    {
        return ENTRIES;
    }

    public static Component label(Entry entry)
    {
        return entry.type().equals("recipe") ? item(entry).getHoverName() : message(entry);
    }

    private static ItemStack item(Entry entry)
    {
        return entry.item().isEmpty() ? ItemStack.EMPTY : new ItemStack(GameRegistries.value(BuiltInRegistries.ITEM, Ids.of("minecraft", entry.item())));
    }

    private static Component heading(Entry entry)
    {
        return switch (entry.type())
        {
            case "advancement" -> Component.translatable("advancements.toast." + entry.frame());
            case "recipe" -> Component.translatable("recipe.toast.title");
            case "tutorial" -> message(entry);
            default -> message(entry);
        };
    }

    private static Component message(Entry entry)
    {
        if (entry.type().equals("recipe"))
        {
            return item(entry).getHoverName();
        }
        if (entry.id().equals("screenshot"))
        {
            return Component.translatable(entry.messageKey(), Component.literal("screenshot.png"));
        }
        if (entry.type().equals("tutorial"))
        {
            return switch (entry.id())
            {
                case "move" -> Component.translatable(entry.messageKey(), Component.keybind("key.forward"), Component.keybind("key.left"),
                    Component.keybind("key.back"), Component.keybind("key.right"));
                default -> Component.translatable(entry.messageKey());
            };
        }
        return Component.translatable(entry.messageKey());
    }

    public static void apply(PovToastClip clip, Entry entry)
    {
        float tick = clip.sourceOffset.get();
        clip.type.set(entry.type());
        clip.tutorialIcon.set(entry.icon().isEmpty() ? "MOVEMENT_KEYS" : entry.icon());
        clip.heading.removeAll();
        clip.message.removeAll();
        clip.item.removeAll();
        clip.progress.removeAll();
        clip.progressVisible.removeAll();
        clip.headingColor.removeAll();
        clip.heading.insert(tick, PovClientText.capture(heading(entry)));
        Component message = entry.type().equals("tutorial") ? switch (entry.id())
        {
            case "move" -> Component.translatable("tutorial.move.description", Component.keybind("key.jump"));
            case "punch_tree" -> Component.translatable("tutorial.punch_tree.description", Component.keybind("key.attack"));
            case "open_inventory" -> Component.translatable("tutorial.open_inventory.description", Component.keybind("key.inventory"));
            case "craft_workbench" -> Component.translatable("recipe.toast.description");
            default -> Component.translatable("tutorial." + entry.id() + ".description");
        } : entry.type().equals("system") ? Component.empty() : message(entry);
        clip.message.insert(tick, PovClientText.capture(message));
        clip.item.insert(tick, HotbarClientItems.encode(item(entry)));
        boolean dark = entry.type().equals("recipe") || entry.type().equals("tutorial");
        clip.headingColor.insert(tick, Color.rgba(entry.frame().equals("challenge") ? 0xFFFF88FF : dark ? 0xFF500050 : 0xFFFFFF00));
        clip.recorded.set(false);
    }

    private PovToastPresets()
    {}
}
