package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerView;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Animator class
 * 
 * This class is responsible for applying currently running actions onto 
 * form (more specifically onto an armature).
 */
public class Animator implements IAnimator
{
    /** Ticks the first person can go without being drawn before its pose starts over. */
    private static final int FIRST_PERSON_GAP = 20;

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
    private final AnimationBlend<ActionPlayback> primaryBlend = new AnimationBlend<>();
    private final AnimationBlend<ActionPlayback> itemBlend = new AnimationBlend<>();
    private final AnimationPoseMixer primaryPoses = new AnimationPoseMixer();
    private final AnimationPoseMixer itemPoses = new AnimationPoseMixer();
    private String previewRole;
    private final Map<String, ActionPlayback> extraActions = new HashMap<>();
    private final Map<String, ActionPlayback> configuredActions = new HashMap<>();
    private String activeRole = "idle";
    private String itemRole;
    private ActionPlayback itemAction;
    private int previousHurt;
    private ControllerPosePass controller;
    private ControllerPosePass uiController;
    private int uiAge = Integer.MIN_VALUE;
    private ControllerPosePass firstPerson;
    private int firstPersonAge = Integer.MIN_VALUE;

    @Override
    public List<String> getActions()
    {
        List<String> names = new ArrayList<>(Arrays.asList(
            "idle", "running", "sprinting", "crouching", "crouching_idle", "dying", "falling",
            "swipe", "jump", "jump_alt", "hurt", "land", "shoot", "consume", "base_pre", "base_post"
        ));

        names.addAll(PlayerActionSelector.EXTRA_ACTIONS);

        for (String name : this.configuredActions.keySet())
        {
            if (!names.contains(name)) names.add(name);
        }
        return names;
    }

    @Override
    public void setup(IModelInstance model, ActionsConfig actions, boolean fade)
    {
        if (this.model != model)
        {
            this.controller = model == null || model.getAnimationController() == null ? null : new ControllerPosePass(model.getAnimationController());
            this.uiController = this.controller == null ? null : new ControllerPosePass(model.getAnimationController(), ControllerView.UI);
            this.uiAge = Integer.MIN_VALUE;
            this.firstPerson = null;
        }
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

        Set<String> standard = new LinkedHashSet<>(Arrays.asList(
            "idle", "running", "sprinting", "crouching", "crouching_idle", "dying", "falling", "swipe", "jump", "jump_alt",
            "hurt", "land", "shoot", "consume", "base_pre", "base_post"));
        standard.addAll(PlayerActionSelector.EXTRA_ACTIONS);
        for (String name : new ArrayList<>(this.configuredActions.keySet()))
        {
            if (!standard.contains(name) && !actions.actions.containsKey(name))
            {
                ActionsConfig disabled = new ActionsConfig();
                disabled.actions.put(name, new ActionConfig(""));
                this.configureAction(name, disabled, true, 1);
                this.configuredActions.remove(name);
            }
        }
        for (String name : actions.actions.keySet())
        {
            if (!standard.contains(name)) this.configureAction(name, actions, true, 1);
        }

        if (!fade)
        {
            this.setActiveAction(this.idle);

            if (this.idle != null)
            {
                this.idle.resetFade();
                this.primaryBlend.transition(this.idle, 0F, false);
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
                this.primaryBlend.clear();
            }
            else
            {
                this.setActiveAction(next);
            }
        }
        if (role.equals(this.itemRole))
        {
            this.setItemAction(next);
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
        if (this.controller != null) this.controller.tick(target, this.model.getModel());
        /* Fix issue with forms sudden running action */
        if (this.prevX == Float.MAX_VALUE)
        {
            this.prevX = target.getX();
            this.prevZ = target.getZ();
        }

        this.controlActions(target);

        this.tickActions();
    }

    /** Advances runtime clocks without consulting an entity (also used by preview checks). */
    public void tickActions()
    {
        Set<ActionPlayback> playing = new LinkedHashSet<>(this.primaryBlend.weights(0F).keySet());
        playing.addAll(this.itemBlend.weights(0F).keySet());
        if (this.active != null) playing.add(this.active);
        if (this.itemAction != null) playing.add(this.itemAction);
        if (this.basePre != null) playing.add(this.basePre);
        if (this.basePost != null) playing.add(this.basePost);
        playing.forEach(ActionPlayback::update);
        this.primaryBlend.update();
        this.itemBlend.update();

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
        if (this.previewRole != null)
        {
            this.setActiveAction(this.configuredActions.get(this.previewRole));
            this.setItemAction(null);
            return;
        }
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

        this.setItemAction(next);
    }

    private void setItemAction(ActionPlayback next)
    {
        if (next == this.itemAction) return;
        ActionPlayback previous = this.itemAction;
        this.itemAction = next;
        this.itemRole = next == null ? null : this.getConfiguredRole(next);
        if (next != null && !this.itemBlend.weights(0F).containsKey(next))
        {
            next.rewind();
            next.syncFrom(previous);
        }
        float duration = Math.max(previous == null ? 0F : previous.exitDuration(), next == null ? 0F : next.config.fade);
        this.itemBlend.transition(next, duration, next == null ? previous.config.smooth : next.config.smooth);
    }

    /** Select a role for the isolated editor preview; null restores entity control. */
    public void preview(String role)
    {
        this.previewRole = role;
        if (role != null) this.setActiveAction(this.configuredActions.get(role));
    }

    public void setActiveAction(ActionPlayback action)
    {
        if (this.active == action || action == null) return;
        if (this.active != null && !Objects.equals(this.activeRole, this.getConfiguredRole(action))
            && !this.active.isLooping() && !this.active.hasFinished()
            && (!this.active.config.interruptible || action.priority < this.active.priority)) return;
        ActionPlayback previous = this.active;
        boolean contributing = this.primaryBlend.weights(0F).containsKey(action);
        this.lastActive = previous;
        this.active = action;
        this.activeRole = this.getConfiguredRole(action);
        if (!contributing)
        {
            action.rewind();
            action.syncFrom(previous);
        }
        action.fadeIn();
        float duration = Math.max(action.config.fade, previous == null || previous.config.fadeOut < 0F ? 0F : previous.exitDuration());
        this.primaryBlend.transition(action, duration, action.config.smooth);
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
            if (rewind && action.config.interruptible)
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
        if (target != null && target.isRenderingInUI())
        {
            this.applyActionsInUI(target, armature, transition);
            return;
        }
        this.applyActions(target, armature, transition, this.controller);
    }

    public ControllerContext controllerContext(ControllerView view)
    {
        ControllerPosePass pass = switch (view)
        {
            case WORLD -> this.controller;
            case UI -> this.uiController;
            case FIRST_PERSON -> this.firstPerson;
        };

        return pass == null ? null : pass.runtime.context;
    }

    public void applyActionsInUI(IEntity target, IModelInstance armature, float transition)
    {
        if (target != null && this.uiController != null && this.uiAge != target.getAge())
        {
            this.uiController.tick(target, armature.getModel());
            this.uiAge = target.getAge();
        }
        this.applyActions(target, armature, transition, this.uiController);
    }

    /**
     * Poses the arms as they are seen from the eyes. It runs apart from the pose of the world, which other players and mirrors see.
     *
     * @param bobbing whether the game already moves the view with the steps, which leaves out the layer of the pose that does it
     * @return the bones that are seen, or {@code null} when the model has no controller for it
     */
    public Set<String> applyFirstPerson(IEntity target, IModelInstance armature, float transition, boolean bobbing)
    {
        if (target == null || this.controller == null || this.model.getAnimationController().firstPerson.isEmpty())
        {
            return null;
        }

        int age = target.getAge();

        /* Not seen for a while: it starts over instead of going on from what the player did back then */
        if (this.firstPerson == null || age < this.firstPersonAge || age > this.firstPersonAge + FIRST_PERSON_GAP)
        {
            this.firstPerson = new ControllerPosePass(this.model.getAnimationController(), ControllerView.FIRST_PERSON);
            this.firstPersonAge = age - 1;
        }

        this.firstPerson.runtime.context.set("v.bob_animation", bobbing ? 1D : 0D);

        for (; this.firstPersonAge < age; this.firstPersonAge++)
        {
            this.firstPerson.tick(target, armature.getModel());
        }

        this.firstPerson.apply(target, armature, transition);

        return this.firstPerson.firstPersonBones(target, armature.getModel(), transition);
    }

    private void applyActions(IEntity target, IModelInstance armature, float transition, ControllerPosePass controller)
    {
        try (ControllerPosePass.Scope scope = controller == null ? null : controller.scope(target, armature.getModel(), transition))
        {
            this.applyActionPipeline(target, armature, transition, controller);
            AnimatedHeadLook.apply(target, armature, transition);
        }
    }

    private void applyActionPipeline(IEntity target, IModelInstance armature, float transition, ControllerPosePass controller)
    {
        boolean controlled = target != null && controller != null && this.previewRole == null;
        if (controlled)
        {
            controlled = controller.usesDefaults(this.activeRole, this.active) && controller.usesDefaults(this.itemRole, this.itemAction);
            controlled &= controller.usesDefaults("base_pre", this.basePre) && controller.usesDefaults("base_post", this.basePost);
            for (ActionPlayback action : this.actions)
            {
                if (this.configuredActions.containsValue(action) && !controller.usesDefaults(this.getConfiguredRole(action), action)) controlled = false;
            }
        }
        if (controlled) controller.apply(target, armature, transition);
        else this.applyPrimaryActions(target, armature, transition);
        this.actions.sort(Comparator.comparingInt(action -> action.priority));

        for (ActionPlayback action : this.actions)
        {
            if (controlled && this.configuredActions.containsValue(action) && controller.handles(action)) continue;
            if (action.isFading()) action.apply(target, armature.getModel(), transition, action.getFadeFactor(transition), true);
            else action.apply(target, armature.getModel(), transition, 1F, true);
        }
    }

    private void applyPrimaryActions(IEntity target, IModelInstance armature, float transition)
    {
        if (this.basePre != null)
        {
            this.basePre.apply(target, armature.getModel(), transition, 1F, false);
        }

        if (this.active != null)
        {
            this.applyBlend(this.primaryBlend, target, armature, transition, false);
        }

        if (this.basePost != null)
        {
            this.basePost.apply(target, armature.getModel(), transition, 1F, true);
        }

        this.applyBlend(this.itemBlend, target, armature, transition, true);
    }

    private void applyBlend(AnimationBlend<ActionPlayback> blend, IEntity target, IModelInstance armature, float transition, boolean overlay)
    {
        AnimationPoseMixer poses = overlay ? this.itemPoses : this.primaryPoses;
        poses.apply(target, armature.getModel(), blend.weights(transition), transition, overlay);
    }

    @Override
    public void playAnimation(String name)
    {
        ActionPlayback configured = this.configuredActions.get(name);
        if (configured != null)
        {
            ActionConfig config = configured.config.copy();
            config.loop = false;
            this.addAction(new ActionPlayback(configured.action, config, false, configured.priority));
            return;
        }
        Animation animation = this.model.getAnimations().get(name);

        if (animation != null) this.addAction(new ActionPlayback(animation, new ActionConfig(), false, -1));
    }
}
