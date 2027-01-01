package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.rendering.armor.SoftArmorLayers;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.ModelBakery;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import java.util.SequencedMap;

/** The buffers of the layers the forms are drawn with, apart from the ones of the game. */
public class LayerBuffers extends MultiBufferSource.BufferSource
{
    public LayerBuffers()
    {
        super(new ByteBufferBuilder(1536), createLayers());
    }

    private static SequencedMap<RenderType, ByteBufferBuilder> createLayers()
    {
        SequencedMap<RenderType, ByteBufferBuilder> layers = new Object2ObjectLinkedOpenHashMap<>();

        add(layers, Sheets.solidBlockSheet());
        add(layers, Sheets.cutoutBlockSheet());
        add(layers, Sheets.bannerSheet());
        add(layers, Sheets.translucentCullBlockSheet());
        add(layers, Sheets.shieldSheet());
        add(layers, Sheets.bedSheet());
        add(layers, Sheets.shulkerBoxSheet());
        add(layers, Sheets.signSheet());
        add(layers, Sheets.hangingSignSheet());
        add(layers, Sheets.chestSheet());
        add(layers, RenderType.armorEntityGlint());
        add(layers, SoftArmorLayers.irisGlint());
        add(layers, RenderType.glint());
        add(layers, RenderType.glintTranslucent());
        add(layers, RenderType.entityGlint());
        add(layers, RenderType.entityGlintDirect());
        add(layers, RenderType.waterMask());

        for (RenderType layer : ModelBakery.DESTROY_TYPES)
        {
            add(layers, layer);
        }

        return layers;
    }

    private static void add(SequencedMap<RenderType, ByteBufferBuilder> layers, RenderType layer)
    {
        layers.put(layer, new ByteBufferBuilder(layer.bufferSize()));
    }
}
