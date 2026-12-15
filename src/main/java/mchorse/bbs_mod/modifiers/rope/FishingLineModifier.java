package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.renderlayers.ValueRenderLayerSet;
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
    /** What goes with the wake and the bite of the game. */
    private static final String GAME_BUBBLE = "minecraft:bubble";
    /** The bubbles and the wake of the game are only found over water. */
    private static final String GAME_HABITAT = "minecraft:water";
    private static final String GAME_BITE_SOUND = "minecraft:entity.fishing_bobber.splash";
    private static final String GAME_ENTRY_SOUND = "minecraft:entity.generic.splash";
    private static final String GAME_CAST_SOUND = "minecraft:entity.fishing_bobber.throw";
    private static final String GAME_REEL_SOUND = "minecraft:entity.fishing_bobber.retrieve";

    /** Keyed: whether the rod of the hand of the line takes its cast model. */
    public final ValueBoolean castRod = new ValueBoolean("cast_rod", false);
    public final ValueBoolean bobberOrigin = new ValueBoolean("bobber_origin", false);
    public final ValueBoolean bobberDestination = new ValueBoolean("bobber_destination", true);
    public final ValueFloat bobberSize = new ValueFloat("bobber_size", DEFAULT_BOBBER_SIZE, 0F, 16F);
    public final ValueFloat bobberX = new ValueFloat("bobber_x", 0F);
    public final ValueFloat bobberY = new ValueFloat("bobber_y", 0F);
    public final ValueFloat bobberZ = new ValueFloat("bobber_z", 0F);
    /** Empty: the bobber of the game, with the resource packs that are on. */
    public final ValueLink bobberTexture = new ValueLink(BOBBER_TEXTURE, null);
    /** Whether the bobbers have render layers of their own, which {@link #bobberLayers} holds, and not the ones of the rope. */
    public final ValueBoolean bobberOwnLayers = new ValueBoolean("bobber_own_layers", false);
    public final ValueRenderLayerSet bobberLayers = new ValueRenderLayerSet("bobber_layers", DEFAULT_LAYERS);
    /** Keyed: what the fish does at the destination, a {@link FishState}. */
    public final ValueFloat particleState = new ValueFloat("particle_state", 0F, 0F, 3F);
    public final ValueString waitingParticle = new ValueString("waiting_particle", GAME_SPLASH);
    public final ValueString waitingArguments = new ValueString("waiting_arguments", "");
    public final ValueString waitingSecondary = new ValueString("waiting_secondary", "");
    public final ValueString waitingSecondaryArguments = new ValueString("waiting_secondary_arguments", "");
    public final ValueString approachingParticle = new ValueString("approaching_particle", GAME_PARTICLE);
    public final ValueString approachingArguments = new ValueString("approaching_arguments", "");
    public final ValueString approachingSecondary = new ValueString("approaching_secondary", GAME_BUBBLE);
    public final ValueString approachingSecondaryArguments = new ValueString("approaching_secondary_arguments", "");
    public final ValueString biteParticle = new ValueString("bite_particle", GAME_PARTICLE);
    public final ValueString biteArguments = new ValueString("bite_arguments", "");
    public final ValueString biteSecondary = new ValueString("bite_secondary", GAME_BUBBLE);
    public final ValueString biteSecondaryArguments = new ValueString("bite_secondary_arguments", "");
    public final ValueFloat splashChance = new ValueFloat("splash_chance", 0.15F, 0F, 1F);
    public final ValueFloat splashNear = new ValueFloat("splash_near", 2.5F, 0F, 64F);
    public final ValueFloat splashFar = new ValueFloat("splash_far", 6F, 0F, 64F);
    public final ValueBoolean wakeRandom = new ValueBoolean("wake_random", true);
    public final ValueFloat wakeDirection = new ValueFloat("wake_direction", 0F);
    public final ValueFloat wakeDistance = new ValueFloat("wake_distance", 0F, 0F, 64F);
    public final ValueFloat wakeWiggle = new ValueFloat("wake_wiggle", FishingMotion.WIGGLE, 0F, 180F);
    /** The particles of the line start their random from it: another one, another look. */
    public final ValueFloat particleSeed = new ValueFloat("particle_seed", 0F, 0F, 1000000F);
    /** How the list of places is read: 0 the only ones, 1 the ones the bubbles die in. */
    public final ValueFloat lifeMode = new ValueFloat("life_mode", 0F, 0F, 1F);
    /** Ids of blocks or fluids with commas between them, see {@link FishingHabitat}. */
    public final ValueString lifeBlocks = new ValueString("life_blocks", GAME_HABITAT);
    public final ValueString popParticle = new ValueString("pop_particle", "");
    public final ValueString popArguments = new ValueString("pop_arguments", "");
    /** Empty: the bite is silent. */
    public final ValueString biteSound = new ValueString("bite_sound", GAME_BITE_SOUND);
    /** What the bobber gives off going into the water. */
    public final ValueString entryParticle = new ValueString("entry_particle", GAME_SPLASH);
    public final ValueString entryArguments = new ValueString("entry_arguments", "");
    public final ValueString entrySecondary = new ValueString("entry_secondary", GAME_BUBBLE);
    public final ValueString entrySecondaryArguments = new ValueString("entry_secondary_arguments", "");
    public final ValueString entrySound = new ValueString("entry_sound", GAME_ENTRY_SOUND);
    public final ValueString castSound = new ValueString("cast_sound", GAME_CAST_SOUND);
    public final ValueString reelSound = new ValueString("reel_sound", GAME_REEL_SOUND);
    /** A manual extra: how deep the bite pulls the bobber. A captured line moves its point instead. */
    public final ValueFloat bobberDip = new ValueFloat("bobber_dip", 0F, 0F, 8F);

    public FishingLineModifier()
    {
        super(RopeCurve.FISHING, RopeStyle.THREAD, new float[] {0F, 0F, 0F}, new float[] {0F, 0F, 0F});

        this.add(this.castRod);
        this.add(this.bobberOrigin);
        this.add(this.bobberDestination);
        this.add(this.bobberSize);
        this.add(this.bobberX);
        this.add(this.bobberY);
        this.add(this.bobberZ);
        this.add(this.bobberTexture);
        this.add(this.bobberOwnLayers);
        this.add(this.bobberLayers);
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
        this.add(this.waitingSecondary);
        this.add(this.waitingSecondaryArguments);
        this.add(this.approachingSecondary);
        this.add(this.approachingSecondaryArguments);
        this.add(this.biteSecondary);
        this.add(this.biteSecondaryArguments);
        this.add(this.particleSeed);
        this.add(this.lifeMode);
        this.add(this.lifeBlocks);
        this.add(this.popParticle);
        this.add(this.popArguments);
        this.add(this.entryParticle);
        this.add(this.entryArguments);
        this.add(this.entrySecondary);
        this.add(this.entrySecondaryArguments);
        this.add(this.entrySound);
        this.add(this.castSound);
        this.add(this.reelSound);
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
    protected boolean castsRod(ModifierEnv env)
    {
        return this.keyedFlag(env, "cast_rod", this.castRod.get());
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
            ModifierLinks.normalize(this.keyedLink(env, BOBBER_TEXTURE, this.bobberTexture.get())),
            this.bobberOwnLayers.get() ? this.bobberLayers.get() : null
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

        return new FishingParticles(this.phase(env), Math.round(this.keyedFloat(env, "particle_seed", this.particleSeed.get())), wake, splashes,
            this.effect(env, this.waitingParticle, this.waitingArguments, this.waitingSecondary, this.waitingSecondaryArguments),
            this.effect(env, this.approachingParticle, this.approachingArguments, this.approachingSecondary, this.approachingSecondaryArguments),
            this.effect(env, this.biteParticle, this.biteArguments, this.biteSecondary, this.biteSecondaryArguments),
            this.effect(env, this.entryParticle, this.entryArguments, this.entrySecondary, this.entrySecondaryArguments),
            new FishingParticles.Sounds(this.keyedText(env, this.castSound), this.keyedText(env, this.entrySound),
                this.keyedText(env, this.biteSound), this.keyedText(env, this.reelSound)),
            FishingHabitat.of(this.keyedFloat(env, "life_mode", this.lifeMode.get()), this.keyedText(env, this.lifeBlocks)),
            new FishingParticles.Particle(this.keyedText(env, this.popParticle), this.keyedText(env, this.popArguments)));
    }

    private FishingParticles.Effect effect(ModifierEnv env, ValueString particle, ValueString arguments, ValueString secondary,
        ValueString secondaryArguments)
    {
        return new FishingParticles.Effect(
            new FishingParticles.Particle(this.keyedText(env, particle), this.keyedText(env, arguments)),
            new FishingParticles.Particle(this.keyedText(env, secondary), this.keyedText(env, secondaryArguments))
        );
    }

    /** A text of the modifier at the tick, from the track that carries its id; the stored one without keys. */
    private String keyedText(ModifierEnv env, ValueString stored)
    {
        return ModifierParamResolver.resolveString(env.keyContext(), env.maps(), this.instanceId.get(), stored.getId(), env.tick(), stored.get());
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
