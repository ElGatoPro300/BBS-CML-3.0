package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRules;

/** The game rule that lets the players that are not operators use the editor. */
public final class EditingRule
{
    private final GameRules.Key<GameRules.BooleanValue> key = GameRuleRegistry.register("bbsEditing", GameRules.Category.MISC, GameRuleFactory.createBooleanRule(true));

    public boolean isOn(MinecraftServer server)
    {
        return server.overworld().getGameRules().getRule(this.key).get();
    }
}
