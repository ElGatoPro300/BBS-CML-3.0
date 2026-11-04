package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.MathUtils;

public class ActionPlayback
{
    public Animation action;
    public ActionConfig config;

    private float fade;
    private float fadeDuration;
    private Animation masked;
    private String mask = "";
    private float ticks;
    private int duration;
    private double speed = 1;

    private boolean looping;
    private Fade fading = Fade.FINISHED;
    public boolean playing = true;
    public int priority;

    public ActionPlayback(Animation action, ActionConfig config, boolean looping)
    {
        this.action = action;
        this.config = config;
        this.duration = Math.max(1, action.getLengthInTicks());
        this.looping = looping;
        this.setSpeed(1);
    }

    public ActionPlayback(Animation action, ActionConfig config, boolean looping, int priority)
    {
        this(action, config, looping);
        this.priority = priority;
    }

    /** Refreshes configuration without sharing keyframe data or restarting the animation. */
    public void configure(ActionConfig config)
    {
        float remaining = this.fadeDuration > 0F ? this.fade / this.fadeDuration : 0F;
        boolean fading = this.isFading();
        this.config = config.copy();
        this.setSpeed(1D);
        if (fading)
        {
            this.fadeDuration = this.isFadingModeOut() ? this.exitDuration() : Math.max(0F, this.config.fade);
            this.fade = this.fadeDuration * MathUtils.clamp(remaining, 0F, 1F);
        }
    }

    /* Action playback control methods */

    /**
     * Rewinds the animation (if config allows)
     */
    public void rewind()
    {
        this.ticks = this.speed < 0D ? this.duration : 0F;

        this.stopFade();
    }

    /**
     * Whether this action playback finished fading
     */
    public boolean finishedFading()
    {
        return this.fading != Fade.FINISHED && this.fade <= 0;
    }

    public boolean isFadingModeOut()
    {
        return this.fading == Fade.OUT;
    }

    public boolean isFadingModeIn()
    {
        return this.fading == Fade.IN;
    }

    /**
     * Whether this action playback is fading
     */
    public boolean isFading()
    {
        return this.fading != Fade.FINISHED && this.fade > 0;
    }

    /**
     * Start fading out
     */
    public void fadeOut()
    {
        this.fadeDuration = this.exitDuration();
        this.fade = this.fadeDuration;
        this.fading = Fade.OUT;
    }

    /**
     * Start fading in
     */
    public void fadeIn()
    {
        this.fadeDuration = Math.max(0F, this.config.fade);
        this.fade = this.fadeDuration;
        this.fading = Fade.IN;
    }

    /**
     * Reset fading
     */
    public void stopFade()
    {
        this.fade = 0;
        this.fading = Fade.FINISHED;
    }

    public void resetFade()
    {
        this.fade = 0;
        this.fading = Fade.FINISHED;
    }

    public int getFade()
    {
        return (int) Math.ceil(this.fade);
    }

    /**
     * Calculate fade factor with given partial ticks
     *
     * A value closer to 1 means started fading, meanwhile closer to 0
     * is almost finished fading.
     */
    public float getFadeFactor(float transition)
    {
        if (this.fadeDuration <= 0F)
        {
            return this.fading == Fade.OUT ? 0F : 1F;
        }
        float factor = MathUtils.clamp((this.fade - transition) / this.fadeDuration, 0F, 1F);
        if (this.config.smooth)
        {
            factor = factor * factor * (3F - 2F * factor);
        }
        return this.fading == Fade.OUT ? factor : 1F - factor;
    }

    /**
     * Set speed of an action playback
     */
    public void setSpeed(double speed)
    {
        this.speed = speed * this.config.speed;
    }

    /* Update methods */

    public void update()
    {
        if (this.fading != Fade.FINISHED && this.fade > 0)
        {
            this.fade = Math.max(0F, this.fade - 1F);
        }

        if (!this.playing) return;

        this.ticks += this.speed;

        boolean looping = this.looping;

        if (!this.config.loop)
        {
             looping = false;
        }

        if (!looping && this.fading != Fade.OUT && (this.speed >= 0D ? this.ticks >= this.duration : this.ticks <= 0F))
        {
            this.fadeOut();
        }

        if (looping)
        {
            float start = MathUtils.clamp(this.config.tick, 0, this.duration - 1);
            float length = this.duration - start;
            if (this.ticks >= this.duration || this.ticks < 0F)
            {
                this.ticks = start + ((this.ticks - start) % length + length) % length;
            }
        }
    }

    public boolean hasFinished()
    {
        return !this.isLooping() && (this.speed >= 0D ? this.ticks >= this.duration : this.ticks <= 0F);
    }

    public boolean isLooping()
    {
        return this.looping && this.config.loop;
    }

    public float exitDuration()
    {
        return Math.max(0F, this.config.fadeOut < 0F ? this.config.fade : this.config.fadeOut);
    }

    public void syncFrom(ActionPlayback previous)
    {
        if (previous != null && this.isLooping() && previous.isLooping()
            && !this.config.syncGroup.isEmpty() && this.config.syncGroup.equals(previous.config.syncGroup))
        {
            float start = MathUtils.clamp(this.config.tick, 0, this.duration - 1);
            float oldStart = MathUtils.clamp(previous.config.tick, 0, previous.duration - 1);
            float phase = (previous.getTick(0F) - oldStart) / (previous.duration - oldStart);
            this.ticks = start + phase * (this.duration - start);
        }
    }

    public float getTick(float transition)
    {
        float tick = this.ticks + (this.playing ? (float) (transition * this.speed) : 0F);
        if (!this.isLooping())
        {
            return MathUtils.clamp(tick, 0F, this.duration);
        }
        float start = MathUtils.clamp(this.config.tick, 0, this.duration - 1);
        float length = this.duration - start;
        return tick >= 0F && tick < this.duration ? tick : start + ((tick - start) % length + length) % length;
    }

    private Animation maskedAnimation(IModel model)
    {
        if (this.config.bones.isBlank())
        {
            return this.action;
        }
        if (this.masked == null || !this.mask.equals(this.config.bones))
        {
            this.mask = this.config.bones;
            this.masked = new Animation(this.action.id, this.action.parser);
            this.masked.setLength(this.action.getLength());
            for (String root : this.mask.split(","))
            {
                String name = root.trim();
                if (this.action.parts.containsKey(name))
                {
                    this.masked.parts.put(name, this.action.parts.get(name));
                }
                if (!model.getAllGroupKeys().contains(name)) continue;
                for (String child : model.getAllChildrenKeys(name))
                {
                    if (this.action.parts.containsKey(child))
                    {
                        this.masked.parts.put(child, this.action.parts.get(child));
                    }
                }
            }
        }
        return this.masked;
    }

    public void apply(IEntity target, IModel armature, float transition, float blend, boolean skipInitial)
    {
        float tick = this.getTick(transition);

        armature.apply(target, this.maskedAnimation(armature), tick, blend, transition, skipInitial || !this.config.bones.isBlank());
    }

    public void postApply(IEntity target, IModel armature, float transition)
    {
        float tick = this.getTick(transition);

        armature.postApply(target, this.maskedAnimation(armature), tick, transition);
    }

    public static enum Fade
    {
        OUT, FINISHED, IN
    }
}
