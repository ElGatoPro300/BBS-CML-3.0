package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Owns emission and film time while Minecraft keeps its particle render pipeline. */
public final class VanillaParticleEmitter
{
    private static final int PREVIEW_HISTORY = 100;
    private static final int MAX_PARTICLES = 8192;

    private final VanillaParticleForm form;
    private final boolean isolated;
    private final List<Particle> particles = new ArrayList<>();
    private final List<Particle> particleView = Collections.unmodifiableList(this.particles);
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

    public void synchronize(Vector3d position, Matrix3f rotation, float tick, float transition)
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
        this.particles.removeIf(particle -> !particle.isAlive());

        if (this.timeline)
        {
            int target = Math.max(0, (int) Math.floor(tick));

            if (this.filmTick == Integer.MIN_VALUE || target < this.filmTick || target > this.filmTick + 1)
            {
                this.clear();
                this.random.setSeed(0L);

                /* Reconstruct a bounded history at the sampled emitter transform. */
                int history = Math.min(PREVIEW_HISTORY, MAX_PARTICLES / Math.max(1, this.form.count.get()));
                int start = Math.max(0, target - history);
                int frequency = Math.max(1, this.form.frequency.get());
                this.countdown = (frequency - start % frequency) % frequency;
                this.reconstructing = true;

                try
                {
                    for (int frame = start; frame <= target; frame++)
                    {
                        this.advance();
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
                this.advance();
            }

            this.filmTick = target;
        }

        this.particles.forEach(this::applyColor);
    }

    public void tick()
    {
        if (!this.timeline && this.world != null && this.lastRender != 0L)
        {
            this.emit();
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

    private void clear()
    {
        this.particles.forEach(Particle::markDead);
        this.particles.clear();
        this.countdown = 0;
        this.filmTick = Integer.MIN_VALUE;
    }

    private void advance()
    {
        this.particles.forEach(particle -> {
            ((ManagedVanillaParticle) particle).bbs$restoreColor();
            particle.tick();
            ((ManagedVanillaParticle) particle).bbs$saveColor();
            this.applyColor(particle);
        });
        this.particles.removeIf(particle -> !particle.isAlive());
        this.emit();
    }

    private void emit()
    {
        if (this.world == null || this.effect == null || this.form.paused.get())
        {
            return;
        }

        if (this.countdown-- > 0)
        {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        Vector3f velocity = new Vector3f();
        Vector3f offset = new Vector3f();
        Matrix3f scatter = new Matrix3f();
        int count = Math.min(Math.max(0, this.form.count.get()), MAX_PARTICLES - this.particles.size());

        for (int i = 0; i < count; i++)
        {
            this.rotation.transform(velocity.set(0F, 0F, this.form.velocity.get()));
            scatter.identity()
                .rotateY(MathUtils.toRad(this.form.scatteringYaw.get()) * (this.random.nextFloat() - 0.5F))
                .rotateX(MathUtils.toRad(this.form.scatteringPitch.get()) * (this.random.nextFloat() - 0.5F))
                .transform(velocity);
            offset.set((this.random.nextFloat() * 2F - 1F) * this.form.offsetX.get(),
                (this.random.nextFloat() * 2F - 1F) * this.form.offsetY.get(),
                (this.random.nextFloat() * 2F - 1F) * this.form.offsetZ.get());

            if (this.form.local.get())
            {
                this.rotation.transform(offset);
            }

            Particle particle = ((VanillaParticleFactory) client.particleManager).bbs$createParticle(this.effect,
                this.position.x + offset.x, this.position.y + offset.y, this.position.z + offset.z,
                velocity.x, velocity.y, velocity.z);

            if (particle != null)
            {
                ((ManagedVanillaParticle) particle).bbs$setEmitter(this);
                if (this.isolated)
                {
                    ((ManagedVanillaParticle) particle).bbs$setCollision(false);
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
}
