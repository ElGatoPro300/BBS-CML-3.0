package mchorse.bbs_mod.api.adapter.hud;

import mchorse.bbs_mod.api.adapter.replays.ReplayTrackRegistry;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.platform.Players;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Capture-only replay extension. Playback never writes HUD data into an entity or real inventory. */
public final class HotbarReplayCapture
{
    public static final String TRACK = "bbs:hud";

    private HotbarReplayCapture()
    {}

    public static void register(ReplayTrackRegistry registry)
    {
        registry.register(new ReplayTrack<>(TRACK, KeyframeFactories.STRING, ReplayTrack.Category.PLAYER, "hud"),
            context -> context.entity() instanceof MCEntity wrapper && wrapper.getMcEntity() instanceof Player player
                ? DataToString.toString(capture(player), false) : null, null);
    }

    public static MapType capture(Player player)
    {
        MapType state = new MapType();
        for (int i = 0; i < 9; i++)
        {
            state.putDouble("slot_bob_" + i, player.getInventory().getItem(i).getPopTime());
            state.putString("slot_" + i, HotbarItems.encode(player.getInventory().getItem(i), player.level().registryAccess()));
        }
        state.putString("offhand", HotbarItems.encode(player.getOffhandItem(), player.level().registryAccess()));
        state.putDouble("offhand_bob", player.getOffhandItem().getPopTime());
        state.putDouble("saturation", player.getFoodData().getSaturationLevel());
        state.putDouble("selected_slot", Players.selectedSlot(player));
        state.putBool("right_offhand", player.getMainArm() == HumanoidArm.LEFT);
        state.putDouble("health", player.getHealth());
        state.putDouble("max_health", player.getMaxHealth());
        state.putDouble("absorption", player.getAbsorptionAmount());
        state.putDouble("heart_type", player.hasEffect(MobEffects.POISON) ? 1D
            : player.hasEffect(MobEffects.WITHER) ? 2D : player.isFullyFrozen() ? 4D : 0D);
        state.putBool("hardcore", player.level().getLevelData().isHardcore());
        state.putBool("regeneration", player.hasEffect(MobEffects.REGENERATION));
        state.putDouble("armor", player.getArmorValue());
        state.putDouble("hunger", player.getFoodData().getFoodLevel());
        state.putBool("hunger_effect", player.hasEffect(MobEffects.HUNGER));
        state.putDouble("air", player.getAirSupply());
        state.putDouble("experience", player.experienceProgress);
        state.putDouble("level", player.experienceLevel);
        state.putDouble("attack_cooldown", player.getAttackStrengthScale(0F));
        if (player.getVehicle() instanceof LivingEntity mount)
        {
            state.putDouble("mount_health", mount.getHealth());
            state.putDouble("mount_max_health", mount.getMaxHealth());
        }
        return state;
    }
}
