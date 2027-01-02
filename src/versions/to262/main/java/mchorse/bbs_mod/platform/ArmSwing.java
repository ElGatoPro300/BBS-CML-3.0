package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** The swing of the arm of an entity: where it is, and how it starts. */
public final class ArmSwing
{
    private ArmSwing()
    {}

    public static boolean isOffhand(LivingEntity entity)
    {
        return entity.swingingArm == InteractionHand.OFF_HAND;
    }

    public static float progress(LivingEntity entity)
    {
        return entity.attackAnim;
    }

    public static float progress(LivingEntity entity, float delta)
    {
        return entity.getAttackAnim(delta);
    }

    /** @return the tick of the swing, to tell {@link #hasStarted} the next time */
    public static int tick(LivingEntity entity)
    {
        return entity.swingTime;
    }

    public static boolean hasStarted(LivingEntity entity, int lastTick)
    {
        return entity.swingTime == -1;
    }

    public static void start(LivingEntity entity, boolean tellItself)
    {
        entity.swing(InteractionHand.MAIN_HAND, tellItself);
    }

    /** The swing of a player that hits. */
    public static void hit(Player player)
    {
        player.swing(InteractionHand.MAIN_HAND);
    }

    /** The swing of a player that uses what is in the hand. */
    public static void use(Player player, InteractionHand hand)
    {
        player.swing(hand);
    }

    public static void set(LivingEntity entity, float previous, float current)
    {
        entity.oAttackAnim = previous;
        entity.attackAnim = current;
    }

    public static void set(LivingEntity entity, InteractionHand hand, float previous, float current)
    {
        entity.swingingArm = hand;
        set(entity, previous, current);
    }

    /** Swings as {@code source} does. */
    public static void follow(LivingEntity entity, IEntity source)
    {
        set(entity, source.getPlayerAnimationState().has(PlayerAnimationState.SWINGING_OFFHAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
            source.getHandSwingProgress(0F), source.getHandSwingProgress(1F));
    }

    /** @return what puts the swing back as it is now */
    public static Runnable keep(LivingEntity entity)
    {
        float previous = entity.oAttackAnim;
        float current = entity.attackAnim;

        return () -> set(entity, previous, current);
    }
}
