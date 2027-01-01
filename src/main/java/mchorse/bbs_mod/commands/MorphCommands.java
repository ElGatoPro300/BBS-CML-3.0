package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.Collection;
import java.util.function.Predicate;

/**
 * Registers the {@code /bbs morph} command category (player morph/demorph, entity morph, and head equip).
 */
public final class MorphCommands
{
    public static LiteralArgumentBuilder<CommandSourceStack> buildNode(Predicate<CommandSourceStack> hasPermissions)
    {
        LiteralArgumentBuilder<CommandSourceStack> morph = Commands.literal("morph")
            .requires(hasPermissions);

        RequiredArgumentBuilder<CommandSourceStack, EntitySelector> target = Commands.argument("target", EntityArgument.players());
        RequiredArgumentBuilder<CommandSourceStack, String> form = Commands.argument("form", StringArgumentType.greedyString());

        morph.then(target
            .executes(MorphCommands::demorphPlayers)
            .then(form.executes(MorphCommands::morphPlayers)));

        morph.then(Commands.literal("entity")
            .executes(MorphCommands::morphEntity));

        morph.then(Commands.literal("on_head")
            .executes(MorphCommands::equipOnHead));

        return morph;
    }

    private static int demorphPlayers(CommandContext<CommandSourceStack> source) throws CommandSyntaxException
    {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(source, "target");

        for (ServerPlayer player : players)
        {
            ServerNetwork.sendMorphToTracked(player, null);
            Morph.getMorph(player).setForm(null);
        }

        return players.size();
    }

    private static int morphPlayers(CommandContext<CommandSourceStack> source) throws CommandSyntaxException
    {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(source, "target");
        String formData = StringArgumentType.getString(source, "form");

        try
        {
            Form form = FormUtils.fromData(DataToString.mapFromString(formData));

            for (ServerPlayer player : players)
            {
                ServerNetwork.sendMorphToTracked(player, form);
                Morph.getMorph(player).setForm(FormUtils.copy(form));
            }

            return players.size();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return -1;
    }

    private static int morphEntity(CommandContext<CommandSourceStack> source)
    {
        Entity entity = source.getSource().getEntity();

        if (entity instanceof ServerPlayer player)
        {
            Form form = Morph.getMobForm(player);

            if (form != null)
            {
                ServerNetwork.sendMorphToTracked(player, form);
                Morph.getMorph(entity).setForm(FormUtils.copy(form));
            }
        }

        return 1;
    }

    private static int equipOnHead(CommandContext<CommandSourceStack> source)
    {
        if (source.getSource().getEntity() instanceof LivingEntity livingEntity)
        {
            ItemStack stack = livingEntity.getItemBySlot(EquipmentSlot.MAINHAND);

            if (!stack.isEmpty())
            {
                livingEntity.setItemSlot(EquipmentSlot.HEAD, stack.copy());
            }
        }

        return 1;
    }

    private MorphCommands()
    {}
}
