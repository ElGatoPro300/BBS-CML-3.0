package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;

/** The swing of the arm of an entity: where it is, and how it starts. */
public final class ArmSwing
{
    private static final int USUAL_TICKS = 6;

    private ArmSwing()
    {}

    public static boolean isOffhand(LivingEntity entity)
    {
        LivingEntity.SwingDescription swing = entity.getCurrentSwing();

        return swing != null && swing.hand() == InteractionHand.OFF_HAND;
    }

    public static float progress(LivingEntity entity)
    {
        return entity.getSwingAnimation(1F);
    }

    public static float progress(LivingEntity entity, float delta)
    {
        return entity.getSwingAnimation(delta);
    }

    /** @return the tick of the swing, to tell {@link #hasStarted} the next time */
    public static int tick(LivingEntity entity)
    {
        return entity.isSwinging() ? entity.swingState.ticks : -1;
    }

    public static boolean hasStarted(LivingEntity entity, int lastTick)
    {
        return entity.isSwinging() && (lastTick == -1 || entity.swingState.ticks <= lastTick);
    }

    public static void start(LivingEntity entity, boolean tellItself)
    {
        entity.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, tellItself);
    }

    /** The swing of a player that hits. */
    public static void hit(Player player)
    {
        player.swingAndResetAttackStrength(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), true);
    }

    /** The swing of a player that uses what is in the hand. */
    public static void use(Player player, InteractionHand hand)
    {
        player.swing(hand, player.getItemInHand(hand).getInteractAnimation(), true);
    }

    public static void set(LivingEntity entity, float previous, float current)
    {
        set(entity, InteractionHand.MAIN_HAND, previous, current);
    }

    /** Without a swing going on the game draws none, so it gets the usual one. */
    public static void set(LivingEntity entity, InteractionHand hand, float previous, float current)
    {
        entity.swingState.oldAnimation = previous;
        entity.swingState.animation = current;

        if ((previous > 0F || current > 0F) && entity.swingState.currentSwing == null)
        {
            entity.swingState.currentSwing = new LivingEntity.SwingDescription(hand, SwingAnimation.DEFAULT, USUAL_TICKS);
        }
    }

    /** @return the swing of {@code source} that the game draws an arm with */
    public static LivingEntity.SwingDescription of(IEntity source)
    {
        PlayerAnimationState state = source.getPlayerAnimationState();
        InteractionHand hand = state.has(PlayerAnimationState.SWINGING_OFFHAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        int duration = Math.max(1, state.swingDuration());

        return new LivingEntity.SwingDescription(hand, new SwingAnimation(Swings.type(PlayerAnimationAdapter.getSwingType(source)), duration), duration);
    }

    /** Swings as {@code source} does. */
    public static void follow(LivingEntity entity, IEntity source)
    {
        float previous = source.getHandSwingProgress(0F);
        float current = source.getHandSwingProgress(1F);
        boolean swings = previous > 0F || current > 0F;

        entity.swingState.currentSwing = swings ? of(source) : null;
        entity.swingState.oldAnimation = swings ? previous : 0F;
        entity.swingState.animation = swings ? current : 0F;
    }

    /** @return what puts the swing back as it is now */
    public static Runnable keep(LivingEntity entity)
    {
        float previous = entity.swingState.oldAnimation;
        float current = entity.swingState.animation;
        LivingEntity.SwingDescription swing = entity.swingState.currentSwing;

        return () ->
        {
            entity.swingState.oldAnimation = previous;
            entity.swingState.animation = current;
            entity.swingState.currentSwing = swing;
        };
    }
}
