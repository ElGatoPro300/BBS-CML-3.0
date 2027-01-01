package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.platform.ShownItems;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.item.ItemStack;

/** A resource-pack sprite or a block/item preview, without spawning UI particles. */
public final class VanillaParticleIcon
{
    private final Link texture;
    private final ItemStack stack;

    public VanillaParticleIcon(ParticleSettings settings)
    {
        this.texture = VanillaParticleEffects.texture(settings.particle);
        ParticleOptions effect = VanillaParticleEffects.resolve(settings);

        this.stack = effect instanceof ItemParticleOption item ? ShownItems.of(item)
            : effect instanceof BlockParticleOption block ? new ItemStack(block.getState().getBlock()) : ItemStack.EMPTY;
    }

    public void draw(UIContext context, int x, int y, int width, int height, int color)
    {
        if (!this.stack.isEmpty())
        {
            context.batcher.getContext().item(this.stack, x + (width - 16) / 2, y + (height - 16) / 2);

            return;
        }

        if (this.texture == null)
        {
            context.batcher.icon(Icons.PARTICLE, color, x + (width - 16) / 2, y + (height - 16) / 2);

            return;
        }

        Texture texture = context.render.getTextures().getTexture(this.texture);

        if (texture.width <= 0 || texture.height <= 0)
        {
            return;
        }

        float scale = Math.min(width / (float) texture.width, height / (float) texture.height);
        float w = texture.width * scale;
        float h = texture.height * scale;

        context.batcher.fullTexturedBox(texture, color, x + (width - w) / 2F, y + (height - h) / 2F, w, h);
    }
}
