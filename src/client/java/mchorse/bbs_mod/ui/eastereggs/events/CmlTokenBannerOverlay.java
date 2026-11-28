package mchorse.bbs_mod.ui.eastereggs.events;

import mchorse.bbs_mod.eastereggs.events.CmlTokenEventState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.eastereggs.IEasterEggOverlay;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Locale;

/**
 * Client-side cinematic overlay that renders the Minecraft-styled golden CML Token
 * reveal banner on top of the dashboard UI without intercepting user input.
 */
public class CmlTokenBannerOverlay implements IEasterEggOverlay
{
    private static final Link TOKEN_TEXTURE = Link.assets("textures/cml_token.png");

    private static final int GOLD_WHITE = 0xFFFFFCE0;
    private static final int GOLD_BRIGHT = 0xFFFCDF4B;
    private static final int GOLD_MID = 0xFFE9B115;
    private static final int GOLD_DEEP = 0xFFB06208;
    private static final int GOLD_OUTLINE = 0xFF3E1C04;
    private static final int FRAME_DARK = 0xFF1F0E03;
    private static final int PANEL_TOP = 0xF2241A0E;
    private static final int PANEL_BOTTOM = 0xF5140E08;

    private final CmlTokenEventState state = new CmlTokenEventState();

    @Override
    public void trigger()
    {
        this.state.trigger(System.nanoTime());
        this.playRevealSound();
    }

    @Override
    public void stop()
    {
        this.state.stop();
    }

    @Override
    public void render(UIRenderingContext context, int width, int height)
    {
        CmlTokenEventState.Snapshot snapshot = this.state.sample(System.nanoTime());

        if (snapshot == null || width <= 0 || height <= 0)
        {
            return;
        }

        Batcher2D batcher = context.batcher;
        MatrixStack matrices = batcher.getContext().getMatrices();
        float previousOpacity = batcher.getOpacity();

        float cx = Math.round(width * 0.5F);
        float baseY = Math.round(Math.max(54F, height * 0.16F));
        float tokenSize = Math.round(56F * snapshot.tokenScale());
        float tokenHalf = tokenSize * 0.5F;
        float bobPx = (float) Math.sin(snapshot.elapsed() * 4.5F) * (1.5F - snapshot.settleT() * 0.6F);
        float tokenY = Math.round(baseY + snapshot.tokenYOffsetFactor() * height + snapshot.bannerLiftPx() + bobPx);
        float bannerY = Math.round(tokenY + tokenHalf + 6F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        this.drawScreenAtmosphere(batcher, width, height, snapshot);
        this.drawSunburstRays(matrices, cx, tokenY, snapshot);
        this.drawPixelBurst(batcher, cx, tokenY, snapshot);
        this.drawGiantBackdropText(batcher, matrices, cx, tokenY, width, snapshot);
        this.drawBanner(batcher, matrices, cx, bannerY, width, snapshot);
        this.drawToken(context, batcher, cx, tokenY, tokenSize, snapshot);
        this.drawPixelSparks(batcher, cx, tokenY, snapshot);

        RenderSystem.enableCull();
        batcher.setOpacity(previousOpacity);
    }

    private void playRevealSound()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getSoundManager() == null)
        {
            return;
        }

        mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.05F, 0.78F));
        mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.25F, 0.45F));
    }

    private void drawScreenAtmosphere(Batcher2D batcher, int width, int height, CmlTokenEventState.Snapshot snapshot)
    {
        float vignetteAlpha = snapshot.giantAlpha() * 0.44F;

        if (vignetteAlpha > 0.01F)
        {
            batcher.gradientVBox(0, 0, width, height * 0.46F, Colors.setA(0xFF0A0602, vignetteAlpha), 0);
        }

        if (snapshot.flashAlpha() > 0.005F)
        {
            int topColor = Colors.setA(GOLD_WHITE, snapshot.flashAlpha() * 0.80F);
            int midColor = Colors.setA(GOLD_MID, snapshot.flashAlpha() * 0.25F);

            batcher.gradientVBox(0, 0, width, height * 0.5F, topColor, midColor);
            batcher.gradientVBox(0, height * 0.5F, width, height, midColor, 0);
        }
    }

    private void drawSunburstRays(MatrixStack matrices, float cx, float cy, CmlTokenEventState.Snapshot snapshot)
    {
        if (snapshot.raysAlpha() <= 0.01F)
        {
            return;
        }

        int rayCount = 12;
        float baseLength = (112F - snapshot.settleT() * 42F) * Math.max(0.7F, snapshot.tokenScale());

        matrices.push();
        matrices.translate(cx, cy, 0F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(snapshot.raysAngleDeg()));

        Matrix4f mat = matrices.peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        for (int i = 0; i < rayCount; i++)
        {
            double midAngle = (Math.PI * 2D * i) / rayCount;
            double spread = (i % 2 == 0) ? 0.14D : 0.07D;
            float len = (i % 2 == 0) ? baseLength : baseLength * 0.72F;
            int centerColor = Colors.setA((i % 2 == 0) ? GOLD_BRIGHT : GOLD_MID, snapshot.raysAlpha() * 0.48F);
            int outerColor = Colors.setA(GOLD_DEEP, 0F);

            float x1 = (float) Math.cos(midAngle - spread) * len;
            float y1 = (float) Math.sin(midAngle - spread) * len;
            float x2 = (float) Math.cos(midAngle + spread) * len;
            float y2 = (float) Math.sin(midAngle + spread) * len;

            builder.vertex(mat, 0F, 0F, 0F).color(centerColor).next();
            builder.vertex(mat, x1, y1, 0F).color(outerColor).next();
            builder.vertex(mat, x2, y2, 0F).color(outerColor).next();
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());

        matrices.pop();
    }

    private void drawPixelBurst(Batcher2D batcher, float cx, float cy, CmlTokenEventState.Snapshot snapshot)
    {
        if (snapshot.diamondAlpha() > 0.01F)
        {
            float half = Math.round(30F * snapshot.diamondScale());
            int outer = Colors.setA(GOLD_WHITE, snapshot.diamondAlpha() * 0.90F);
            int inner = Colors.setA(GOLD_MID, snapshot.diamondAlpha() * 0.22F);

            batcher.box(cx - half, cy - half, cx + half, cy + half, inner);
            batcher.outline(cx - half, cy - half, cx + half, cy + half, outer, 3);
        }

        if (snapshot.shockwaveAlpha() > 0.01F)
        {
            float half = Math.round(38F * snapshot.shockwaveScale());
            int ringColor = Colors.setA(GOLD_BRIGHT, snapshot.shockwaveAlpha() * 0.75F);

            batcher.outline(cx - half, cy - half, cx + half, cy + half, ringColor, 2);
        }
    }

    private void drawGiantBackdropText(Batcher2D batcher, MatrixStack matrices, float cx, float cy, int screenWidth, CmlTokenEventState.Snapshot snapshot)
    {
        if (snapshot.giantAlpha() <= 0.01F)
        {
            return;
        }

        String text = UIKeys.CML_TOKEN_TITLE.get().toUpperCase(Locale.ROOT).trim();
        FontRenderer font = batcher.getFont();
        int rawTextW = Math.max(1, font.getWidth(text));
        int textHeight = font.getHeight();

        float baseScale = Math.max(2.6F, Math.min(4.8F, (screenWidth * 0.56F) / rawTextW));
        float scale = baseScale * snapshot.giantScale();
        float scaledW = rawTextW * scale;

        /* Horizontal stage behind the token: text enters from left and fades out to right */
        float stageHalf = Math.max(scaledW * 0.65F, Math.min(screenWidth * 0.44F, 290F));
        float leftEdge = cx - stageHalf;
        float rightEdge = cx + stageHalf;
        float fadeWidth = Math.max(48F, stageHalf * 0.42F);

        float startX = leftEdge - scaledW * 0.35F;
        float endX = rightEdge - scaledW * 0.65F;
        float slideX = startX + (endX - startX) * snapshot.giantSlideT();
        float drawY = Math.round(cy - (textHeight * scale) * 0.5F);

        float cursorX = slideX;

        for (int i = 0; i < text.length(); i++)
        {
            String ch = String.valueOf(text.charAt(i));
            float charW = font.getWidth(ch) * scale;
            float charCenterX = cursorX + charW * 0.5F;

            if (text.charAt(i) != ' ')
            {
                float leftFade = this.clamp01((charCenterX - leftEdge) / fadeWidth);
                float rightFade = this.clamp01((rightEdge - charCenterX) / fadeWidth);
                float charAlpha = snapshot.giantAlpha() * Math.min(leftFade, rightFade);

                if (charAlpha > 0.02F)
                {
                    this.drawOutlinedGiantWord(batcher, matrices, ch, cursorX, drawY, scale, charAlpha);
                }
            }

            cursorX += charW;
        }
    }

    private float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }

    private void drawOutlinedGiantWord(Batcher2D batcher, MatrixStack matrices, String word, float x, float y, float scale, float alpha)
    {
        int shadowColor = Colors.setA(0xFF1A0900, alpha * 0.90F);
        int outlineColor = Colors.setA(GOLD_OUTLINE, alpha * 0.95F);
        int mainColor = Colors.setA(GOLD_BRIGHT, alpha);

        matrices.push();
        matrices.translate(x, y, 0F);
        matrices.scale(scale, scale, 1F);

        batcher.text(word, 1.5F, 2.0F, shadowColor, false);
        batcher.text(word, -1F, 0F, outlineColor, false);
        batcher.text(word, 1F, 0F, outlineColor, false);
        batcher.text(word, 0F, -1F, outlineColor, false);
        batcher.text(word, 0F, 1F, outlineColor, false);
        batcher.text(word, 0F, 0F, mainColor, false);

        matrices.pop();
    }

    private void drawBanner(Batcher2D batcher, MatrixStack matrices, float cx, float bannerY, int screenWidth, CmlTokenEventState.Snapshot snapshot)
    {
        if (snapshot.bannerAlpha() <= 0.01F)
        {
            return;
        }

        FontRenderer font = batcher.getFont();
        String subtitle = UIKeys.CML_TOKEN_FOUND.get().toUpperCase(Locale.ROOT);
        String title = UIKeys.CML_TOKEN_TITLE.get().toUpperCase(Locale.ROOT);

        float titleScale = 1.5F;
        int subW = font.getWidth(subtitle);
        int titleW = Math.round(font.getWidth(title) * titleScale);
        float bannerW = Math.round(Math.min(screenWidth - 68F, Math.max(204F, Math.max(subW, titleW) + 72F)));
        float halfW = Math.round(bannerW * 0.5F);
        float bannerH = 42F;
        float alpha = snapshot.bannerAlpha();

        matrices.push();
        matrices.translate(cx, bannerY, 0F);
        matrices.scale(snapshot.bannerScaleX(), 1F, 1F);

        batcher.dropShadow((int) -halfW, 0, (int) halfW, (int) bannerH, 12, Colors.setA(GOLD_DEEP, alpha * 0.38F), 0);
        this.drawMinecraftBannerFrame(batcher, halfW, bannerH, alpha);

        float sheenX = -halfW + (bannerW + 40F) * snapshot.sheenProgress() - 20F;

        if (sheenX > -halfW - 18F && sheenX < halfW + 18F)
        {
            float sx1 = Math.max(-halfW + 6F, Math.round(sheenX - 12F));
            float sx2 = Math.min(halfW - 6F, Math.round(sheenX + 12F));

            if (sx2 > sx1)
            {
                batcher.box(sx1, 5F, sx2, bannerH - 5F, Colors.setA(GOLD_WHITE, alpha * 0.14F));
            }
        }

        this.drawPixelWing(batcher, -halfW, bannerH * 0.5F, -1F, alpha);
        this.drawPixelWing(batcher, halfW, bannerH * 0.5F, 1F, alpha);

        batcher.textShadow(subtitle, Math.round(-subW * 0.5F), 8F, Colors.setA(GOLD_WHITE, alpha));

        matrices.push();
        matrices.translate(0F, 20F, 0F);
        matrices.scale(titleScale, titleScale, 1F);
        float rawTitleX = Math.round(-font.getWidth(title) * 0.5F);
        batcher.text(title, rawTitleX + 1F, 1F, Colors.setA(GOLD_OUTLINE, alpha), false);
        batcher.text(title, rawTitleX, 0F, Colors.setA(GOLD_BRIGHT, alpha), false);
        matrices.pop();

        matrices.pop();
    }

    private void drawMinecraftBannerFrame(Batcher2D batcher, float halfW, float h, float alpha)
    {
        float p = 2F;
        int darkOutline = Colors.setA(FRAME_DARK, alpha);
        int goldHi = Colors.setA(GOLD_WHITE, alpha);
        int goldLight = Colors.setA(GOLD_BRIGHT, alpha);
        int goldMid = Colors.setA(GOLD_MID, alpha);
        int goldShade = Colors.setA(GOLD_DEEP, alpha);
        int innerRecess = Colors.setA(GOLD_OUTLINE, alpha);

        batcher.box(-halfW + p, 0F, halfW - p, h, darkOutline);
        batcher.box(-halfW, p, halfW, h - p, darkOutline);

        batcher.box(-halfW + p, p, halfW - p, h - p, goldMid);
        batcher.box(-halfW + p, p, halfW - p * 2F, p * 2F, goldHi);
        batcher.box(-halfW + p, p, -halfW + p * 2F, h - p * 2F, goldLight);
        batcher.box(-halfW + p * 2F, h - p * 2F, halfW - p, h - p, goldShade);
        batcher.box(halfW - p * 2F, p * 2F, halfW - p, h - p, goldShade);

        batcher.box(-halfW + p * 2F, p * 2F, halfW - p * 2F, h - p * 2F, innerRecess);
        batcher.gradientVBox(-halfW + p * 2.5F, p * 2.5F, halfW - p * 2.5F, h - p * 2.5F, Colors.setA(PANEL_TOP, alpha), Colors.setA(PANEL_BOTTOM, alpha));

        float inset = p * 3.5F;
        float r = 2F;
        batcher.box(-halfW + inset, inset, -halfW + inset + r, inset + r, goldLight);
        batcher.box(halfW - inset - r, inset, halfW - inset, inset + r, goldLight);
        batcher.box(-halfW + inset, h - inset - r, -halfW + inset + r, h - inset, goldShade);
        batcher.box(halfW - inset - r, h - inset - r, halfW - inset, h - inset, goldShade);
    }

    private void drawPixelWing(Batcher2D batcher, float edgeX, float midY, float dir, float alpha)
    {
        float s = 3F;
        int outline = Colors.setA(FRAME_DARK, alpha);
        int bright = Colors.setA(GOLD_WHITE, alpha);
        int mid = Colors.setA(GOLD_BRIGHT, alpha);
        int deep = Colors.setA(GOLD_DEEP, alpha);

        float[][] steps = {
            { 0F, -2F, 2F, 3F },
            { 2F, -4F, 2F, 3F },
            { 4F, -6F, 2F, 2F },
            { 1F, 2F, 2F, 2F }
        };

        for (float[] step : steps)
        {
            float bx = edgeX + dir * (step[0] * s);
            float bw = dir * (step[2] * s);
            float x1 = Math.min(bx, bx + bw);
            float x2 = Math.max(bx, bx + bw);
            float y1 = midY + step[1] * s;
            float y2 = y1 + step[3] * s;

            batcher.box(x1 - 1.5F, y1 - 1.5F, x2 + 1.5F, y2 + 1.5F, outline);
            batcher.box(x1, y1, x2, y2, step[1] < 0F ? mid : deep);
            batcher.box(x1, y1, x2, y1 + 2F, bright);
        }
    }

    private void drawToken(UIRenderingContext context, Batcher2D batcher, float cx, float cy, float size, CmlTokenEventState.Snapshot snapshot)
    {
        if (snapshot.tokenAlpha() <= 0.01F)
        {
            return;
        }

        Texture texture = context.getTextures().getTexture(TOKEN_TEXTURE);
        float half = Math.round(size * 0.5F);
        int glowRadius = Math.max(8, Math.round(half * 1.15F));

        batcher.dropCircleShadow(
            Math.round(cx),
            Math.round(cy),
            glowRadius,
            Math.round(half * 0.65F),
            24,
            Colors.setA(GOLD_BRIGHT, snapshot.tokenAlpha() * 0.55F),
            0
        );

        int tint = Colors.setA(Colors.WHITE, snapshot.tokenAlpha());
        batcher.fullTexturedBox(texture, tint, Math.round(cx - half), Math.round(cy - half), size, size);
    }

    private void drawPixelSparks(Batcher2D batcher, float cx, float cy, CmlTokenEventState.Snapshot snapshot)
    {
        float burst = snapshot.sparkBurstT();

        if (burst <= 0.01F || burst >= 0.99F)
        {
            return;
        }

        float sparkAlpha = (1F - burst) * snapshot.masterAlpha();

        for (int i = 0; i < CmlTokenEventState.SPARK_COUNT; i++)
        {
            float angle = CmlTokenEventState.sparkAngle(i);
            float dist = 26F + burst * 148F * CmlTokenEventState.sparkSpeed(i);
            float sx = Math.round(cx + (float) Math.cos(angle) * dist);
            float sy = Math.round(cy + (float) Math.sin(angle) * dist * 0.65F);
            float size = Math.max(2F, Math.round(CmlTokenEventState.sparkSize(i) * (1F - burst * 0.4F)));
            int color = Colors.setA((i % 3 == 0) ? GOLD_WHITE : (i % 3 == 1 ? GOLD_BRIGHT : GOLD_MID), sparkAlpha);

            if (i % 4 == 0)
            {
                batcher.box(sx - size, sy - 1F, sx + size, sy + 1F, color);
                batcher.box(sx - 1F, sy - size, sx + 1F, sy + size, color);
            }
            else
            {
                batcher.box(sx - size * 0.5F, sy - size * 0.5F, sx + size * 0.5F, sy + size * 0.5F, color);
            }
        }
    }
}
