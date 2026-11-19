import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

public final class PovReplayCheckParticles
{
    public static void verify()
    {
        Replay replay = new Replay("particles");
        PovParticleClip clip = new PovParticleClip();
        clip.tick.set(10);
        clip.duration.set(40);
        clip.recorded.set(true);
        clip.burst.set(true);
        clip.seed.set(63);
        clip.settings.insert(0F, "{\"particle\":\"minecraft:item\",\"args\":\"minecraft:apple\"}");
        Transform transform = new Transform();
        transform.translate.set(1F, 2F, 3F);
        clip.transform.insert(0F, transform);
        clip.velocity.insert(0F, new Vector3f(0F, 0.1F, -0.2F));
        clip.count.insert(0F, 3);
        clip.lifetime.insert(0F, 30);
        replay.pov.actions.addClip(clip);
        Replay loaded = new Replay("loaded");
        loaded.fromData(replay.toData());
        PovParticleClip copy = loaded.pov.actions.getClips(PovParticleClip.class).getFirst();
        require(copy.settings.getFactory() == KeyframeFactories.PARTICLE_SNAPSHOT && copy.burst.get() && copy.seed.get() == 63
            && copy.count.interpolate(0F) == 3 && copy.lifetime.interpolate(0F) == 30, "Typed particle emission/lifetime/seed state did not survive serialization");
        require(VanillaParticleEffects.resolve(PovClientParticles.resolve(copy.settings.interpolate(0F))) != null,
            "Native item particle settings did not reach the registered effect codec");
        copy.transform.getKeyframes().getFirst().getValue().translate.set(4F, 5F, 6F);
        require(clip.transform.interpolate(0F).translate.equals(new Vector3f(1F, 2F, 3F)), "Copied particle transforms aliased the source");
        copy.enabled.set(false);
        require(PovParticleClip.hasRecorded(loaded, 12F, "minecraft:item") && !PovParticleClip.hasRecorded(loaded, 50F, "minecraft:item"),
            "Recorded particles must suppress duplicate live fallback emissions, including disabled captured presentations");
        PovParticleClip suffix = (PovParticleClip) clip.breakDown(10);
        suffix.tick.set(20);
        require(suffix.sourceTick(25F) == 15F && suffix.seed.get() == 63, "Splitting a burst changed its emission age/seed");
        loaded.pov.shift(20F);
        require(copy.tick.get() == 30 && copy.sourceTick(35F) == 5F, "Particle interval shift moved source-local emission data twice");
        System.out.println("PASS: native particle snapshots, independent copies, local burst age, shifts and duplicate-fallback policy");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
