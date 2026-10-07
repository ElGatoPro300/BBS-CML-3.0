package mchorse.bbs_mod.api.adapter.hud;

import mchorse.bbs_mod.api.adapter.replays.ReplayTrackRegistry;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;

/** Capture-only replay extension. Playback never writes HUD data into an entity or real inventory. */
public final class HotbarReplayCapture
{
    public static final String TRACK = "bbs:hud";

    private HotbarReplayCapture()
    {}

    public static void register(ReplayTrackRegistry registry)
    {
        registry.register(new ReplayTrack<>(TRACK, KeyframeFactories.STRING, ReplayTrack.Category.PLAYER, "hud"),
            context -> context.entity() instanceof MCEntity wrapper && wrapper.getMcEntity() instanceof PlayerEntity player
                ? DataToString.toString(capture(player), false) : null, null);
    }

    public static MapType capture(PlayerEntity player)
    {
        MapType state = new MapType();
        for (int i = 0; i < 9; i++)
        {
            state.putDouble("slot_bob_" + i, player.getInventory().getStack(i).getBobbingAnimationTime());
            state.putString("slot_" + i, HotbarItems.encode(player.getInventory().getStack(i), player.getWorld().getRegistryManager()));
        }
        state.putString("offhand", HotbarItems.encode(player.getOffHandStack(), player.getWorld().getRegistryManager()));
        state.putDouble("offhand_bob", player.getOffHandStack().getBobbingAnimationTime());
        state.putDouble("saturation", player.getHungerManager().getSaturationLevel());
        state.putDouble("selected_slot", player.getInventory().selectedSlot);
        state.putBool("right_offhand", player.getMainArm() == Arm.LEFT);
        state.putDouble("health", player.getHealth());
        state.putDouble("max_health", player.getMaxHealth());
        state.putDouble("absorption", player.getAbsorptionAmount());
        state.putDouble("heart_type", player.hasStatusEffect(StatusEffects.POISON) ? 1D
            : player.hasStatusEffect(StatusEffects.WITHER) ? 2D : player.isFrozen() ? 4D : 0D);
        state.putBool("hardcore", player.getWorld().getLevelProperties().isHardcore());
        state.putBool("regeneration", player.hasStatusEffect(StatusEffects.REGENERATION));
        state.putDouble("armor", player.getArmor());
        state.putDouble("hunger", player.getHungerManager().getFoodLevel());
        state.putBool("hunger_effect", player.hasStatusEffect(StatusEffects.HUNGER));
        state.putDouble("air", player.getAir());
        state.putDouble("experience", player.experienceProgress);
        state.putDouble("level", player.experienceLevel);
        state.putDouble("attack_cooldown", player.getAttackCooldownProgress(0F));
        if (player.getVehicle() instanceof LivingEntity mount)
        {
            state.putDouble("mount_health", mount.getHealth());
            state.putDouble("mount_max_health", mount.getMaxHealth());
        }
        return state;
    }
}
