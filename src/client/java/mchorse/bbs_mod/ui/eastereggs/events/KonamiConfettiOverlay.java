package mchorse.bbs_mod.ui.eastereggs.events;

import mchorse.bbs_mod.eastereggs.events.KonamiConfettiState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.eastereggs.IEasterEggOverlay;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;

/**
 * Pixel-art CML cat token & colorful confetti shower triggered by the Konami Code.
 */
public class KonamiConfettiOverlay implements IEasterEggOverlay
{
    private static final Link TOKEN_TEXTURE = Link.assets("textures/cml_token.png");

    private static final int[] CONFETTI_COLORS = {
        0xFFFCDF4B,
        0xFFFF6B6B,
        0xFF55FF55,
        0xFF55CCFF,
        0xFFFF77FF,
        0xFFFFAA33
    };

    private final KonamiConfettiState state = new KonamiConfettiState();

    @Override
    public void trigger()
    {
        this.state.trigger(System.nanoTime());
        this.playSound();
    }

    @Override
    public void stop()
    {
        this.state.stop();
    }

    @Override
    public void render(UIRenderingContext context, int width, int height)
    {
        KonamiConfettiState.Snapshot snapshot = this.state.sample(System.nanoTime());

        if (snapshot == null || width <= 0 || height <= 0)
        {
            return;
        }

        Batcher2D batcher = context.batcher;
        Texture tokenTex = context.getTextures().getTexture(TOKEN_TEXTURE);
        float alpha = snapshot.masterAlpha();

        for (int i = 0; i < KonamiConfettiState.PARTICLE_COUNT; i++)
        {
            float yf = KonamiConfettiState.particleYFactor(i, snapshot.elapsed());

            if (yf < -0.12F || yf > 1.08F)
            {
                continue;
            }

            float xf = KonamiConfettiState.particleXFactor(i, snapshot.elapsed());
            float x = Math.round(xf * width);
            float y = Math.round(yf * height);
            float size = KonamiConfettiState.particleSize(i);

            if (KonamiConfettiState.isCatToken(i))
            {
                batcher.fullTexturedBox(tokenTex, Colors.setA(Colors.WHITE, alpha), x - size * 0.5F, y - size * 0.5F, size, size);
            }
            else
            {
                int color = Colors.setA(CONFETTI_COLORS[KonamiConfettiState.confettiColorIndex(i)], alpha);

                batcher.box(x, y, x + size, y + size, color);
            }
        }
    }

    private void playSound()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.getSoundManager() == null)
        {
            return;
        }

        mc.getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PLAYER_LEVELUP), 1.35F, 0.7F));
    }
}
