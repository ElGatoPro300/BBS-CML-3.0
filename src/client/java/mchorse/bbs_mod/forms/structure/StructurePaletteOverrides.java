package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.platform.GameRegistries;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses and applies non-destructive {@code from=to} block replacement rules
 * (e.g. {@code minecraft:oak_planks=minecraft:spruce_planks} or state-specific
 * {@code minecraft:redstone_lamp[lit=false]=minecraft:redstone_lamp[lit=true]}).
 */
public final class StructurePaletteOverrides
{
    private final List<Rule> rules;

    private StructurePaletteOverrides(List<Rule> rules)
    {
        this.rules = rules;
    }

    public static StructurePaletteOverrides parse(String spec)
    {
        if (spec == null || spec.trim().isEmpty())
        {
            return new StructurePaletteOverrides(List.of());
        }

        List<Rule> parsed = new ArrayList<>();
        String[] entries = spec.split("[,;\r\n]+");

        for (String raw : entries)
        {
            String line = raw.trim();

            if (line.isEmpty())
            {
                continue;
            }

            int eq = findSplitEquals(line);

            if (eq <= 0 || eq >= line.length() - 1)
            {
                continue;
            }

            String left = line.substring(0, eq).trim();
            String right = line.substring(eq + 1).trim();
            Rule rule = parseRule(left, right);

            if (rule != null)
            {
                parsed.add(rule);
            }
        }

        return new StructurePaletteOverrides(parsed);
    }

    public boolean isEmpty()
    {
        return this.rules.isEmpty();
    }

    public BlockState apply(BlockState original)
    {
        if (original == null || this.rules.isEmpty())
        {
            return original;
        }

        BlockState current = original;

        for (Rule rule : this.rules)
        {
            if (rule.matches(current))
            {
                current = rule.replace(current);
            }
        }

        return current;
    }

    private static int findSplitEquals(String line)
    {
        int bracketDepth = 0;

        for (int i = 0; i < line.length(); i++)
        {
            char c = line.charAt(i);

            if (c == '[')
            {
                bracketDepth += 1;
            }
            else if (c == ']')
            {
                bracketDepth = Math.max(0, bracketDepth - 1);
            }
            else if (c == '=' && bracketDepth == 0)
            {
                return i;
            }
        }

        return -1;
    }

    private static Rule parseRule(String left, String right)
    {
        try
        {
            BlockState matchState = parseState(left);
            BlockState targetState = parseState(right);

            if (matchState == null || targetState == null)
            {
                return null;
            }

            boolean matchExactState = left.indexOf('[') >= 0;
            boolean targetExactState = right.indexOf('[') >= 0;

            return new Rule(matchState, targetState, matchExactState, targetExactState);
        }
        catch (Exception ignored)
        {
            return null;
        }
    }

    public static BlockState parseState(String spec)
    {
        if (spec == null || spec.isEmpty())
        {
            return null;
        }

        if (spec.indexOf('[') >= 0)
        {
            try
            {
                return BlockStateParser.parseForBlock(GameRegistries.blocks(), spec, false).blockState();
            }
            catch (Exception ignored)
            {
                return null;
            }
        }

        ResourceLocation id = ResourceLocation.tryParse(spec);

        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id))
        {
            return null;
        }

        Block block = GameRegistries.value(BuiltInRegistries.BLOCK, id);

        return block.defaultBlockState();
    }

    private record Rule(BlockState match, BlockState target, boolean matchExactState, boolean targetExactState)
    {
        boolean matches(BlockState candidate)
        {
            if (this.matchExactState)
            {
                return candidate.equals(this.match);
            }

            return candidate.getBlock() == this.match.getBlock();
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        BlockState replace(BlockState candidate)
        {
            BlockState result = this.target;

            if (!this.targetExactState)
            {
                for (Property property : candidate.getProperties())
                {
                    if (result.hasProperty(property))
                    {
                        result = result.setValue(property, candidate.getValue(property));
                    }
                }
            }

            return result;
        }
    }
}
