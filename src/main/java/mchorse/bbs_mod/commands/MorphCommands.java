package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.command.EntitySelector;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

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
    public static LiteralArgumentBuilder<ServerCommandSource> buildNode(Predicate<ServerCommandSource> hasPermissions)
    {
        LiteralArgumentBuilder<ServerCommandSource> morph = CommandManager.literal("morph")
            .requires(hasPermissions);

        RequiredArgumentBuilder<ServerCommandSource, EntitySelector> target = CommandManager.argument("target", EntityArgumentType.players());
        RequiredArgumentBuilder<ServerCommandSource, String> form = CommandManager.argument("form", StringArgumentType.greedyString());

        morph.then(target
            .executes(MorphCommands::demorphPlayers)
            .then(form.executes(MorphCommands::morphPlayers)));

        morph.then(CommandManager.literal("entity")
            .executes(MorphCommands::morphEntity));

        morph.then(CommandManager.literal("on_head")
            .executes(MorphCommands::equipOnHead));

        return morph;
    }

    private static int demorphPlayers(CommandContext<ServerCommandSource> source) throws CommandSyntaxException
    {
        Collection<ServerPlayerEntity> players = EntityArgumentType.getPlayers(source, "target");

        for (ServerPlayerEntity player : players)
        {
            ServerNetwork.sendMorphToTracked(player, null);
            Morph.getMorph(player).setForm(null);
        }

        return players.size();
    }

    private static int morphPlayers(CommandContext<ServerCommandSource> source) throws CommandSyntaxException
    {
        Collection<ServerPlayerEntity> players = EntityArgumentType.getPlayers(source, "target");
        String formData = StringArgumentType.getString(source, "form");

        try
        {
            Form form = FormUtils.fromData(DataToString.mapFromString(formData));

            for (ServerPlayerEntity player : players)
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

    private static int morphEntity(CommandContext<ServerCommandSource> source)
    {
        Entity entity = source.getSource().getEntity();

        if (entity instanceof ServerPlayerEntity player)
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

    private static int equipOnHead(CommandContext<ServerCommandSource> source)
    {
        if (source.getSource().getEntity() instanceof LivingEntity livingEntity)
        {
            ItemStack stack = livingEntity.getEquippedStack(EquipmentSlot.MAINHAND);

            if (!stack.isEmpty())
            {
                livingEntity.equipStack(EquipmentSlot.HEAD, stack.copy());
            }
        }

        return 1;
    }

    private MorphCommands()
    {}
}
