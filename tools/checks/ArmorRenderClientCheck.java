import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.render.vanilla.ArmorRenderer;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.MaterialAssetGroup;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;

import java.lang.reflect.Method;

/** Uses the actual actor armor renderer and loaded vanilla trim atlas, without a world. */
public final class ArmorRenderClientCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static int vertices(ModelPart part, ArmorRenderer renderer, ArmorTrim trim, boolean leggings, Method trimMethod) throws Exception
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
        if (trim == null)
        {
            part.render(new PoseStack(), builder, LightTexture.FULL_BRIGHT, 0);
        }
        else
        {
            MultiBufferSource buffers = layer -> builder;
            trimMethod.invoke(renderer, part, EquipmentAssets.DIAMOND, new PoseStack(), buffers,
                LightTexture.FULL_BRIGHT, trim, leggings, false);
        }
        MeshData mesh = builder.build();
        if (mesh == null)
        {
            return 0;
        }
        try (mesh)
        {
            return mesh.drawState().vertexCount();
        }
    }

    private static void check() throws Exception
    {
        ArmorRenderer renderer = ActorEntityRenderer.armorRenderer;
        require(renderer != null, "Actor armor renderer is not initialized");
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        ArmorType[][] parts = {{ArmorType.HELMET}, {ArmorType.CHEST, ArmorType.LEFT_ARM, ArmorType.RIGHT_ARM},
            {ArmorType.LEGGINGS, ArmorType.LEFT_LEG, ArmorType.RIGHT_LEG}, {ArmorType.LEFT_BOOT, ArmorType.RIGHT_BOOT}};
        Method spriteMethod = ArmorRenderer.class.getDeclaredMethod("getTrimSprite", ResourceKey.class, ArmorTrim.class, boolean.class);
        spriteMethod.setAccessible(true);
        Method modelMethod = ArmorRenderer.class.getDeclaredMethod("getModel", EquipmentSlot.class);
        modelMethod.setAccessible(true);
        Method partMethod = ArmorRenderer.class.getDeclaredMethod("getPart", HumanoidModel.class, ArmorType.class);
        partMethod.setAccessible(true);
        Method trimMethod = ArmorRenderer.class.getDeclaredMethod("renderTrim", ModelPart.class, ResourceKey.class,
            PoseStack.class, MultiBufferSource.class, int.class, ArmorTrim.class, boolean.class, boolean.class);
        trimMethod.setAccessible(true);
        int checked = 0;
        for (String pattern : new String[] {"sentry", "spire", "silence"})
        {
            for (MaterialAssetGroup material : new MaterialAssetGroup[] {MaterialAssetGroup.DIAMOND, MaterialAssetGroup.GOLD, MaterialAssetGroup.REDSTONE})
            {
                ArmorTrim trim = new ArmorTrim(Holder.direct(new TrimMaterial(material, Component.empty())),
                    Holder.direct(new TrimPattern(Identifier.withDefaultNamespace(pattern), Component.empty(), false)));
                for (int i = 0; i < slots.length; i++)
                {
                    boolean leggings = slots[i] == EquipmentSlot.LEGS;
                    EquipmentClientInfo.LayerType layer = leggings ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
                    Identifier expected = trim.layerAssetId(layer.trimAssetPrefix(), EquipmentAssets.DIAMOND);
                    TextureAtlasSprite sprite = (TextureAtlasSprite) spriteMethod.invoke(renderer, EquipmentAssets.DIAMOND, trim, leggings);
                    require(sprite.contents().name().equals(expected), "Missing trim sprite: " + expected + " resolved to " + sprite.contents().name());
                    HumanoidModel<?> model = (HumanoidModel<?>) modelMethod.invoke(renderer, slots[i]);
                    for (ArmorType part : parts[i])
                    {
                        ModelPart geometry = (ModelPart) partMethod.invoke(renderer, model, part);
                        require(vertices(geometry, renderer, null, leggings, trimMethod) > 0,
                            "Missing armor geometry: " + slots[i] + "/" + part);
                        require(vertices(geometry, renderer, trim, leggings, trimMethod) > 0,
                            "Trim emitted no geometry: " + slots[i] + "/" + part);
                        checked++;
                    }
                }
            }
        }
        System.out.println("PASS: " + checked + " armor/trim combinations; helmet, chest, leggings and both boots emit geometry; trim sprites resolve in the loaded atlas");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.gui.overlay() != null)
            {
                return;
            }
            this.tested = true;
            try
            {
                check();
                client.stop();
            }
            catch (Throwable error)
            {
                error.printStackTrace();
                System.exit(1);
            }
        }));
    }
}
