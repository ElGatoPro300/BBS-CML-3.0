import mchorse.bbs_mod.film.pov.PovParticleRuntime;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.Particle;

import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.util.List;

/** Native particles from a moving source must agree with continuous playback at every seek target. */
public final class PovWorldClientCheckMovingParticles
{
    public static void verify(boolean shaders) throws Exception
    {
        markerTrail();
        Replay replay = new Replay("moving-particles");
        replay.keyframes.x.insert(0F, 10D);
        replay.keyframes.x.insert(300F, 40D);
        replay.keyframes.y.insert(0F, 180D);
        replay.keyframes.y.insert(300F, 183D);
        replay.keyframes.z.insert(0F, 10D);
        replay.keyframes.z.insert(300F, -5D);
        replay.keyframes.yaw.insert(0F, 0D);
        replay.keyframes.yaw.insert(300F, 180D);
        StubEntity actor = new StubEntity(MinecraftClient.getInstance().world);
        for (String space : List.of("world", "actor", "view"))
        {
            for (String type : List.of("minecraft:flame", "minecraft:crit", "minecraft:block_marker"))
            {
                PovParticleClip clip = clip(space, type);
                check(clip, replay, actor, 220);
                clip.tick.set(40);
                clip.sourceOffset.set(12);
                check(clip, replay, actor, 32);
                clip.burst.set(true);
                check(clip, replay, actor, 32);
            }
        }
        PovWorldClientCheck.require(!VanillaParticleScope.active(), "Moving-emitter verification leaked its isolated scope");
        System.out.println("PASS: moving/rotating/scaling actor/world/view particle emitters, long direct/reverse/fractional seeks, trimmed bursts, seeds, paused edits and persistence; shaders=" + shaders);
    }

    private static void markerTrail() throws Exception
    {
        Replay replay = new Replay("marker-trail");
        PovParticleClip clip = clip("world", "minecraft:block_marker");
        clip.transform.removeAll();
        Transform start = new Transform();
        start.translate.set(10F, 180F, 10F);
        Transform end = new Transform();
        end.translate.set(14F, 180F, 10F);
        clip.transform.insert(0F, start);
        clip.transform.insert(4F, end);
        clip.count.insert(0F, 1);
        clip.frequency.insert(0F, 1);
        clip.spread.insert(0F, new Vector3f());
        clip.velocity.insert(0F, new Vector3f());
        PovParticleRuntime runtime = new PovParticleRuntime();
        int[] notifications = {0};
        replay.postCallback((value, flag) -> notifications[0]++);
        try
        {
            List<Particle> trail = runtime.sample(clip, replay, null, 4F);
            PovWorldClientCheck.require(trail.size() == 5 && Math.abs(x(trail.getFirst()) - 10D) < 0.00001D
                && Math.abs(x(trail.getLast()) - 14D) < 0.00001D, "A seek collapsed historical marker births onto the destination");
            BaseValue.edit(clip.transform, value -> value.get(0).getValue().translate.x = 12F);
            trail = runtime.sample(clip, replay, null, 4F);
            PovWorldClientCheck.require(Math.abs(x(trail.getFirst()) - 12D) < 0.00001D && Math.abs(x(trail.getLast()) - 14D) < 0.00001D,
                "A paused historical transform edit with unchanged destination left stale particles");
            clip.space.set("actor");
            replay.keyframes.x.insert(0F, 100D);
            replay.keyframes.x.insert(4F, 104D);
            StubEntity actor = new StubEntity(MinecraftClient.getInstance().world);
            trail = runtime.sample(clip, replay, actor, 4F);
            PovWorldClientCheck.require(Math.abs(x(trail.getFirst()) - 112D) < 0.00001D && Math.abs(x(trail.getLast()) - 118D) < 0.00001D,
                "Actor marker births did not sample their historical replay positions");
            replay.keyframes.x.insert(0F, 102D);
            trail = runtime.sample(clip, replay, actor, 4F);
            PovWorldClientCheck.require(Math.abs(x(trail.getFirst()) - 114D) < 0.00001D && Math.abs(x(trail.getLast()) - 118D) < 0.00001D,
                "A paused earlier actor-key edit with unchanged destination did not rebuild its trail");
            runtime.clear();
            int before = notifications[0];
            replay.keyframes.x.insert(0F, 103D);
            PovWorldClientCheck.require(notifications[0] > before, "Retiring a particle runtime removed another Value listener");
            Field callbacks = BaseValue.class.getDeclaredField("postCallbacks");
            callbacks.setAccessible(true);
            PovWorldClientCheck.require(((List<?>) callbacks.get(replay)).size() == 1
                && ((List<?>) callbacks.get(clip)).isEmpty(), "Retired particle runtime kept source callback references");
            Replay notifying = new Replay("retire-during-notification");
            notifying.postCallback((value, flag) -> runtime.clear());
            runtime.sample(clip, notifying, actor, 4F);
            int[] delivered = {0};
            notifying.postCallback((value, flag) -> delivered[0]++);
            notifying.keyframes.x.insert(0F, 1D);
            PovWorldClientCheck.require(delivered[0] == 1 && ((List<?>) callbacks.get(notifying)).size() == 2,
                "Retiring a particle runtime during notification interrupted another source listener");
        }
        finally
        {
            runtime.clear();
        }
    }

    private static double x(Particle particle) throws Exception
    {
        Field field = Particle.class.getDeclaredField("x");
        field.setAccessible(true);
        return field.getDouble(particle);
    }

    private static PovParticleClip clip(String space, String type)
    {
        PovParticleClip clip = new PovParticleClip();
        clip.duration.set(1000);
        clip.space.set(space);
        clip.collision.set(false);
        clip.seed.set(1942);
        clip.settings.insert(0F, "{\"particle\":\"" + type + "\",\"args\":\"" + (type.equals("minecraft:block_marker") ? "minecraft:stone" : "") + "\"}");
        clip.count.insert(0F, 2);
        clip.frequency.insert(0F, 3);
        clip.lifetime.insert(0F, 150);
        clip.velocity.insert(0F, new Vector3f(0.1F, 0.02F, 0.07F));
        clip.spread.insert(0F, new Vector3f(0.05F, 0.1F, 0.1F));
        clip.size.insert(0F, 0.6F);
        clip.size.insert(300F, 1.3F);
        Transform first = new Transform();
        first.translate.set(0.4F, 0.2F, 0.3F);
        Transform last = new Transform();
        last.translate.set(3F, 0.7F, -2F);
        last.rotate.set(25F, 120F, -15F);
        last.scale.set(1.5F, 0.5F, -0.75F);
        last.pivot.set(0.2F, 0F, 0.1F);
        clip.transform.insert(0F, first);
        clip.transform.insert(300F, last);
        return clip;
    }

    private static float replayTick(PovParticleClip clip, float local)
    {
        return local + clip.tick.get() - clip.sourceOffset.get();
    }

    private static String continuous(PovParticleClip clip, Replay replay, StubEntity actor, int local) throws Exception
    {
        PovParticleClip full = new PovParticleClip();
        full.fromData(clip.toData());
        full.tick.set(clip.tick.get() - clip.sourceOffset.get());
        full.sourceOffset.set(0);
        PovParticleRuntime runtime = new PovParticleRuntime();
        try
        {
            for (int tick = 0; tick < local; tick++) runtime.sample(full, replay, actor, replayTick(full, tick));
            return state(runtime.sample(full, replay, actor, replayTick(full, local)));
        }
        finally
        {
            runtime.clear();
        }
    }

    private static void check(PovParticleClip clip, Replay replay, StubEntity actor, int local) throws Exception
    {
        String label = clip.space.get() + "/" + clip.settings.get(0).getValue() + "/burst=" + clip.burst.get();
        String expected = continuous(clip, replay, actor, local);
        PovParticleRuntime runtime = new PovParticleRuntime();
        try
        {
            List<Particle> direct = runtime.sample(clip, replay, actor, replayTick(clip, local));
            PovWorldClientCheck.require(!direct.isEmpty() && expected.equals(state(direct)), "Moving direct seek differs from continuous native simulation: " + label);
            PovWorldClientCheck.require(expected.equals(state(runtime.sample(clip, replay, actor, replayTick(clip, local + 0.75F)))),
                "Fractional sampling changed native integer particle state: " + label);
            runtime.sample(clip, replay, actor, replayTick(clip, local + 8));
            PovWorldClientCheck.require(expected.equals(state(runtime.sample(clip, replay, actor, replayTick(clip, local)))),
                "Reverse seek rebuilt particles at the destination transform: " + label);
            clip.seed.set(clip.seed.get() + 1);
            String changedSeed = state(runtime.sample(clip, replay, actor, replayTick(clip, local)));
            PovWorldClientCheck.require(!changedSeed.equals(expected) && changedSeed.equals(continuous(clip, replay, actor, local)),
                "Moving particles lost deterministic seed replacement: " + label);
            clip.transform.get(0).getValue().translate.x += 1F;
            String edited = state(runtime.sample(clip, replay, actor, replayTick(clip, local)));
            PovWorldClientCheck.require(edited.equals(continuous(clip, replay, actor, local)), "Paused moving-emitter edit left stale particles: " + label);
            Replay loadedReplay = new Replay("loaded-moving-particles");
            loadedReplay.fromData(replay.toData());
            PovParticleClip loadedClip = new PovParticleClip();
            loadedClip.fromData(clip.toData());
            PovParticleRuntime loaded = new PovParticleRuntime();
            try
            {
                PovWorldClientCheck.require(edited.equals(state(loaded.sample(loadedClip, loadedReplay, actor, replayTick(loadedClip, local)))),
                    "Moving-emitter save/load changed reconstruction: " + label);
            }
            finally
            {
                loaded.clear();
            }
        }
        finally
        {
            runtime.clear();
        }
    }

    private static String state(List<Particle> particles) throws Exception
    {
        StringBuilder state = new StringBuilder(PovWorldClientCheckParticles.state(particles));
        for (Particle particle : particles)
        {
            if (particle instanceof BillboardParticle billboard) state.append('/').append(billboard.getSize(0F));
        }
        return state.toString();
    }
}
