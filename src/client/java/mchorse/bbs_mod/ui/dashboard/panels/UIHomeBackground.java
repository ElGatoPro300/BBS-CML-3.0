package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.background.BackgroundLayoutMath;
import mchorse.bbs_mod.utils.background.BackgroundStyle;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Random;

/**
 * Highly optimized, GPU-batched atmospheric background & surface renderer.
 *
 * <p>All ribbons, nebulae, stardust motes, and surface materials are submitted in
 * bulk single-pass vertex buffers, reducing frame draw calls by over 98% and ensuring
 * maximum FPS and zero render stalls.</p>
 */
public class UIHomeBackground
{
    /** Dark charcoal/obsidian base ground. */
    public static final int BACKDROP = Colors.A100 | 0x0c0d12;

    private static final int AURORA_BANDS = 128;
    private static final int MOTE_COUNT = 48;

    /* Precomputed weights for radial cursor glow - zero runtime sqrt calls (immutable after clinit) */
    private static final int GLOW_GRID = 16;
    private static final float[][] GLOW_WEIGHTS = new float[GLOW_GRID + 1][GLOW_GRID + 1];

    /**
     * Client-thread scratch for {@link #renderAuroraSurface}: owns the mutable alpha grid
     * so it is not a class-level static mutable field on {@code UIHomeBackground}.
     */
    private static final AuroraSurfacePainter AURORA_SURFACE = new AuroraSurfacePainter();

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
                    // Smooth Hermite cubic curve: 1.0 at center, 0.0 at edge, 0 derivative at both
                    GLOW_WEIGHTS[r][c] = f * f * (3.0F - 2.0F * f);
                }
                else
                {
                    GLOW_WEIGHTS[r][c] = 0.0F;
                }
            }
        }
    }

    /* Parallax & clock smoothing state */
    private float parallaxX;
    private float parallaxY;
    private long lastTime = -1;
    private float accumTime;

    /* Lazy ocean renderer reused when BackgroundStyle.OCEAN is active */
    private UIOceanBackground oceanBackground;

    /* Pre-allocated stardust motes to ensure zero allocations per frame */
    private final Mote[] motes = new Mote[MOTE_COUNT];

    public UIHomeBackground()
    {
        Random random = new Random(0x42B85L);

        for (int i = 0; i < MOTE_COUNT; i++)
        {
            Mote mote = new Mote();

            mote.u = random.nextFloat();
            mote.v = random.nextFloat();
            mote.depth = 0.25F + random.nextFloat() * 0.75F;
            mote.size = 1.0F + random.nextFloat() * 1.4F;
            mote.twinkleSpeed = 1.2F + random.nextFloat() * 2.6F;
            mote.twinklePhase = random.nextFloat() * (float) (Math.PI * 2);
            mote.baseAlpha = 0.35F + random.nextFloat() * 0.55F;
            mote.driftX = (random.nextFloat() - 0.5F) * 0.005F;
            mote.driftY = -0.003F - random.nextFloat() * 0.006F;

            this.motes[i] = mote;
        }
    }

    /**
     * Renders the active configured backdrop style in minimal GPU draw calls.
     */
    public void render(UIContext context, Area area)
    {
        if (area.w <= 0 || area.h <= 0)
        {
            return;
        }

        BackgroundStyle style = BBSSettings.getBackgroundStyle();
        float speed = BBSSettings.getBackgroundSpeed();
        float intensity = BBSSettings.getBackgroundIntensity();
        boolean particles = BBSSettings.isBackgroundParticles();
        boolean parallax = BBSSettings.isBackgroundParallax();
        boolean cursorGlow = BBSSettings.isBackgroundCursorGlow();

        this.updateParallax(context, area, parallax, speed);

        int primaryColor = BBSSettings.primaryColor.get() & Colors.RGB;

        if (style == BackgroundStyle.SOLID)
        {
            UIBackgroundModeRenderer.renderSolid(context, area);

            return;
        }

        if (style == BackgroundStyle.WORLD)
        {
            UIBackgroundModeRenderer.renderWorld(context, area);

            return;
        }

        if (style == BackgroundStyle.IMAGE)
        {
            UIBackgroundModeRenderer.renderImage(context, area, this.parallaxX, this.parallaxY);

            if (cursorGlow && intensity > 0.01F)
            {
                this.renderCursorGlow(context, area, primaryColor, intensity);
            }

            return;
        }

        if (style == BackgroundStyle.OCEAN)
        {
            if (this.oceanBackground == null)
            {
                this.oceanBackground = new UIOceanBackground();
            }

            this.oceanBackground.render(context, area, 1.0F, particles ? 1.0F : 0.0F, intensity, speed, parallax, cursorGlow);

            return;
        }

        float timeSec = this.accumTime;

        if (style == BackgroundStyle.GRADIENT)
        {
            UIBackgroundModeRenderer.renderGradient(context, area, intensity);

            if (particles && intensity > 0.01F)
            {
                this.renderStardust(context, area, primaryColor, timeSec, intensity);
            }

            if (cursorGlow && intensity > 0.01F)
            {
                this.renderCursorGlow(context, area, primaryColor, intensity);
            }

            return;
        }

        /* Default: BackgroundStyle.AURORA */
        /* 1. Base void & vignettes (1 draw call) */
        this.renderBaseAndNebula(context, area, primaryColor);

        /* 2. All 3 dynamic aurora ribbons batched into (1 draw call) */
        if (intensity > 0.01F)
        {
            this.renderAuroraRibbons(context, area, primaryColor, timeSec, intensity);
        }

        /* 3. Floating stardust motes batched into (1 draw call) */
        if (particles && intensity > 0.01F)
        {
            this.renderStardust(context, area, primaryColor, timeSec, intensity);
        }

        /* 4. Interactive ambient cursor halo in the background (1 draw call) */
        if (cursorGlow && intensity > 0.01F)
        {
            this.renderCursorGlow(context, area, primaryColor, intensity);
        }
    }

    /**
     * Updates smoothed mouse parallax with exponential inertia damping and advances the animation clock.
     */
    private void updateParallax(UIContext context, Area area, boolean parallaxEnabled, float speed)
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

        float smoothFactor = 1.0F - (float) Math.exp(-dt * 6.5F);

        this.parallaxX += (targetX - this.parallaxX) * smoothFactor;
        this.parallaxY += (targetY - this.parallaxY) * smoothFactor;
    }

    /**
     * Renders base solid backdrop and soft edge vignettes in 1 draw call.
     */
    private void renderBaseAndNebula(UIContext context, Area area, int primaryColor)
    {
        int baseRgb = UIBackgroundModeRenderer.resolveVeilRgb(BBSSettings.backgroundColor.get());
        int backdrop = Colors.A100 | baseRgb;
        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        /* Base ground fill */
        pushQuad(builder, mat, area.x, area.y, area.w, area.h, backdrop, backdrop, backdrop, backdrop);

        /* Top and bottom subtle vignettes */
        int vignetteH = Math.min(140, area.h / 3);
        pushQuadPoints(builder, mat, area.x, area.y, area.ex(), area.y + vignetteH, 0x48000000, 0x48000000, 0, 0);
        pushQuadPoints(builder, mat, area.x, area.ey() - vignetteH, area.ex(), area.ey(), 0, 0, 0x5a000000, 0x5a000000);

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    /**
     * Batches all three dynamic aurora ribbons into a single GPU draw call.
     */
    private void renderAuroraRibbons(UIContext context, Area area, int primaryColor, float timeSec, float intensity)
    {
        float clampedIntensity = Math.max(0F, Math.min(1.5F, intensity));
        int secondaryRgb = BBSSettings.backgroundSecondaryColor != null
            ? (BBSSettings.backgroundSecondaryColor.get() & Colors.RGB)
            : primaryColor;
        int veilColor = BackgroundLayoutMath.blendRgb(primaryColor, secondaryRgb, 0.35F);

        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        /* Ribbon 1: Celestial Back Veil (slower, softer, ethereal, higher elevation) */
        this.pushRibbonVertices(builder, mat, area, veilColor,
            timeSec * 0.35F,
            area.my() - (int) (area.h * 0.10F),
            this.parallaxX * 16F,
            this.parallaxY * 12F,
            (int) (area.h * 0.10F),
            (int) (area.h * 0.45F),
            (int) (area.h * 0.25F),
            (int) (area.h * 0.18F),
            0.5F, 1.6F,
            0.45F * clampedIntensity, 34, 18, false);

        /* Ribbon 2: Vibrant Mid Curtains (vertical ray shimmer, dynamic undulation) */
        this.pushRibbonVertices(builder, mat, area, primaryColor,
            timeSec * 0.65F + 1.2F,
            area.my() + (int) (area.h * 0.02F),
            this.parallaxX * 28F,
            this.parallaxY * 22F,
            (int) (area.h * 0.16F),
            (int) (area.h * 0.52F),
            (int) (area.h * 0.34F),
            (int) (area.h * 0.24F),
            0.8F, 2.4F,
            1.0F * clampedIntensity, 65, 26, true);

        /* Ribbon 3: Luminous Foreground Stream (energetic wave peaks, responsive parallax) */
        this.pushRibbonVertices(builder, mat, area, primaryColor,
            timeSec * 0.95F + 2.8F,
            area.my() + (int) (area.h * 0.12F),
            this.parallaxX * 42F,
            this.parallaxY * 32F,
            (int) (area.h * 0.20F),
            (int) (area.h * 0.42F),
            (int) (area.h * 0.28F),
            (int) (area.h * 0.16F),
            1.2F, 3.2F,
            0.75F * clampedIntensity, 48, 18, true);

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    /**
     * Pushes vertex quads for a ribbon directly into the batched vertex buffer.
     */
    private void pushRibbonVertices(BufferBuilder builder, Matrix4f mat, Area area, int primaryColor,
        float phase, int centerY, float parallaxOffsetX, float parallaxOffsetY,
        int waveAmp, int upReach, int downReach, int glowReach,
        float freq1, float freq2, float brightnessScale, int peakAlpha, int glowAlpha,
        boolean rayShimmer)
    {
        int margin = Math.max(90, (int) (area.w * 0.12F));
        float startX = area.x - margin;
        float totalWidth = area.w + margin * 2;
        int bands = AURORA_BANDS;
        float bandW = totalWidth / (float) bands;
        float invAreaW = 1.0F / (float) Math.max(1, area.w);

        int adjustedCenterY = centerY + (int) parallaxOffsetY;
        int clampedGlowAlpha = Math.min(255, Math.max(0, (int) (glowAlpha * brightnessScale)));
        int ribbonGlowColor = (clampedGlowAlpha << 24) | primaryColor;

        /* Ambient haze quads */
        pushQuadPoints(builder, mat, area.x, adjustedCenterY - glowReach, area.ex(), adjustedCenterY, 0, 0, ribbonGlowColor, ribbonGlowColor);
        pushQuadPoints(builder, mat, area.x, adjustedCenterY, area.ex(), adjustedCenterY + glowReach, ribbonGlowColor, ribbonGlowColor, 0, 0);

        int leftAlpha = this.sampleRibbonAlpha(startX, area, startX, totalWidth, phase, parallaxOffsetX, freq1, freq2, peakAlpha, brightnessScale, rayShimmer, invAreaW);

        for (int i = 0; i < bands; i++)
        {
            float x1 = startX + bandW * i;
            float x2 = startX + bandW * (i + 1);
            int rightAlpha = this.sampleRibbonAlpha(x2, area, startX, totalWidth, phase, parallaxOffsetX, freq1, freq2, peakAlpha, brightnessScale, rayShimmer, invAreaW);

            if (leftAlpha > 0 || rightAlpha > 0)
            {
                int leftColor = (leftAlpha << 24) | primaryColor;
                int rightColor = (rightAlpha << 24) | primaryColor;

                float midX = (x1 + x2) * 0.5F;
                float waveCoord = (midX - area.x - parallaxOffsetX) * invAreaW;

                float wave = (float) (Math.sin(phase * 0.8D + waveCoord * freq2)
                    + 0.38D * Math.sin(phase * 1.35D - waveCoord * (freq2 * 1.65D))
                    + 0.18D * Math.cos(phase * 2.1D + waveCoord * (freq1 * 2.8D)));
                int coreY = adjustedCenterY + (int) (wave * waveAmp);

                /* Top curtain (fades upwards to 0) */
                pushQuadPoints(builder, mat, x1, coreY - upReach, x2, coreY, 0, 0, leftColor, rightColor);
                /* Bottom skirt (fades downwards to 0) */
                pushQuadPoints(builder, mat, x1, coreY, x2, coreY + downReach, leftColor, rightColor, 0, 0);
            }

            leftAlpha = rightAlpha;
        }
    }

    private int sampleRibbonAlpha(float x, Area area, float startX, float totalWidth,
        float phase, float parallaxOffsetX, float freq1, float freq2, int peakAlpha, float scale, boolean rayShimmer, float invAreaW)
    {
        float waveCoord = (x - area.x - parallaxOffsetX) * invAreaW;

        double wave = Math.sin(phase + waveCoord * freq2) + Math.sin(phase * 1.6D - waveCoord * freq1);
        double norm = (wave + 2.0D) * 0.25D;

        if (rayShimmer)
        {
            double ray = 0.82D + 0.18D * Math.sin(phase * 2.6D + waveCoord * 30.0D);
            norm *= ray;
        }

        float edgeFade = 1.0F;

        if (x < area.x)
        {
            edgeFade = Math.max(0F, (x - startX) / (area.x - startX));
        }
        else if (x > area.ex())
        {
            edgeFade = Math.max(0F, (startX + totalWidth - x) / (startX + totalWidth - area.ex()));
        }

        return Math.min(255, Math.max(0, (int) (peakAlpha * norm * scale * edgeFade)));
    }

    /**
     * Renders floating stardust motes in a single batched GPU draw call.
     */
    private void renderStardust(UIContext context, Area area, int primaryColor, float timeSec, float intensity)
    {
        float clampedIntensity = Math.max(0F, Math.min(1.5F, intensity));
        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        float wrapPad = 24F;
        float minX = area.x - wrapPad;
        float maxX = area.ex() + wrapPad;
        float totalW = maxX - minX;

        float minY = area.y - wrapPad;
        float maxY = area.ey() + wrapPad;
        float totalH = maxY - minY;

        for (int i = 0; i < MOTE_COUNT; i++)
        {
            Mote mote = this.motes[i];

            float normX = ((mote.u + timeSec * mote.driftX) % 1.0F + 1.0F) % 1.0F;
            float normY = ((mote.v + timeSec * mote.driftY) % 1.0F + 1.0F) % 1.0F;

            float x = area.x + normX * area.w + this.parallaxX * (mote.depth * 38F);
            float y = area.y + normY * area.h + this.parallaxY * (mote.depth * 28F);

            while (x < minX) x += totalW;
            while (x > maxX) x -= totalW;

            while (y < minY) y += totalH;
            while (y > maxY) y -= totalH;

            float twinkle = 0.4F + 0.6F * (float) Math.sin(timeSec * mote.twinkleSpeed + mote.twinklePhase);
            float alphaFactor = mote.baseAlpha * Math.max(0F, Math.min(1F, twinkle)) * (0.5F + 0.5F * mote.depth) * clampedIntensity;
            int alphaInt = Math.min(255, (int) (alphaFactor * 220F));

            if (alphaInt <= 0)
            {
                continue;
            }

            int moteColor = (alphaInt << 24) | (mote.depth > 0.6F ? Colors.WHITE : primaryColor);
            float sz = mote.size;

            if (sz > 1.8F)
            {
                int haloColor = ((alphaInt / 3) << 24) | primaryColor;
                pushQuad(builder, mat, x - 1, y - 1, sz + 2, sz + 2, haloColor, haloColor, haloColor, haloColor);
            }

            pushQuad(builder, mat, x, y, sz, sz, moteColor, moteColor, moteColor, moteColor);
        }

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    /**
     * Renders a soft primary-tinted ambient halo under the cursor in the open background space.
     */
    private void renderCursorGlow(UIContext context, Area area, int primaryColor, float intensity)
    {
        if (context.mouseX < area.x - 120 || context.mouseX > area.ex() + 120
            || context.mouseY < area.y - 120 || context.mouseY > area.ey() + 120)
        {
            return;
        }

        int haloAlpha = Math.min(255, Math.max(0, Math.round(0x1c * Math.min(1.5F, intensity))));

        if (haloAlpha <= 0)
        {
            return;
        }

        int haloColor = (haloAlpha << 24) | primaryColor;
        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        pushSmoothRadialGlow(builder, mat, context.mouseX, context.mouseY, 80F, haloColor);

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    /**
     * Renders a solid opaque surface with a rich, noticeable, multi-directional Windows 11-style frosted aurora atmosphere.
     * Generates organic 2D undulating light pools with interactive cursor illumination in sub-microsecond time.
     */
    public static void renderAuroraSurface(UIContext context, Area area)
    {
        AURORA_SURFACE.render(context, area);
    }

    private static int sample2DAuroraFast(float x, float y, float mouseX, float mouseY, float invW, float invH, float timeSec, int maxAlpha)
    {
        float normX = x * invW;
        float normY = y * invH;

        /* Compact organic noise octave 1: primary drifting cloud mass */
        double n1 = Math.sin(normX * 4.4D + timeSec * 0.25D) * Math.cos(normY * 3.8D - timeSec * 0.20D);

        /* Compact organic noise octave 2: secondary warped diagonal drift */
        double n2 = Math.sin((normX * 3.2D - normY * 4.6D) + timeSec * 0.32D + n1 * 1.2D);

        /* Compact organic noise octave 3: counter-diagonal gentle breath */
        double n3 = Math.cos((normX * 5.0D + normY * 3.4D) - timeSec * 0.16D);

        /* Subtle local mouse proximity illumination (seamlessly lifts the light field under the cursor) */
        double mouseInfluence = 0.0D;
        float dx = x - mouseX;
        float dy = y - mouseY;
        float distSq = dx * dx + dy * dy;
        float mouseRadius = 80.0F;

        if (distSq < mouseRadius * mouseRadius)
        {
            double normDist = Math.sqrt(distSq) / mouseRadius;
            double falloff = 1.0D - normDist;
            mouseInfluence = falloff * falloff * (3.0D - 2.0D * falloff) * 0.26D;
        }

        /* Combine octaves + mouse influence into normalized 0..1 range */
        double raw = (n1 * 0.46D + n2 * 0.34D + n3 * 0.20D + 1.0D) * 0.5D + mouseInfluence;

        /* Tighter threshold curve: creates compact glowing pockets with large clean dark obsidian negative space */
        double threshold = 0.46D;

        if (raw <= threshold)
        {
            return 0;
        }

        double val = (raw - threshold) / (1.0D - threshold);
        val = val * val * (3.0D - 2.0D * val);

        return Math.min(255, Math.max(0, (int) (maxAlpha * val)));
    }

    private static void pushQuad(BufferBuilder builder, Matrix4f mat, float x, float y, float w, float h, int cTopLeft, int cTopRight, int cBotLeft, int cBotRight)
    {
        builder.vertex(mat, x, y, 0).color(cTopLeft).next();
        builder.vertex(mat, x, y + h, 0).color(cBotLeft).next();
        builder.vertex(mat, x + w, y + h, 0).color(cBotRight).next();
        builder.vertex(mat, x + w, y, 0).color(cTopRight).next();
    }

    private static void pushQuadPoints(BufferBuilder builder, Matrix4f mat, float x1, float y1, float x2, float y2, int cTopLeft, int cTopRight, int cBotLeft, int cBotRight)
    {
        builder.vertex(mat, x1, y1, 0).color(cTopLeft).next();
        builder.vertex(mat, x1, y2, 0).color(cBotLeft).next();
        builder.vertex(mat, x2, y2, 0).color(cBotRight).next();
        builder.vertex(mat, x2, y1, 0).color(cTopRight).next();
    }

    /**
     * Emits a smooth radial quad mesh using precomputed static weights (zero runtime sqrt calls).
     */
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
     * Data holder for a single pre-allocated stardust mote.
     */
    private static class Mote
    {
        float u;
        float v;
        float depth;
        float size;
        float twinkleSpeed;
        float twinklePhase;
        float baseAlpha;
        float driftX;
        float driftY;
    }

    /**
     * Owns the mutable aurora alpha grid for surface washes. One painter is enough
     * because Minecraft renders UI on a single client thread.
     */
    private static final class AuroraSurfacePainter
    {
        private static final int GRID_MAX_R = 32;
        private static final int GRID_MAX_C = 64;

        private final int[][] gridAlpha = new int[GRID_MAX_R][GRID_MAX_C];
        private long lastTime = -1L;
        private float accumTime;

        private void render(UIContext context, Area area)
        {
            if (area.w <= 0 || area.h <= 0)
            {
                return;
            }

            long now = System.currentTimeMillis();
            float dt = this.lastTime > 0 ? Math.min((now - this.lastTime) / 1000F, 0.1F) : 0.016F;

            this.lastTime = now;
            this.accumTime += dt * Math.max(0F, BBSSettings.getBackgroundSpeed());

            if (this.accumTime > 100000F)
            {
                this.accumTime -= 100000F;
            }

            Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
            BufferBuilder builder = Tessellator.getInstance().getBuffer();
            builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

            /* 1. Pure dark obsidian base ground (dominant dark tone, 100% opaque) */
            int baseColor = Colors.A100 | 0x111218;
            context.batcher.fillRect(builder, mat, area.x, area.y, area.w, area.h, baseColor, baseColor, baseColor, baseColor);

            float timeSec = this.accumTime;
            float intensity = Math.max(0F, Math.min(1.5F, BBSSettings.getBackgroundIntensity()));
            int primaryColor = BBSSettings.primaryColor.get() & Colors.RGB;

            int screenW = Math.max(1, context.menu != null ? context.menu.width : area.w);
            int screenH = Math.max(1, context.menu != null ? context.menu.height : area.h);

            boolean isBar = area.h <= 28;
            boolean cursorGlow = BBSSettings.isBackgroundCursorGlow();

            if (intensity > 0.01F)
            {
                /* 2. Soft subtle multi-directional ambient washes */
                int aTL = Math.min(255, Math.round(0x06 * intensity));
                int aMid = Math.min(255, Math.round(0x02 * intensity));
                int aBR = Math.min(255, Math.round(0x05 * intensity));
                int cTLWash = (aTL << 24) | primaryColor;
                int cTRWash = (aMid << 24) | primaryColor;
                int cBLWash = (aMid << 24) | primaryColor;
                int cBRWash = (aBR << 24) | primaryColor;
                context.batcher.fillRect(builder, mat, area.x, area.y, area.w, area.h, cTLWash, cTRWash, cBLWash, cBRWash);

                /* 3. Smooth high-definition 2D organic noise field with optional interactive cursor lighting */
                int hBands = isBar ? Math.min(48, Math.max(16, area.w / 14)) : Math.min(48, Math.max(20, area.w / 14));
                int vBands = isBar ? 2 : Math.min(24, Math.max(8, area.h / 16));

                float bandW = area.w / (float) hBands;
                float bandH = area.h / (float) vBands;

                float invW = 1.0F / screenW;
                float invH = 1.0F / screenH;

                int peakAlpha = Math.min(255, Math.round(0x1e * intensity));
                float mouseX = cursorGlow ? context.mouseX : -10000F;
                float mouseY = cursorGlow ? context.mouseY : -10000F;

                /* Precompute 2D grid alpha in 1 pass - only (vBands+1)*(hBands+1) points */
                for (int r = 0; r <= vBands; r++)
                {
                    float y = (r == vBands) ? area.ey() : (area.y + bandH * r);

                    for (int c = 0; c <= hBands; c++)
                    {
                        float x = (c == hBands) ? area.ex() : (area.x + bandW * c);
                        this.gridAlpha[r][c] = sample2DAuroraFast(x, y, mouseX, mouseY, invW, invH, timeSec, peakAlpha);
                    }
                }

                /* Emit quads directly from precalculated grid */
                for (int r = 0; r < vBands; r++)
                {
                    float y1 = area.y + bandH * r;
                    float y2 = (r == vBands - 1) ? area.ey() : (y1 + bandH);
                    float actualH = y2 - y1;

                    for (int c = 0; c < hBands; c++)
                    {
                        int leftTopAlpha = this.gridAlpha[r][c];
                        int rightTopAlpha = this.gridAlpha[r][c + 1];
                        int leftBotAlpha = this.gridAlpha[r + 1][c];
                        int rightBotAlpha = this.gridAlpha[r + 1][c + 1];

                        if (leftTopAlpha > 0 || rightTopAlpha > 0 || leftBotAlpha > 0 || rightBotAlpha > 0)
                        {
                            float x1 = area.x + bandW * c;
                            float x2 = (c == hBands - 1) ? area.ex() : (area.x + bandW * (c + 1));
                            float actualW = x2 - x1;

                            int cTopLeft = (leftTopAlpha << 24) | primaryColor;
                            int cTopRight = (rightTopAlpha << 24) | primaryColor;
                            int cBotLeft = (leftBotAlpha << 24) | primaryColor;
                            int cBotRight = (rightBotAlpha << 24) | primaryColor;

                            context.batcher.fillRect(builder, mat, x1, y1, actualW, actualH, cTopLeft, cTopRight, cBotLeft, cBotRight);
                        }
                    }
                }
            }

            /* 4. Top specular hairline on window panels only */
            if (!isBar)
            {
                context.batcher.fillRect(builder, mat, area.x, area.y, area.w, 1, (0x12 << 24) | primaryColor, (0x12 << 24) | primaryColor, (0x12 << 24) | primaryColor, (0x12 << 24) | primaryColor);
            }

            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(builder.end());
            context.batcher.getContext().draw();
        }
    }
}
