package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** The game rule that lets the players that are not operators use the editor. */
public final class EditingRule
{
    private final GameRule<Boolean> rule = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(Ids.of(BBSMod.MOD_ID, "bbs_editing"));

    public boolean isOn(MinecraftServer server)
    {
        return server.overworld().getGameRules().get(this.rule);
    }
}
