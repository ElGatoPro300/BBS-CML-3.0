package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.forms.utils.ParticleShapeSampler;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

/** Owns emission and film time while Minecraft keeps its particle render pipeline. */
public final class VanillaParticleEmitter
{
    private static final int PREVIEW_HISTORY = 100;
    private static final int MAX_PARTICLES = 8192;

    public record EmissionTransform(Vector3d position, Matrix3f rotation, Vector3f velocity, Vector3f spread, float scale)
    {}

    private final VanillaParticleForm form;
    private final boolean isolated;
    private final List<Particle> particles = new ArrayList<>();
    private final List<Particle> particleView = Collections.unmodifiableList(this.particles);
    private final Map<Particle, Long> birthSeeds = new IdentityHashMap<>();
    private final Random random = new Random(0L);
    private final Vector3d position = new Vector3d();
    private final Matrix3f rotation = new Matrix3f();
    private ClientWorld world;
    private ParticleEffect effect;
    private String settingsKey;
    private int countdown;
    private int filmTick = Integer.MIN_VALUE;
    private boolean timeline;
    private boolean reconstructing;
    private float transition;
    private long lastRender;
    private long seed;
    private boolean burst;
    private boolean burstConfigured;
    private boolean lastFormBurst;
    private boolean worldBurstEmitted;
    private final float[] sampledOffset = new float[3];
    private float scale = 1F;
    private float configuredScale = 1F;
    private int lifetime;
    private final Vector3f velocityOverride = new Vector3f();
    private boolean explicitVelocity;
    private boolean collision;
    private IEntity owner;
    private ModelBlockEntity modelBlock;
    private IntPredicate emissionFilter;
    private IntFunction<EmissionTransform> emissionTransform;

    public VanillaParticleEmitter(VanillaParticleForm form)
    {
        this(form, false);
    }

    public VanillaParticleEmitter(VanillaParticleForm form, boolean isolated)
    {
        this.form = form;
        this.isolated = isolated;
    }

    public List<Particle> getParticles()
    {
        return this.particleView;
    }

    /** Whose form it is of. */
    public void setOwner(IEntity owner, boolean modelBlock)
    {
        if (this.owner == owner)
        {
            return;
        }

        this.owner = owner;
        this.modelBlock = null;

        if (modelBlock)
        {
            for (ModelBlockEntity block : BBSRendering.capturedModelBlocks)
            {
                if (block.getEntity() == owner)
                {
                    this.modelBlock = block;
                }
            }
        }
    }

    /** @return the model block that has the form, or {@code null} */
    public ModelBlockEntity getModelBlock()
    {
        return this.modelBlock;
    }

    /** @return the entity of the world that has the form, or {@code null} also for a replay */
    public Entity getEntity()
    {
        return this.owner instanceof MCEntity entity ? entity.getMcEntity() : null;
    }

    public void synchronize(Vector3d position, Matrix3f rotation, float tick, float transition)
    {
        if (this.isolated)
        {
            try (VanillaParticleScope scope = VanillaParticleScope.isolated())
            {
                this.synchronizeInternal(position, rotation, tick, transition);
            }
        }
        else
        {
            this.synchronizeInternal(position, rotation, tick, transition);
        }
    }

    /** Configure a controller-owned timeline without changing ordinary form emitters. */
    public void configure(long seed, boolean burst, float scale, int lifetime)
    {
        this.burstConfigured = true;

        if (this.seed != seed || this.burst != burst || this.configuredScale != scale || this.lifetime != lifetime)
        {
            this.clear();
            this.seed = seed;
            this.burst = burst;
            this.configuredScale = scale;
            this.scale = scale;
            this.lifetime = lifetime;
        }
    }

    public void setVelocity(Vector3f velocity)
    {
        this.velocityOverride.set(velocity);
        this.explicitVelocity = true;
    }

    public void setCollision(boolean collision)
    {
        if (this.collision != collision)
        {
            this.clear();
            this.collision = collision;
        }
    }

    public void setEmissionFilter(IntPredicate filter)
    {
        this.emissionFilter = filter;
    }

    /** Samples camera/replay placement at each actual birth, including reconstructed history. */
    public void setEmissionTransform(IntFunction<EmissionTransform> sampler)
    {
        this.emissionTransform = sampler;
    }

    private void synchronizeInternal(Vector3d position, Matrix3f rotation, float tick, float transition)
    {
        ClientWorld current = MinecraftClient.getInstance().world;
        ParticleSettings settings = this.form.settings.get();
        String key = settings.particle + "\n" + settings.arguments;

        if (this.world != current || !key.equals(this.settingsKey))
        {
            this.clear();
            this.world = current;
            this.settingsKey = key;
            this.effect = VanillaParticleEffects.resolve(settings);
        }

        if (!this.burstConfigured)
        {
            boolean formBurst = this.form.burst.get();

            if (formBurst != this.lastFormBurst)
            {
                this.lastFormBurst = formBurst;
                this.burst = formBurst;
                this.worldBurstEmitted = false;
                this.clear();
            }
        }

        this.position.set(position);
        this.rotation.set(rotation);
        this.lastRender = System.currentTimeMillis();
        boolean timeline = !Float.isNaN(tick);

        if (this.timeline != timeline)
        {
            this.clear();
            this.timeline = timeline;
        }

        this.transition = transition;
        this.removeDead();

        if (this.timeline)
        {
            int target = Math.max(0, (int) Math.floor(tick));

            if (this.filmTick == Integer.MIN_VALUE || target < this.filmTick || target > this.filmTick + 1)
            {
                this.clear();
                this.random.setSeed(this.seed);

                /* A timeline sampler restores placement independently for each historical birth. */
                int history = this.isolated && this.lifetime > 0 ? this.lifetime : PREVIEW_HISTORY;
                history = Math.min(history, MAX_PARTICLES / Math.max(1, this.form.count.get()));
                int start = this.burst ? 0 : Math.max(0, target - history);
                if (this.burst && target > 2000)
                {
                    this.filmTick = target;
                    return;
                }
                int frequency = Math.max(1, this.form.frequency.get());
                this.countdown = (frequency - start % frequency) % frequency;
                this.reconstructing = true;

                try
                {
                    for (int frame = start; frame <= target; frame++)
                    {
                        this.advance(frame, !this.burst || frame == 0);
                    }
                }
                finally
                {
                    this.reconstructing = false;
                }

                if (!this.isolated)
                {
                    this.particles.forEach(MinecraftClient.getInstance().particleManager::addParticle);
                }
            }
            else if (target != this.filmTick)
            {
                this.advance(target, !this.burst);
            }

            this.filmTick = target;
        }

        this.particles.forEach(this::applyColor);
    }

    public void tick()
    {
        if (!this.timeline && this.world != null && this.lastRender != 0L)
        {
            if (this.burst)
            {
                if (!this.worldBurstEmitted)
                {
                    this.worldBurstEmitted = true;
                    this.countdown = 0;
                    this.emit(0);
                }

                return;
            }

            this.emit(0);
        }
    }

    public boolean shouldTick(Particle particle)
    {
        if (this.timeline && System.currentTimeMillis() - this.lastRender > 1000L)
        {
            particle.markDead();
        }

        return !this.timeline;
    }

    public float getTransition(float transition)
    {
        return this.timeline ? this.transition : transition;
    }

    public void applyColor(Particle particle)
    {
        ((ManagedVanillaParticle) particle).bbs$restoreColor();

        if (this.form.colored.get() && particle instanceof BillboardParticle billboard)
        {
            Color color = this.form.color.get();

            billboard.setColor(color.r, color.g, color.b);
        }
    }

    public void clear()
    {
        this.particles.forEach(Particle::markDead);
        this.particles.clear();
        this.birthSeeds.clear();
        this.countdown = 0;
        this.filmTick = Integer.MIN_VALUE;
    }

    public long renderSeed(Particle particle)
    {
        return this.birthSeeds.getOrDefault(particle, this.seed) ^ (long) this.filmTick * 0x9E3779B97F4A7C15L;
    }

    private void advance(int tick, boolean emit)
    {
        for (Particle particle : this.particles)
        {
            if (this.isolated)
            {
                try (VanillaParticleScope scope = VanillaParticleScope.seeded(this.birthSeeds.getOrDefault(particle, this.seed) ^ (long) tick * 0x9E3779B97F4A7C15L))
                {
                    this.advanceParticle(particle);
                }
            }
            else
            {
                this.advanceParticle(particle);
            }
        }
        this.removeDead();
        if (emit)
        {
            if (this.isolated)
            {
                this.random.setSeed(this.seed ^ (long) tick * 0x9E3779B97F4A7C15L);
            }
            this.emit(tick);
        }
    }

    private void advanceParticle(Particle particle)
    {
        ((ManagedVanillaParticle) particle).bbs$restoreColor();
        particle.tick();
        ((ManagedVanillaParticle) particle).bbs$saveColor();
        this.applyColor(particle);
    }

    private void removeDead()
    {
        this.particles.removeIf(particle ->
        {
            if (!particle.isAlive())
            {
                this.birthSeeds.remove(particle);
                return true;
            }
            return false;
        });
    }

    private void emit(int tick)
    {
        if (this.world == null || this.effect == null || this.form.paused.get())
        {
            return;
        }

        if (this.countdown-- > 0)
        {
            return;
        }

        if (this.emissionFilter != null && !this.emissionFilter.test(tick))
        {
            this.countdown = Math.max(1, this.form.frequency.get()) - 1;
            return;
        }

        if (this.emissionTransform != null)
        {
            EmissionTransform sample = this.emissionTransform.apply(tick);
            this.position.set(sample.position());
            this.rotation.set(sample.rotation());
            this.setVelocity(sample.velocity());
            this.form.offsetX.set(Math.abs(sample.spread().x));
            this.form.offsetY.set(Math.abs(sample.spread().y));
            this.form.offsetZ.set(Math.abs(sample.spread().z));
            this.scale = sample.scale();
        }

        MinecraftClient client = MinecraftClient.getInstance();
        Vector3f velocity = new Vector3f();
        Vector3f offset = new Vector3f();
        Matrix3f scatter = new Matrix3f();
        int count = Math.min(Math.max(0, this.form.count.get()), MAX_PARTICLES - this.particles.size());

        int shape = this.form.shape.get();
        float shapeRadius = this.form.shapeRadius.get();
        boolean shapeShell = this.form.shapeShell.get();
        int velocityMode = this.form.velocityMode.get();

        for (int i = 0; i < count; i++)
        {
            ParticleShapeSampler.sampleOffset(
                shape, shapeRadius, shapeShell,
                this.form.offsetX.get(), this.form.offsetY.get(), this.form.offsetZ.get(),
                this.random, this.sampledOffset
            );
            offset.set(this.sampledOffset[0], this.sampledOffset[1], this.sampledOffset[2]);

            if (this.form.local.get())
            {
                this.rotation.transform(offset);
            }

            if (this.explicitVelocity)
            {
                velocity.set(this.velocityOverride);
            }
            else if (velocityMode == VanillaParticleForm.VELOCITY_RADIAL)
            {
                if (offset.lengthSquared() > 1.0E-6F)
                {
                    velocity.set(offset).normalize().mul(this.form.velocity.get());
                }
                else
                {
                    velocity.set(0F, this.form.velocity.get(), 0F);
                }
            }
            else if (velocityMode == VanillaParticleForm.VELOCITY_VECTOR)
            {
                velocity.set(this.form.velX.get(), this.form.velY.get(), this.form.velZ.get());

                if (this.form.local.get())
                {
                    this.rotation.transform(velocity);
                }
            }
            else
            {
                this.rotation.transform(velocity.set(0F, 0F, this.form.velocity.get()));
            }

            scatter.identity()
                .rotateY(MathUtils.toRad(this.form.scatteringYaw.get()) * (this.random.nextFloat() - 0.5F))
                .rotateX(MathUtils.toRad(this.form.scatteringPitch.get()) * (this.random.nextFloat() - 0.5F))
                .transform(velocity);

            Particle particle;
            long birthSeed = 0L;
            if (this.isolated)
            {
                birthSeed = this.random.nextLong();
                try (VanillaParticleScope scope = VanillaParticleScope.seeded(birthSeed))
                {
                    particle = this.create(offset, velocity);
                }
            }
            else
            {
                particle = this.create(offset, velocity);
            }

            if (particle != null)
            {
                ((ManagedVanillaParticle) particle).bbs$setEmitter(this);
                if (this.isolated)
                {
                    this.birthSeeds.put(particle, birthSeed);
                    ((ManagedVanillaParticle) particle).bbs$setCollision(this.collision);
                    particle.scale(this.scale);
                    if (this.lifetime > 0)
                    {
                        particle.setMaxAge(this.lifetime);
                    }
                }

                this.applyColor(particle);
                this.particles.add(particle);
                if (!this.reconstructing && !this.isolated)
                {
                    client.particleManager.addParticle(particle);
                }
            }
        }

        this.countdown = Math.max(1, this.form.frequency.get()) - 1;
    }

    private Particle create(Vector3f offset, Vector3f velocity)
    {
        return ((VanillaParticleFactory) MinecraftClient.getInstance().particleManager).bbs$createParticle(this.effect,
            this.position.x + offset.x, this.position.y + offset.y, this.position.z + offset.z,
            velocity.x, velocity.y, velocity.z);
    }
}
