package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.platform.ShownItems;
import mchorse.bbs_mod.platform.Stacks;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;

import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded nearby emission groups, owned by one take. Burst inputs remain editable rather than baking a mesh. */
public final class PovParticleCapture
{
    private static final int MAX_SPAWNS_PER_TICK = 128;
    private final Clips data;
    private final Map<Emission, Burst> pending = new LinkedHashMap<>();
    private int queued;

    private record Emission(String settings, boolean itemUse)
    {}

    public PovParticleCapture(Clips data)
    {
        this.data = data;
    }

    public void reset()
    {
        this.pending.clear();
        this.queued = 0;
    }

    public void queue(ParticleOptions effect, Particle particle, double x, double y, double z, double vx, double vy, double vz)
    {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || particle == null || this.queued >= MAX_SPAWNS_PER_TICK
            || client.player.distanceToSqr(x, y, z) > 4.5D * 4.5D)
        {
            return;
        }
        try
        {
            String settings = PovClientParticles.capture(effect);
            float yaw = (float) Math.toRadians(client.player.getYRot());
            Vector3f position = new Vector3f((float) (x - client.player.getX()), (float) (y - client.player.getY()), (float) (z - client.player.getZ())).rotateY(yaw);
            Vector3f velocity = new Vector3f((float) vx, (float) vy, (float) vz).rotateY(yaw);
            boolean itemUse = client.player.isUsingItem() && effect instanceof ItemParticleOption item
                && Stacks.same(ShownItems.of(item), client.player.getUseItem());
            this.pending.computeIfAbsent(new Emission(settings, itemUse), key -> new Burst()).add(position, velocity, particle.getLifetime());
            this.queued++;
        }
        catch (RuntimeException ignored)
        {}
    }

    public void capture(int tick)
    {
        for (Map.Entry<Emission, Burst> entry : this.pending.entrySet())
        {
            Burst burst = entry.getValue();
            PovParticleClip clip = new PovParticleClip();
            clip.recorded.set(true);
            clip.burst.set(true);
            clip.itemUse.set(entry.getKey().itemUse());
            clip.tick.set(tick);
            clip.duration.set(Math.max(1, Math.min(2000, burst.lifetime)) + 1);
            clip.seed.set(tick * 31 ^ entry.getKey().hashCode());
            clip.settings.insert(0F, entry.getKey().settings());
            clip.count.insert(0F, burst.count);
            clip.lifetime.insert(0F, Math.max(1, Math.min(2000, burst.lifetime)));
            Transform transform = new Transform();
            transform.translate.set(burst.minimum).add(burst.maximum).mul(0.5F);
            clip.transform.insert(0F, transform);
            clip.spread.insert(0F, new Vector3f(burst.maximum).sub(burst.minimum).mul(0.5F));
            clip.velocity.insert(0F, new Vector3f(burst.velocity).div(burst.count));
            clip.layer.set(this.data.findFreeLayer(clip));
            this.data.addClip(clip);
        }
        this.reset();
    }

    private static final class Burst
    {
        private final Vector3f minimum = new Vector3f(Float.POSITIVE_INFINITY);
        private final Vector3f maximum = new Vector3f(Float.NEGATIVE_INFINITY);
        private final Vector3f velocity = new Vector3f();
        private int count;
        private int lifetime;

        private void add(Vector3f position, Vector3f velocity, int lifetime)
        {
            this.minimum.min(position);
            this.maximum.max(position);
            this.velocity.add(velocity);
            this.lifetime = Math.max(this.lifetime, lifetime);
            this.count++;
        }
    }
}
