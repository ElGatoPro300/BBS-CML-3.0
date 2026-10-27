package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Animator class
 * 
 * This class is responsible for applying currently running actions onto 
 * form (more specifically onto an armature).
 */
public class Animator implements IAnimator
{
    /* Actions */
    public ActionPlayback idle;
    public ActionPlayback running;
    public ActionPlayback sprinting;
    public ActionPlayback crouching;
    public ActionPlayback crouchingIdle;
    public ActionPlayback dying;
    public ActionPlayback falling;

    public ActionPlayback jump1;
    public ActionPlayback jump2;
    public ActionPlayback swipe;
    public ActionPlayback hurt;
    public ActionPlayback land;
    public ActionPlayback shoot;
    public ActionPlayback consume;

    public ActionPlayback basePre;
    public ActionPlayback basePost;

    /* Action pipeline properties */
    public ActionPlayback active;
    public ActionPlayback lastActive;
    public List<ActionPlayback> actions = new ArrayList<>();

    public double prevX = Float.MAX_VALUE;
    public double prevZ = Float.MAX_VALUE;
    public double prevMY;
    public float prevHandSwing;

    /* States */
    public boolean wasOnGround = true;
    public int jumpingCounter;

    private IModelInstance model;
    private final Map<String, ActionPlayback> extraActions = new HashMap<>();
    private final Map<String, ActionPlayback> configuredActions = new HashMap<>();
    private String activeRole = "idle";
    private String itemRole;
    private ActionPlayback itemAction;
    private int previousHurt;

    @Override
    public List<String> getActions()
    {
        List<String> names = new ArrayList<>(Arrays.asList(
            "idle", "running", "sprinting", "crouching", "crouching_idle", "dying", "falling",
            "swipe", "jump", "hurt", "land", "shoot", "consume", "base_pre", "base_post"
        ));

        names.addAll(PlayerActionSelector.EXTRA_ACTIONS);

        return names;
    }

    @Override
    public void setup(IModelInstance model, ActionsConfig actions, boolean fade)
    {
        this.model = model;

        this.idle = this.configureAction("idle", actions, true, 1);
        this.running = this.configureAction("running", actions, true, 1);
        this.sprinting = this.configureAction("sprinting", actions, true, 1);
        this.crouching = this.configureAction("crouching", actions, true, 1);
        this.crouchingIdle = this.configureAction("crouching_idle", actions, true, 1);
        this.dying = this.configureAction("dying", actions, false, 1);
        this.falling = this.configureAction("falling", actions, true, 1);

        this.swipe = this.configureAction("swipe", actions, false, 1);
        this.jump1 = this.configureAction("jump", actions, false, 2);
        this.jump2 = this.configureAction("jump_alt", actions, false, 2);
        this.hurt = this.configureAction("hurt", actions, false, 3);
        this.land = this.configureAction("land", actions, false, 1);
        this.shoot = this.configureAction("shoot", actions, true, 1);
        this.consume = this.configureAction("consume", actions, true, 1);

        this.basePre = this.configureAction("base_pre", actions, true, 1);
        this.basePost = this.configureAction("base_post", actions, true, 1);

        for (String name : PlayerActionSelector.EXTRA_ACTIONS)
        {
            this.extraActions.put(name, this.configureAction(name, actions, true, 1));
        }

        if (!fade)
        {
            this.setActiveAction(this.idle);

            if (this.idle != null)
            {
                this.idle.resetFade();
            }
        }
    }

    /**
     * Create an action with default priority
     */
    public ActionPlayback createAction(ActionPlayback old, ActionConfig config, boolean looping)
    {
        return this.createAction(old, config, looping, 1);
    }

    /**
     * Create an action playback based on given arguments. This method
     * is used for creating actions so it was easier to tell which
     * actions are missing. Beside that, you can pass an old action so
     * in form merging situation it wouldn't interrupt animation.
     */
    public ActionPlayback createAction(ActionPlayback old, ActionConfig config, boolean looping, int priority)
    {
        return ActionPlaybackFactory.create(this.model, old, config, looping, priority);
    }

    private ActionPlayback configureAction(String role, ActionsConfig config, boolean looping, int priority)
    {
        ActionPlayback previous = this.configuredActions.get(role);
        ActionPlayback next = this.createAction(previous, config.getConfig(role), looping, priority);
        this.configuredActions.put(role, next);

        if (role.equals(this.activeRole) && previous != next)
        {
            if (next == null)
            {
                this.active = null;
                this.lastActive = null;
            }
            else
            {
                this.setActiveAction(next);
            }
        }
        if (role.equals(this.itemRole))
        {
            this.itemAction = next;
        }
        if (previous != null && previous != next)
        {
            int index = this.actions.indexOf(previous);
            if (index >= 0)
            {
                if (next == null)
                {
                    this.actions.remove(index);
                }
                else
                {
                    this.actions.set(index, next);
                }
            }
        }
        return next;
    }

    private String getConfiguredRole(ActionPlayback action)
    {
        for (Map.Entry<String, ActionPlayback> entry : this.configuredActions.entrySet())
        {
            if (entry.getValue() == action)
            {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * Update animator. This method is responsible for updating action 
     * pipeline and also change current actions based on entity's state.
     */
    @Override
    public void update(IEntity target)
    {
        /* Fix issue with forms sudden running action */
        if (this.prevX == Float.MAX_VALUE)
        {
            this.prevX = target.getX();
            this.prevZ = target.getZ();
        }

        this.controlActions(target);

        if (this.itemAction != null)
        {
            this.itemAction.update();
        }

        /* Update primary actions */
        if (this.basePre != null)
        {
            this.basePre.update();
        }

        if (this.basePost != null)
        {
            this.basePost.update();
        }

        if (this.active != null)
        {
            this.active.update();
        }

        if (this.lastActive != null)
        {
            this.lastActive.update();
        }

        /* Update secondary actions */
        Iterator<ActionPlayback> it = this.actions.iterator();

        while (it.hasNext())
        {
            ActionPlayback action = it.next();

            action.update();

            if (action.finishedFading() && action.isFadingModeOut())
            {
                action.stopFade();
                it.remove();
            }
        }
    }

    /**
     * This method is designed specifically to isolate any controlling 
     * code (i.e. the ones that is responsible for switching between 
     * actions).
     */
    protected void controlActions(IEntity target)
    {
        Vec3 velocity = target.getVelocity();
        double dx = target.getX() - this.prevX;
        double dz = target.getZ() - this.prevZ;
        final float threshold = 0.01F;
        boolean moves = Math.abs(dx) > threshold || Math.abs(dz) > threshold;

        PlayerAnimationState state = target.getPlayerAnimationState();
        String selected = PlayerActionSelector.select(state, moves, target.isSneaking(), target.isOnGround(), velocity.y, target.getFallDistance(), target.isSprinting());
        ActionPlayback primary = this.getPrimaryAction(selected);

        if (primary == null && selected.equals("elytra"))
        {
            primary = this.extraActions.get("flying");
        }

        if (primary == null && selected.equals("crawling"))
        {
            primary = this.extraActions.get("swimming");
        }

        this.setActiveAction(primary == null ? (moves ? this.running : this.idle) : primary);
        this.updateItemAction(target, state);

        if (target.getHurtTimer() > this.previousHurt && !target.isLiveHurtAnimationSuppressed())
        {
            this.addAction(this.hurt);
        }

        this.previousHurt = target.getHurtTimer();

        if (PlayerActionSelector.canJump(state))
        {
            if (target.isOnGround() && !this.wasOnGround && this.prevMY < -0.5D)
            {
                this.addAction(this.land);
            }

            if (!target.isOnGround() && this.wasOnGround && velocity.y > 0.2D)
            {
                this.addAction(this.jumpingCounter % 2 == 0 && this.jump2 != null ? this.jump2 : this.jump1);
                this.jumpingCounter += 1;
            }
        }

        float handSwingProgress = target.getHandSwingProgress(0F);

        if (handSwingProgress < this.prevHandSwing)
        {
            this.prevHandSwing = 0;
        }

        if (handSwingProgress > 0 && this.prevHandSwing == 0)
        {
            String swingType = PlayerAnimationAdapter.getSwingType(target).name();

            if (!swingType.equals("NONE"))
            {
                ActionPlayback stab = this.extraActions.get("stab");
                this.addAction(swingType.equals("STAB") && stab != null ? stab : this.swipe);
            }
        }

        this.prevX = target.getX();
        this.prevZ = target.getZ();
        this.prevMY = velocity.y;
        this.prevHandSwing = handSwingProgress;

        this.wasOnGround = target.isOnGround();
    }

    private ActionPlayback getPrimaryAction(String name)
    {
        return switch (name)
        {
            case "idle" -> this.idle;
            case "running" -> this.running;
            case "sprinting" -> this.sprinting == null ? this.running : this.sprinting;
            case "crouching" -> this.crouching;
            case "crouching_idle" -> this.crouchingIdle;
            case "dying" -> this.dying;
            case "falling" -> this.falling;
            default -> this.extraActions.get(name);
        };
    }

    private void updateItemAction(IEntity target, PlayerAnimationState state)
    {
        String name = "";
        ItemStack main = target.getEquipmentStack(EquipmentSlot.MAINHAND);
        ItemStack off = target.getEquipmentStack(EquipmentSlot.OFFHAND);

        if (state.has(PlayerAnimationState.USING_ITEM))
        {
            name = PlayerActionSelector.itemAction(PlayerAnimationAdapter.getUseAction(target).name());
        }
        else if (state.has(PlayerAnimationState.CROSSBOW_HOLD) || (state.useAction().isEmpty()
            && ((main.is(Items.CROSSBOW) && CrossbowItem.isCharged(main)) || (off.is(Items.CROSSBOW) && CrossbowItem.isCharged(off)))))
        {
            name = "crossbow_hold";
        }

        ActionPlayback next = name.equals("consume") ? this.consume : this.extraActions.get(name);

        if (next == null && name.equals("drink"))
        {
            next = this.consume;
        }

        if (next == null && name.equals("bow"))
        {
            next = this.shoot;
        }

        if (state.isSleeping() || state.isDead())
        {
            next = null;
        }

        if (next != this.itemAction)
        {
            this.itemAction = next;
            this.itemRole = next == null ? null : this.getConfiguredRole(next);

            if (next != null)
            {
                next.rewind();
                next.fadeIn();
            }
        }
    }

    /**
     * Set current active (primary) action 
     */
    public void setActiveAction(ActionPlayback action)
    {
        if (this.active == action || action == null)
        {
            return;
        }

        if (this.active != null && action.priority < this.active.priority)
        {
            return;
        }

        if (this.active != null)
        {
            this.lastActive = this.active;
        }

        this.active = action;
        this.activeRole = this.getConfiguredRole(action);
        this.active.rewind();
        this.active.fadeIn();
    }

    public void addAction(ActionPlayback action)
    {
        this.addAction(action, true);
    }

    /**
     * Add an additional secondary action to the playback 
     */
    public void addAction(ActionPlayback action, boolean rewind)
    {
        if (action == null)
        {
            return;
        }

        if (this.actions.contains(action))
        {
            if (rewind)
            {
                action.rewind();
            }

            return;
        }

        action.rewind();
        action.fadeIn();
        this.actions.add(action);
    }

    /**
     * Apply currently running action pipeline onto given armature
     */
    @Override
    public void applyActions(IEntity target, IModelInstance armature, float transition)
    {
        if (this.basePre != null)
        {
            this.basePre.apply(target, armature.getModel(), transition, 1F, false);
        }

        if (this.lastActive != null && this.active != null && this.active.isFading())
        {
            this.lastActive.apply(target, armature.getModel(), transition, 1F, false);
        }

        if (this.active != null)
        {
            float fade = this.active.isFading() ? this.active.getFadeFactor(transition) : 1F;

            this.active.apply(target, armature.getModel(), transition, fade, false);
        }

        if (this.basePost != null)
        {
            this.basePost.apply(target, armature.getModel(), transition, 1F, false);
        }

        if (this.itemAction != null)
        {
            this.itemAction.apply(target, armature.getModel(), transition, this.itemAction.isFading() ? this.itemAction.getFadeFactor(transition) : 1F, true);
        }

        for (ActionPlayback action : this.actions)
        {
            if (action.isFading())
            {
                action.apply(target, armature.getModel(), transition, action.getFadeFactor(transition), true);
            }
            else
            {
                action.apply(target, armature.getModel(), transition, 1F, true);
            }
        }
    }

    @Override
    public void playAnimation(String name)
    {
        Animation animation = this.model.getAnimations().get(name);

        this.addAction(new ActionPlayback(animation, new ActionConfig(), false, -1));
    }
}
