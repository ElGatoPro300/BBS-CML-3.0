package mchorse.bbs_mod.cubic.animation;

import java.util.List;

/** Pure state selection shared by recorded players and live morphs. */
public final class PlayerActionSelector
{
    public static final List<String> EXTRA_ACTIONS = List.of("swimming", "swimming_idle", "crawling", "flying", "flying_idle", "elytra",
        "riding", "riding_idle", "sleeping", "riptide", "blocking", "bow", "crossbow_charge", "crossbow_hold", "throw_spear", "spyglass", "toot_horn", "brush", "drink", "bundle", "spear_charge", "stab");

    private PlayerActionSelector()
    {}

    public static String select(PlayerAnimationState state, boolean moves, boolean sneaking, boolean grounded, double verticalSpeed, float fallDistance, boolean sprinting)
    {
        if (state.isDead())
        {
            return "dying";
        }

        if (state.isSleeping())
        {
            return "sleeping";
        }

        if (state.has(PlayerAnimationState.RIPTIDE) || state.pose().equals("SPIN_ATTACK"))
        {
            return "riptide";
        }

        if (state.isFlying())
        {
            return "elytra";
        }

        if (state.isSwimming())
        {
            return state.has(PlayerAnimationState.TOUCHING_WATER) ? (moves ? "swimming" : "swimming_idle") : "crawling";
        }

        if (state.has(PlayerAnimationState.RIDING))
        {
            return moves ? "riding" : "riding_idle";
        }

        if (state.has(PlayerAnimationState.CREATIVE_FLYING))
        {
            return moves ? "flying" : "flying_idle";
        }

        if (sneaking || state.pose().equals("CROUCHING"))
        {
            return moves ? "crouching" : "crouching_idle";
        }

        if (!grounded && verticalSpeed < 0D && fallDistance > 1.25F)
        {
            return "falling";
        }

        return sprinting && moves ? "sprinting" : (moves ? "running" : "idle");
    }

    public static boolean canJump(PlayerAnimationState state)
    {
        return !state.isDead() && !state.isSleeping() && !state.isSwimming() && !state.isFlying()
            && !state.has(PlayerAnimationState.RIDING | PlayerAnimationState.CREATIVE_FLYING | PlayerAnimationState.RIPTIDE);
    }

    public static String itemAction(String useAction)
    {
        return switch (useAction)
        {
            case "BLOCK" -> "blocking";
            case "BOW" -> "bow";
            case "CROSSBOW" -> "crossbow_charge";
            case "TRIDENT" -> "throw_spear";
            case "SPEAR" -> "spear_charge";
            case "SPYGLASS" -> "spyglass";
            case "TOOT_HORN" -> "toot_horn";
            case "BRUSH" -> "brush";
            case "BUNDLE" -> "bundle";
            case "EAT" -> "consume";
            case "DRINK" -> "drink";
            default -> "";
        };
    }
}
