package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** The line of a fishing rod: a black thread from the tip of the rod to its bobber. */
public class FishingLineModifier extends RopeModifier
{
    public static final Link ID = Link.bbs("fishing_line");
    public static final String BOBBER_TEXTURE = "bobber_texture";
    /** The bobber of the game is half a block wide. */
    public static final float DEFAULT_BOBBER_SIZE = 0.5F;
    /** The particle of the wake and of the bite of the game. */
    private static final String GAME_PARTICLE = "minecraft:fishing";
    private static final String GAME_SPLASH = "minecraft:splash";
    private static final String GAME_BITE_SOUND = "minecraft:entity.fishing_bobber.splash";

    public final ValueBoolean bobberOrigin = new ValueBoolean("bobber_origin", false);
    public final ValueBoolean bobberDestination = new ValueBoolean("bobber_destination", true);
    public final ValueFloat bobberSize = new ValueFloat("bobber_size", DEFAULT_BOBBER_SIZE, 0F, 16F);
    public final ValueFloat bobberX = new ValueFloat("bobber_x", 0F);
    public final ValueFloat bobberY = new ValueFloat("bobber_y", 0F);
    public final ValueFloat bobberZ = new ValueFloat("bobber_z", 0F);
    /** Empty: the bobber of the game, with the resource packs that are on. */
    public final ValueLink bobberTexture = new ValueLink(BOBBER_TEXTURE, null);
    /** Keyed: what the fish does at the destination, a {@link FishState}. */
    public final ValueFloat particleState = new ValueFloat("particle_state", 0F, 0F, 3F);
    public final ValueString waitingParticle = new ValueString("waiting_particle", GAME_SPLASH);
    public final ValueString waitingArguments = new ValueString("waiting_arguments", "");
    public final ValueString approachingParticle = new ValueString("approaching_particle", GAME_PARTICLE);
    public final ValueString approachingArguments = new ValueString("approaching_arguments", "");
    public final ValueString biteParticle = new ValueString("bite_particle", GAME_PARTICLE);
    public final ValueString biteArguments = new ValueString("bite_arguments", "");
    public final ValueFloat splashChance = new ValueFloat("splash_chance", 0.15F, 0F, 1F);
    public final ValueFloat splashNear = new ValueFloat("splash_near", 2.5F, 0F, 64F);
    public final ValueFloat splashFar = new ValueFloat("splash_far", 6F, 0F, 64F);
    public final ValueBoolean wakeRandom = new ValueBoolean("wake_random", true);
    public final ValueFloat wakeDirection = new ValueFloat("wake_direction", 0F);
    public final ValueFloat wakeDistance = new ValueFloat("wake_distance", 0F, 0F, 64F);
    public final ValueFloat wakeWiggle = new ValueFloat("wake_wiggle", FishingMotion.WIGGLE, 0F, 180F);
    /** Empty: the bite is silent. */
    public final ValueString biteSound = new ValueString("bite_sound", GAME_BITE_SOUND);
    /** A manual extra: how deep the bite pulls the bobber. A captured line moves its point instead. */
    public final ValueFloat bobberDip = new ValueFloat("bobber_dip", 0F, 0F, 8F);

    public FishingLineModifier()
    {
        super(RopeCurve.FISHING, RopeStyle.THREAD, new float[] {0F, 0F, 0F}, new float[] {0F, 0F, 0F});

        this.add(this.bobberOrigin);
        this.add(this.bobberDestination);
        this.add(this.bobberSize);
        this.add(this.bobberX);
        this.add(this.bobberY);
        this.add(this.bobberZ);
        this.add(this.bobberTexture);
        this.add(this.particleState);
        this.add(this.approachingParticle);
        this.add(this.approachingArguments);
        this.add(this.biteParticle);
        this.add(this.biteArguments);
        this.add(this.waitingParticle);
        this.add(this.waitingArguments);
        this.add(this.splashChance);
        this.add(this.splashNear);
        this.add(this.splashFar);
        this.add(this.wakeRandom);
        this.add(this.wakeDirection);
        this.add(this.wakeDistance);
        this.add(this.wakeWiggle);
        this.add(this.biteSound);
        this.add(this.bobberDip);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    protected RopeGrip grip()
    {
        return RopeGrip.ROD;
    }

    @Override
    protected BobberSettings bobbers(ModifierEnv env)
    {
        return new BobberSettings(
            this.keyedFlag(env, "bobber_origin", this.bobberOrigin.get()),
            this.keyedFlag(env, "bobber_destination", this.bobberDestination.get()),
            Math.max(0F, this.keyedFloat(env, "bobber_size", this.bobberSize.get())),
            this.keyedFloat(env, "bobber_x", this.bobberX.get()),
            this.keyedFloat(env, "bobber_y", this.bobberY.get()),
            this.keyedFloat(env, "bobber_z", this.bobberZ.get()),
            FishingMotion.dip(this.keyedFloat(env, "bobber_dip", this.bobberDip.get()), this.phase(env)),
            ModifierLinks.normalize(this.keyedLink(env, BOBBER_TEXTURE, this.bobberTexture.get()))
        );
    }

    @Override
    protected FishingParticles particles(ModifierEnv env)
    {
        FishingParticles.Wake wake = new FishingParticles.Wake(
            this.keyedFlag(env, "wake_random", this.wakeRandom.get()),
            this.keyedFloat(env, "wake_direction", this.wakeDirection.get()),
            this.keyedFloat(env, "wake_distance", this.wakeDistance.get()),
            this.keyedFloat(env, "wake_wiggle", this.wakeWiggle.get())
        );
        FishingParticles.Splashes splashes = new FishingParticles.Splashes(
            this.keyedFloat(env, "splash_chance", this.splashChance.get()),
            this.keyedFloat(env, "splash_near", this.splashNear.get()),
            this.keyedFloat(env, "splash_far", this.splashFar.get())
        );

        return new FishingParticles(this.phase(env), wake, splashes,
            new FishingParticles.Particle(this.waitingParticle.get(), this.waitingArguments.get()),
            new FishingParticles.Particle(this.approachingParticle.get(), this.approachingArguments.get()),
            new FishingParticles.Particle(this.biteParticle.get(), this.biteArguments.get()),
            ModifierParamResolver.resolveString(env.keyContext(), env.maps(), this.instanceId.get(), "bite_sound", env.tick(), this.biteSound.get()));
    }

    /** The state of the fish now, and since and until when, from the keys of its track. */
    @SuppressWarnings("unchecked")
    private FishPhase phase(ModifierEnv env)
    {
        FishState state = FishState.at(this.keyedFloat(env, "particle_state", this.particleState.get()));
        KeyframeChannel<?> keys = env.maps() == null ? null : env.maps().get(ModifierKeyframePaths.path(this.instanceId.get(), "particle_state"));

        return FishingMotion.phase((KeyframeChannel<Float>) keys, state, env.tick());
    }
}
