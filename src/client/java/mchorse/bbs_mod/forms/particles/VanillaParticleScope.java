package mchorse.bbs_mod.forms.particles;

import net.minecraft.client.MinecraftClient;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

/** A nested simulation/render scope suppresses external side effects and optionally seeds native construction. */
public final class VanillaParticleScope implements AutoCloseable
{
    private final IsolatedParticleHost host;
    private final VanillaParticleScope previous;
    private final Long seed;
    private final boolean translucent;
    private final Integer light;
    private long randomState;

    public static boolean active()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.isOnThread() && client.particleManager instanceof IsolatedParticleHost host && host.bbs$getParticleScope() != null;
    }

    public static Long seed()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }
        if (MinecraftClient.getInstance().particleManager instanceof IsolatedParticleHost host)
        {
            VanillaParticleScope scope = host.bbs$getParticleScope();
            return scope == null ? null : scope.seed;
        }
        return null;
    }

    public static VanillaParticleScope isolated()
    {
        return isolated(false);
    }

    public static VanillaParticleScope isolated(boolean translucent)
    {
        return new VanillaParticleScope(null, translucent, null);
    }

    public static boolean translucent()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return false;
        }
        if (MinecraftClient.getInstance().particleManager instanceof IsolatedParticleHost host)
        {
            VanillaParticleScope scope = host.bbs$getParticleScope();
            return scope != null && scope.translucent;
        }
        return false;
    }

    public static VanillaParticleScope seeded(long seed)
    {
        return new VanillaParticleScope(seed, false, null);
    }

    public static VanillaParticleScope lit(int light)
    {
        return lit(light, false);
    }

    public static VanillaParticleScope lit(int light, boolean translucent)
    {
        return new VanillaParticleScope(null, translucent, light);
    }

    public static void applyTransparency()
    {
        if (translucent())
        {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.depthMask(false);
        }
    }

    public static Double random()
    {
        if (MinecraftClient.getInstance().isOnThread() && MinecraftClient.getInstance().particleManager instanceof IsolatedParticleHost host)
        {
            VanillaParticleScope scope = host.bbs$getParticleScope();
            while (scope != null)
            {
                if (scope.seed != null)
                {
                    long value = scope.randomState += 0x9E3779B97F4A7C15L;
                    value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
                    value = (value ^ value >>> 27) * 0x94D049BB133111EBL;
                    return ((value ^ value >>> 31) >>> 11) * 0x1.0p-53D;
                }
                scope = scope.previous;
            }
        }
        return null;
    }

    public static Integer light()
    {
        if (MinecraftClient.getInstance().isOnThread() && MinecraftClient.getInstance().particleManager instanceof IsolatedParticleHost host)
        {
            VanillaParticleScope scope = host.bbs$getParticleScope();
            while (scope != null)
            {
                if (scope.light != null)
                {
                    return scope.light;
                }
                scope = scope.previous;
            }
        }
        return null;
    }

    private VanillaParticleScope(Long seed, boolean translucent, Integer light)
    {
        this.host = MinecraftClient.getInstance().particleManager instanceof IsolatedParticleHost host ? host : null;
        this.previous = this.host == null ? null : this.host.bbs$getParticleScope();
        this.seed = seed;
        this.translucent = translucent;
        this.light = light;
        this.randomState = seed == null ? 0L : seed;
        if (this.host != null)
        {
            this.host.bbs$setParticleScope(this);
        }
    }

    @Override
    public void close()
    {
        if (this.host != null)
        {
            this.host.bbs$setParticleScope(this.previous);
        }
    }
}
