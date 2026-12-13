package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Arrays;
import java.util.Random;

/**
 * Highly optimized, GPU-batched realistic underwater ocean atmosphere renderer.
 *
 * <p>Renders a continuous seamless abyssal depth gradient, sun crest bloom,
 * gentle caustics, and volumetric sunbeams that organically take turns fading in
 * and out with smooth, calm marine currents.</p>
 */
public class UIOceanBackground
{
    /** Pitch black ocean abyss bottom tone. */
    public static final int ABYSS_BOTTOM = Colors.A100 | 0x00060e;
    /** Mid-depth navy marine tone. */
    public static final int ABYSS_MID = Colors.A100 | 0x011b33;
    /** Surface luminous ocean blue tone. */
    public static final int SURFACE_BLUE = Colors.A100 | 0x02456e;

    private static final int RAY_COUNT = 24;
    private static final int RAY_SEGMENTS = 7;
    private static final int SURFACE_WAVE_SUBDIVS = 24;
    private static final int BUBBLE_COUNT = 36;

    /* Precomputed radial glow weights for zero sqrt runtime calls */
    private static final int GLOW_GRID = 16;
    private static final float[][] GLOW_WEIGHTS = new float[GLOW_GRID + 1][GLOW_GRID + 1];

    static
    {
        float half = GLOW_GRID * 0.5F;
        float invHalf = 1.0F / half;

        for (int r = 0; r <= GLOW_GRID; r++)
        {
            float dy = (r - half) * invHalf;
            float dySq = dy * dy;

            for (int c = 0; c <= GLOW_GRID; c++)
            {
                float dx = (c - half) * invHalf;
                float distSq = dx * dx + dySq;

                if (distSq < 1.0F)
                {
                    float d = (float) Math.sqrt(distSq);
                    float f = 1.0F - d;
                    GLOW_WEIGHTS[r][c] = f * f * (3.0F - 2.0F * f);
                }
                else
                {
                    GLOW_WEIGHTS[r][c] = 0.0F;
                }
            }
        }
    }

    private float parallaxX;
    private float parallaxY;
    private long lastTime = -1L;
    private float accumTime;

    private final Sunbeam[] rays = new Sunbeam[RAY_COUNT];
    private final Bubble[] bubbles = new Bubble[BUBBLE_COUNT];

    public UIOceanBackground()
    {
        Random random = new Random(0x0CEA30L);

        /* 24 Rays covering the entire ocean expanse across 3 depth planes:
         * Layer 0: Background (8 rays, depth 0.20-0.38)
         * Layer 1: Midground  (9 rays, depth 0.45-0.70)
         * Layer 2: Foreground (7 rays, depth 0.80-1.00)
         *
         * Distributed to cover:
         * - Upper-Left corner (origins 0.10 to 0.42, travel down-left)
         * - Center expanse (origins 0.45 to 0.78, travel down-left)
         * - Lower-Right corner (origins 0.80 to 1.02, fan into the bottom-right)
         */
        float[] baseOrigins = {
            /* Layer 0: Background (8 rays) */
            0.10F, 0.28F, 0.46F, 0.62F, 0.74F, 0.84F, 0.92F, 0.98F,
            /* Layer 1: Midground (9 rays) */
            0.16F, 0.32F, 0.48F, 0.58F, 0.68F, 0.78F, 0.86F, 0.92F, 0.99F,
            /* Layer 2: Foreground (7 rays) */
            0.22F, 0.38F, 0.54F, 0.68F, 0.80F, 0.88F, 0.96F
        };

        float[] baseSpreads = {
            /* Layer 0: Background (8 rays) */
            -0.30F, -0.35F, -0.38F, -0.38F, -0.35F, -0.18F, -0.05F, +0.05F,
            /* Layer 1: Midground (9 rays) */
            -0.32F, -0.36F, -0.42F, -0.44F, -0.40F, -0.35F, -0.14F, +0.00F, +0.08F,
            /* Layer 2: Foreground (7 rays) */
            -0.32F, -0.38F, -0.45F, -0.42F, -0.32F, -0.10F, +0.02F
        };

        for (int i = 0; i < RAY_COUNT; i++)
        {
            Sunbeam ray = new Sunbeam();
            float origin = baseOrigins[i] + (random.nextFloat() - 0.5F) * 0.04F;
            float spread = baseSpreads[i] + (random.nextFloat() - 0.5F) * 0.04F;

            ray.originU = origin;
            ray.angleSpread = spread;

            int layer = i < 8 ? 0 : (i < 17 ? 1 : 2);

            if (layer == 0)
            {
                /* Layer 0: Background Hazy (soft, wide, atmospheric) */
                float norm = i / 7.0F;
                ray.depth = 0.20F + norm * 0.18F;
                ray.topWidth = 24F + random.nextFloat() * 20F;
                ray.bottomWidth = 130F + random.nextFloat() * 60F;
                ray.reach = 0.68F + random.nextFloat() * 0.22F;
                ray.waveFrequency = 0.7F + random.nextFloat() * 0.5F;
                ray.waveAmplitude = 2.0F + random.nextFloat() * 2.5F;
                ray.currentSpeed = 0.12F + random.nextFloat() * 0.16F;
                ray.cycleSpeed = 0.11F + random.nextFloat() * 0.16F;
                ray.cycleThreshold = 0.30F + random.nextFloat() * 0.15F;
                ray.baseAlpha = 0.16F + random.nextFloat() * 0.09F;
                ray.topColorTint = 0x82ecff;
                ray.midColorTint = 0x008da8;
            }
            else if (layer == 1)
            {
                /* Layer 1: Midground (balanced body rays) */
                float norm = (i - 8) / 8.0F;
                ray.depth = 0.46F + norm * 0.24F;
                ray.topWidth = 16F + random.nextFloat() * 18F;
                ray.bottomWidth = 90F + random.nextFloat() * 40F;
                ray.reach = 0.76F + random.nextFloat() * 0.24F;
                ray.waveFrequency = 0.9F + random.nextFloat() * 0.7F;
                ray.waveAmplitude = 2.5F + random.nextFloat() * 3.0F;
                ray.currentSpeed = 0.15F + random.nextFloat() * 0.18F;
                ray.cycleSpeed = 0.14F + random.nextFloat() * 0.18F;
                ray.cycleThreshold = 0.26F + random.nextFloat() * 0.14F;
                ray.baseAlpha = 0.28F + random.nextFloat() * 0.10F;
                ray.topColorTint = 0x9ef5ff;
                ray.midColorTint = 0x00bce6;
            }
            else
            {
                /* Layer 2: Foreground (crisp hero rays) */
                float norm = (i - 17) / 6.0F;
                ray.depth = 0.80F + norm * 0.20F;
                ray.topWidth = 14F + random.nextFloat() * 15F;
                ray.bottomWidth = 80F + random.nextFloat() * 35F;
                ray.reach = 0.85F + random.nextFloat() * 0.20F;
                ray.waveFrequency = 1.0F + random.nextFloat() * 0.8F;
                ray.waveAmplitude = 3.0F + random.nextFloat() * 3.5F;
                ray.currentSpeed = 0.18F + random.nextFloat() * 0.20F;
                ray.cycleSpeed = 0.16F + random.nextFloat() * 0.20F;
                ray.cycleThreshold = 0.22F + random.nextFloat() * 0.12F;
                ray.baseAlpha = 0.38F + random.nextFloat() * 0.14F;
                ray.topColorTint = 0xfaffff;
                ray.midColorTint = 0x5ce6ff;
            }

            ray.currentPhase = random.nextFloat() * (float) (Math.PI * 2);
            ray.cyclePhase = random.nextFloat() * (float) (Math.PI * 2);
            ray.shimmerSpeed = 1.0F + random.nextFloat() * 1.4F;
            ray.shimmerPhase = random.nextFloat() * (float) (Math.PI * 2);

            this.rays[i] = ray;
        }

        /* Sort back-to-front by depth once at startup for 0 runtime overhead depth rendering */
        Arrays.sort(this.rays, (a, b) -> Float.compare(a.depth, b.depth));

        /* Initialize floating calm luminous points (large dots with soft halos) */
        for (int i = 0; i < BUBBLE_COUNT; i++)
        {
            Bubble bubble = new Bubble();

            bubble.u = random.nextFloat();
            bubble.v = random.nextFloat();
            bubble.depth = 0.25F + random.nextFloat() * 0.75F;
            bubble.size = 1.4F + random.nextFloat() * 1.8F;
            bubble.wobbleSpeed = 0.8F + random.nextFloat() * 1.0F;
            bubble.wobblePhase = random.nextFloat() * (float) (Math.PI * 2);
            bubble.wobbleAmp = 0.004F + random.nextFloat() * 0.006F;
            bubble.driftY = -0.0015F - random.nextFloat() * 0.0025F;
            bubble.baseAlpha = 0.35F + random.nextFloat() * 0.45F;

            this.bubbles[i] = bubble;
        }
    }

    /**
     * Standard full-power render entrypoint.
     */
    public void render(UIContext context, Area area)
    {
        this.render(context, area, 1.0F, 1.0F);
    }

    /**
     * Renders the complete realistic ocean atmosphere with an energy factor for smooth fade transitions.
     */
    public void render(UIContext context, Area area, float energy)
    {
        this.render(context, area, energy, energy);
    }

    /**
     * Renders the complete realistic ocean atmosphere with independent background and particle energy factors.
     */
    public void render(UIContext context, Area area, float energy, float particleEnergy)
    {
        this.render(context, area, energy, particleEnergy, 1.0F, 1.0F, true, true);
    }

    /**
     * Renders the ocean atmosphere with full control over speed, effect intensity, parallax, and cursor glow.
     */
    public void render(UIContext context, Area area, float energy, float particleEnergy, float effectIntensity, float speed, boolean parallaxEnabled, boolean cursorGlowEnabled)
    {
        if (area.w <= 0 || area.h <= 0 || energy <= 0.001F)
        {
            return;
        }

        float dt = this.updateMotion(context, area, parallaxEnabled, speed);
        float timeSec = this.accumTime;
        float clampedEffect = Math.max(0F, Math.min(1.5F, effectIntensity));

        /* 1. Seamless abyssal gradient, sun bloom, and surface caustics (1 draw call) */
        this.renderAbyssAndSurfaceCaustics(context, area, energy, clampedEffect, timeSec);

        /* 2. Curved volumetric ocean god rays with gentle current sway & turn-taking (1 draw call) */
        if (clampedEffect > 0.01F)
        {
            this.renderCurvedGodRays(context, area, energy * clampedEffect, timeSec);
        }

        /* 3. Luminous calm ambient points & interactive water ripple halo (1 draw call) */
        this.renderParticulatesAndHalo(context, area, particleEnergy * clampedEffect, cursorGlowEnabled, timeSec);
    }

    /**
     * Updates smooth mouse parallax and accumulated animation clock.
     */
    private float updateMotion(UIContext context, Area area, boolean parallaxEnabled, float speed)
    {
        long now = System.currentTimeMillis();
        float dt = this.lastTime > 0 ? Math.min((now - this.lastTime) / 1000F, 0.1F) : 0.016F;

        this.lastTime = now;
        this.accumTime += dt * Math.max(0F, speed);

        if (this.accumTime > 100000F)
        {
            this.accumTime -= 100000F;
        }

        float targetX = 0F;
        float targetY = 0F;

        if (parallaxEnabled)
        {
            targetX = (context.mouseX - area.mx()) / (float) Math.max(1, area.w / 2);
            targetY = (context.mouseY - area.my()) / (float) Math.max(1, area.h / 2);

            targetX = Math.max(-1F, Math.min(1F, targetX));
            targetY = Math.max(-1F, Math.min(1F, targetY));
        }

        float smoothFactor = 1.0F - (float) Math.exp(-dt * 4.0F);

        this.parallaxX += (targetX - this.parallaxX) * smoothFactor;
        this.parallaxY += (targetY - this.parallaxY) * smoothFactor;

        return dt;
    }

    /**
     * Renders seamless, continuous abyssal depth gradients, sun bloom pool, and wave caustics in 1 draw call.
     */
    private void renderAbyssAndSurfaceCaustics(UIContext context, Area area, float energy, float effectIntensity, float timeSec)
    {
        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        int midY = area.y + (int) (area.h * 0.48F);

        int alpha = (int) (0xFF * energy);
        int surfaceBlue = (alpha << 24) | (SURFACE_BLUE & Colors.RGB);
        int abyssMid = (alpha << 24) | (ABYSS_MID & Colors.RGB);
        int abyssBottom = (alpha << 24) | (ABYSS_BOTTOM & Colors.RGB);

        /* 1. Continuous vertical abyssal background without sharp slope breaks */
        pushQuadPoints(builder, mat, area.x, area.y, area.ex(), midY, surfaceBlue, surfaceBlue, abyssMid, abyssMid);
        pushQuadPoints(builder, mat, area.x, midY, area.ex(), area.ey(), abyssMid, abyssMid, abyssBottom, abyssBottom);

        if (effectIntensity > 0.01F)
        {
            /* 2. Top-right surface sun bloom pool (sunlight source guiding the rays) */
            float shimmer = 0.88F + 0.12F * (float) Math.sin(timeSec * 1.2D);
            int sunAlpha = Math.min(255, (int) (0x55 * energy * effectIntensity * shimmer));
            int sunPeakColor = (sunAlpha << 24) | 0xbbf5ff;
            int sunMidColor = ((sunAlpha / 2) << 24) | 0x6ce6ff;
            int sunDimColor = ((sunAlpha / 6) << 24) | 0x40c4ff;
            float sunH = area.h * 0.60F;

            float midX = area.x + area.w * 0.50F;

            /* Left half ambient surface light */
            pushQuadSkewed(
                builder, mat,
                area.x, area.y, midX, area.y,
                area.x, area.y + sunH * 0.6F, midX, area.y + sunH * 0.85F,
                sunDimColor, sunMidColor, 0, 0
            );

            /* Right half sun aperture hotspot */
            pushQuadSkewed(
                builder, mat,
                midX, area.y, area.ex(), area.y,
                midX, area.y + sunH * 0.85F, area.ex(), area.y + sunH,
                sunMidColor, sunPeakColor, 0, 0
            );

            /* 3. Surface wave caustics ribbons (fade to 0 at bottom) */
            this.pushSurfaceCausticRibbons(builder, mat, area, energy * effectIntensity, timeSec);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
            context.batcher.getContext().draw();
        }
    }

    /**
     * Generates flowing wave caustics ribbons near the surface that smoothly decay to 0.
     */
    private void pushSurfaceCausticRibbons(BufferBuilder builder, Matrix4f mat, Area area, float energy, float timeSec)
    {
        float causticH = Math.min(100F, area.h * 0.20F);
        float stepX = (float) area.w / SURFACE_WAVE_SUBDIVS;

        for (int waveLayer = 0; waveLayer < 2; waveLayer++)
        {
            float speedMult = waveLayer == 0 ? 0.8F : -0.5F;
            float freqMult = waveLayer == 0 ? 0.012F : 0.018F;
            float phaseOffset = waveLayer * 2.2F;
            int baseAlpha = Math.min(255, (int) ((waveLayer == 0 ? 0x24 : 0x16) * energy));

            if (baseAlpha <= 0)
            {
                continue;
            }

            int causticColor = waveLayer == 0 ? 0xc8faff : 0x5ce6ff;

            for (int s = 0; s < SURFACE_WAVE_SUBDIVS; s++)
            {
                float x1 = area.x + s * stepX;
                float x2 = x1 + stepX;

                /* Caustics are stronger near the sun source on the right */
                float u1 = s / (float) SURFACE_WAVE_SUBDIVS;
                float u2 = (s + 1) / (float) SURFACE_WAVE_SUBDIVS;
                int a1 = (int) (baseAlpha * (0.35F + 0.65F * u1));
                int a2 = (int) (baseAlpha * (0.35F + 0.65F * u2));

                int c1 = (a1 << 24) | causticColor;
                int c2 = (a2 << 24) | causticColor;

                float wave1 = (float) (Math.sin((x1 - area.x) * freqMult + timeSec * 1.4F * speedMult + phaseOffset)
                    + Math.sin((x1 - area.x) * freqMult * 1.8F - timeSec * 0.9F)) * 4.0F;

                float wave2 = (float) (Math.sin((x2 - area.x) * freqMult + timeSec * 1.4F * speedMult + phaseOffset)
                    + Math.sin((x2 - area.x) * freqMult * 1.8F - timeSec * 0.9F)) * 4.0F;

                float yTop1 = area.y + Math.max(0F, wave1 * 0.3F);
                float yTop2 = area.y + Math.max(0F, wave2 * 0.3F);
                float yBot1 = area.y + causticH + wave1;
                float yBot2 = area.y + causticH + wave2;

                pushQuadSkewed(builder, mat, x1, yTop1, x2, yTop2, x1, yBot1, x2, yBot2, c1, c2, 0, 0);
            }
        }
    }

    /**
     * Batches all curved volumetric god rays into a single GPU draw call.
     * Rays take turns appearing and disappearing organically, with gentle, calm marine sway.
     */
    private void renderCurvedGodRays(UIContext context, Area area, float energy, float timeSec)
    {
        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        for (int i = 0; i < RAY_COUNT; i++)
        {
            Sunbeam ray = this.rays[i];

            /* Turn-taking appearance cycle: smooth fade in, linger, smooth fade out to 0 */
            float cycle = (float) Math.sin(timeSec * ray.cycleSpeed + ray.cyclePhase);
            float normCycle = cycle * 0.5F + 0.5F;

            if (normCycle < ray.cycleThreshold)
            {
                continue; /* Ray is currently dormant / taking its turn off */
            }

            float rawPresence = (normCycle - ray.cycleThreshold) / (1.0F - ray.cycleThreshold);
            float presence = rawPresence * rawPresence * (3.0F - 2.0F * rawPresence); /* Smoothstep curve */

            /* Micro-shimmer while ray is active */
            float shimmer = 0.88F + 0.12F * (float) Math.sin(timeSec * ray.shimmerSpeed + ray.shimmerPhase);
            float currentAlphaFactor = ray.baseAlpha * presence * shimmer * energy;
            int alphaInt = Math.min(255, (int) (currentAlphaFactor * 255F));

            if (alphaInt <= 0)
            {
                continue;
            }

            float parallaxOrigin = this.parallaxX * (10F + 25F * ray.depth);
            float parallaxBot = this.parallaxX * (20F + 45F * ray.depth);

            float originX = area.x + ray.originU * area.w + parallaxOrigin;
            float rayTotalH = area.h * ray.reach;
            float targetBotCenter = originX + ray.angleSpread * area.w + parallaxBot;

            float prevY = area.y;
            float prevCenterX = originX;
            float prevWidth = ray.topWidth;
            int prevCoreColor = (alphaInt << 24) | ray.topColorTint;
            int prevPlumeColor = ((alphaInt * 4 / 9) << 24) | ray.midColorTint;

            /* Farther rays have wider, softer diffuse plumes; closer rays are sharper */
            float plumeRatio = 0.32F + 0.22F * (1.0F - ray.depth);

            for (int seg = 1; seg <= RAY_SEGMENTS; seg++)
            {
                float t = seg / (float) RAY_SEGMENTS;
                float curY = area.y + t * rayTotalH + this.parallaxY * (8F + 14F * ray.depth);

                /* Calm, gentle marine current lateral sway */
                float sway = (float) Math.sin(timeSec * ray.currentSpeed + ray.currentPhase + t * ray.waveFrequency) * (ray.waveAmplitude * t);
                float curCenterX = originX + (targetBotCenter - originX) * t + sway;
                float curWidth = ray.topWidth + (ray.bottomWidth - ray.topWidth) * t;

                /* Vertical alpha decay with depth (Rayleigh dispersion into ocean depths) */
                float depthFactor = (1.0F - t);
                float segAlphaFactor = depthFactor * depthFactor;
                int segAlphaInt = (int) (alphaInt * segAlphaFactor);

                int curColorTint = t < 0.40F ? ray.topColorTint : ray.midColorTint;
                int curCoreColor = (segAlphaInt << 24) | curColorTint;
                int curPlumeColor = ((segAlphaInt * 4 / 9) << 24) | ray.midColorTint;

                /* 1. Core sunbeam segment */
                float pX1 = prevCenterX - prevWidth * 0.5F;
                float pX2 = prevCenterX + prevWidth * 0.5F;
                float cX1 = curCenterX - curWidth * 0.5F;
                float cX2 = curCenterX + curWidth * 0.5F;

                pushQuadSkewed(builder, mat, pX1, prevY, pX2, prevY, cX1, curY, cX2, curY, prevCoreColor, prevCoreColor, curCoreColor, curCoreColor);

                /* 2. Soft left outer plume */
                float pOutL = pX1 - prevWidth * plumeRatio;
                float cOutL = cX1 - curWidth * plumeRatio;
                pushQuadSkewed(builder, mat, pOutL, prevY, pX1, prevY, cOutL, curY, cX1, curY, 0, prevPlumeColor, 0, curPlumeColor);

                /* 3. Soft right outer plume */
                float pOutR = pX2 + prevWidth * plumeRatio;
                float cOutR = cX2 + curWidth * plumeRatio;
                pushQuadSkewed(builder, mat, pOutR, prevY, pX2, prevY, cOutR, curY, cX2, curY, prevPlumeColor, 0, curPlumeColor, 0);

                prevY = curY;
                prevCenterX = curCenterX;
                prevWidth = curWidth;
                prevCoreColor = curCoreColor;
                prevPlumeColor = curPlumeColor;
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
            context.batcher.getContext().draw();
        }
    }

    /**
     * Renders calm luminous floating points and interactive cursor ripple in 1 combined draw call.
     */
    private void renderParticulatesAndHalo(UIContext context, Area area, float energy, boolean cursorGlowEnabled, float timeSec)
    {
        if (energy <= 0.001F && !cursorGlowEnabled)
        {
            return;
        }

        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        if (energy > 0.001F)
        {
            float clampedEnergy = Math.min(1.5F, energy);
            float wrapPad = 25F;
            float minX = area.x - wrapPad;
            float maxX = area.ex() + wrapPad;
            float totalW = maxX - minX;

            float minY = area.y - wrapPad;
            float maxY = area.ey() + wrapPad;
            float totalH = maxY - minY;

            /* Dynamic displacement matching panel exit movement */
            float exitDy = Math.max(0F, 1.0F - clampedEnergy) * 16.0F;

            /* 1. Large Calm Luminous Points with Soft Halo */
            for (int i = 0; i < BUBBLE_COUNT; i++)
            {
                Bubble bubble = this.bubbles[i];

                float wobble = (float) Math.sin(timeSec * bubble.wobbleSpeed + bubble.wobblePhase) * bubble.wobbleAmp;
                float normX = ((bubble.u + wobble) % 1.0F + 1.0F) % 1.0F;
                float normY = ((bubble.v + timeSec * bubble.driftY) % 1.0F + 1.0F) % 1.0F;

                float x = area.x + normX * area.w + this.parallaxX * (bubble.depth * 30F);
                float y = area.y + normY * area.h + this.parallaxY * (bubble.depth * 22F) + exitDy * (0.6F + 0.4F * bubble.depth);

                while (x < minX) x += totalW;
                while (x > maxX) x -= totalW;

                while (y < minY) y += totalH;
                while (y > maxY) y -= totalH;

                /* Ambient twinkle, stabilized during exit transition so points don't flicker/pop */
                float rawTwinkle = 0.65F + 0.35F * (float) Math.sin(timeSec * 1.5F + bubble.wobblePhase);
                float twinkle = clampedEnergy < 1.0F ? (rawTwinkle * clampedEnergy + 0.85F * (1.0F - clampedEnergy)) : rawTwinkle;

                float alphaFactor = bubble.baseAlpha * twinkle * (0.6F + 0.4F * bubble.depth) * clampedEnergy;
                int alphaInt = Math.min(255, (int) (alphaFactor * 255F));

                if (alphaInt <= 0)
                {
                    continue;
                }

                int bubbleColor = (alphaInt << 24) | (bubble.depth > 0.5F ? Colors.WHITE : 0xa4f2ff);
                float sz = bubble.size * (0.7F + 0.3F * Math.min(1F, clampedEnergy));

                if (sz > 1.8F)
                {
                    int haloColor = ((alphaInt / 3) << 24) | 0x38d4f8;
                    pushQuad(builder, mat, x - 1.2F, y - 1.2F, sz + 2.4F, sz + 2.4F, haloColor, haloColor, haloColor, haloColor);
                }

                pushQuad(builder, mat, x, y, sz, sz, bubbleColor, bubbleColor, bubbleColor, bubbleColor);
            }
        }

        /* 2. Interactive Water Ripple Halo under Cursor */
        if (cursorGlowEnabled && context.mouseX >= area.x - 100 && context.mouseX <= area.ex() + 100
            && context.mouseY >= area.y - 100 && context.mouseY <= area.ey() + 100)
        {
            int haloAlpha = Math.min(255, (int) (0x1e * Math.max(0.5F, Math.min(1.5F, energy))));

            if (haloAlpha > 0)
            {
                int haloColor = (haloAlpha << 24) | 0x5ee2ff;
                pushSmoothRadialGlow(builder, mat, context.mouseX, context.mouseY, 85F, haloColor);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
            context.batcher.getContext().draw();
        }
    }

    private static void pushQuad(BufferBuilder builder, Matrix4f mat, float x, float y, float w, float h, int cTopLeft, int cTopRight, int cBotLeft, int cBotRight)
    {
        builder.vertex(mat, x, y, 0).color(cTopLeft);
        builder.vertex(mat, x, y + h, 0).color(cBotLeft);
        builder.vertex(mat, x + w, y + h, 0).color(cBotRight);
        builder.vertex(mat, x + w, y, 0).color(cTopRight);
    }

    private static void pushQuadPoints(BufferBuilder builder, Matrix4f mat, float x1, float y1, float x2, float y2, int cTopLeft, int cTopRight, int cBotLeft, int cBotRight)
    {
        builder.vertex(mat, x1, y1, 0).color(cTopLeft);
        builder.vertex(mat, x1, y2, 0).color(cBotLeft);
        builder.vertex(mat, x2, y2, 0).color(cBotRight);
        builder.vertex(mat, x2, y1, 0).color(cTopRight);
    }

    private static void pushQuadSkewed(BufferBuilder builder, Matrix4f mat, float xTL, float yTL, float xTR, float yTR, float xBL, float yBL, float xBR, float yBR, int cTL, int cTR, int cBL, int cBR)
    {
        builder.vertex(mat, xTL, yTL, 0).color(cTL);
        builder.vertex(mat, xBL, yBL, 0).color(cBL);
        builder.vertex(mat, xBR, yBR, 0).color(cBR);
        builder.vertex(mat, xTR, yTR, 0).color(cTR);
    }

    private static void pushSmoothRadialGlow(BufferBuilder builder, Matrix4f mat, float cx, float cy, float radius, int centerColor)
    {
        int maxAlpha = centerColor >>> 24;
        int rgb = centerColor & 0x00ffffff;

        float step = (radius * 2.0F) / GLOW_GRID;
        float startX = cx - radius;
        float startY = cy - radius;

        for (int r = 0; r < GLOW_GRID; r++)
        {
            float y1 = startY + r * step;

            for (int c = 0; c < GLOW_GRID; c++)
            {
                float wTL = GLOW_WEIGHTS[r][c];
                float wTR = GLOW_WEIGHTS[r][c + 1];
                float wBL = GLOW_WEIGHTS[r + 1][c];
                float wBR = GLOW_WEIGHTS[r + 1][c + 1];

                if (wTL > 0F || wTR > 0F || wBL > 0F || wBR > 0F)
                {
                    float x1 = startX + c * step;

                    int cTL = ((int) (maxAlpha * wTL) << 24) | rgb;
                    int cTR = ((int) (maxAlpha * wTR) << 24) | rgb;
                    int cBL = ((int) (maxAlpha * wBL) << 24) | rgb;
                    int cBR = ((int) (maxAlpha * wBR) << 24) | rgb;

                    pushQuad(builder, mat, x1, y1, step, step, cTL, cTR, cBL, cBR);
                }
            }
        }
    }

    /**
     * Data holder for a single pre-allocated curved sunbeam ray.
     */
    private static class Sunbeam
    {
        float originU;
        float angleSpread;
        float topWidth;
        float bottomWidth;
        float reach;
        float waveFrequency;
        float waveAmplitude;
        float currentSpeed;
        float currentPhase;
        float cycleSpeed;
        float cyclePhase;
        float cycleThreshold;
        float shimmerSpeed;
        float shimmerPhase;
        float baseAlpha;
        float depth;
        int topColorTint;
        int midColorTint;
    }

    /**
     * Data holder for a single pre-allocated micro-bubble.
     */
    private static class Bubble
    {
        float u;
        float v;
        float depth;
        float size;
        float wobbleSpeed;
        float wobblePhase;
        float wobbleAmp;
        float driftY;
        float baseAlpha;
    }
}
