import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.render.vanilla.ArmorRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.serialization.Lifecycle;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;

/** Uses the actual actor armor renderer and native palette textures and UV mappings, without a world. */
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

    private static void soft(ModelPart part, BufferBuilder builder, PalettedTextureManager.Handle trim, SoftArmorPolicy.Layer layer) throws Exception
    {
        Class<?> pass = Class.forName("mchorse.bbs_mod.cubic.render.vanilla.SoftArmorPass");
        Class<?> surface = Class.forName("mchorse.bbs_mod.cubic.render.vanilla.SoftArmorPass$Surface");
        Method method = pass.getDeclaredMethod("consumer", SoftArmorPolicy.Layer.class, MultiBufferSource.BufferSource.class,
            surface, PalettedTextureManager.Handle.class, float.class, boolean.class);
        method.setAccessible(true);
        try (ByteBufferBuilder allocator = new ByteBufferBuilder(32))
        {
            MultiBufferSource.BufferSource buffers = new MultiBufferSource.BufferSource(allocator, new LinkedHashMap<>())
            {
                @Override
                public VertexConsumer getBuffer(RenderType renderType)
                {
                    return builder;
                }
            };
            VertexConsumer consumer = (VertexConsumer) method.invoke(null, layer, buffers, null, trim, 0.5F, false);
            part.render(new PoseStack(), consumer, LightTexture.FULL_BRIGHT, 0);
        }
        finally
        {
            RecolorVertexConsumer.clearActiveColor();
        }
    }

    private static void checkUv(MeshData mesh, PalettedTextureManager.Handle trim)
    {
        ByteBuffer data = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
        int stride = DefaultVertexFormat.ENTITY.getVertexSize();
        int uv = DefaultVertexFormat.ENTITY.getElement("UV0").offset();
        float minU = Math.min(trim.getU(0F), trim.getU(1F)) - 0.00001F;
        float maxU = Math.max(trim.getU(0F), trim.getU(1F)) + 0.00001F;
        float minV = Math.min(trim.getV(0F), trim.getV(1F)) - 0.00001F;
        float maxV = Math.max(trim.getV(0F), trim.getV(1F)) + 0.00001F;
        for (int i = 0; i < mesh.drawState().vertexCount(); i++)
        {
            float u = data.getFloat(i * stride + uv);
            float v = data.getFloat(i * stride + uv + 4);
            require(Float.isFinite(u) && u >= minU && u <= maxU && Float.isFinite(v) && v >= minV && v <= maxV,
                "Trim vertices escaped their palette slot");
        }
    }

    private static int vertices(ModelPart part, ArmorRenderer renderer, ArmorTrim trim, boolean leggings, Method trimMethod,
        PalettedTextureManager.Handle texture, SoftArmorPolicy.Layer layer) throws Exception
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
        if (trim == null)
        {
            part.render(new PoseStack(), builder, LightTexture.FULL_BRIGHT, 0);
        }
        else if (layer != null)
        {
            soft(part, builder, texture, layer);
        }
        else
        {
            MultiBufferSource buffers = renderType -> builder;
            trimMethod.invoke(renderer, part, EquipmentAssets.DIAMOND, new PoseStack(), buffers,
                LightTexture.FULL_BRIGHT, trim, leggings, false);
        }
        MeshData mesh = builder.build();
        if (mesh == null) return 0;
        try (mesh)
        {
            if (texture != null) checkUv(mesh, texture);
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
        Method spriteMethod = ArmorRenderer.class.getDeclaredMethod("getTrimTexture", ResourceKey.class, ArmorTrim.class, boolean.class);
        spriteMethod.setAccessible(true);
        Method modelMethod = ArmorRenderer.class.getDeclaredMethod("getModel", EquipmentSlot.class);
        modelMethod.setAccessible(true);
        Method partMethod = ArmorRenderer.class.getDeclaredMethod("getPart", HumanoidModel.class, ArmorType.class);
        partMethod.setAccessible(true);
        Method trimMethod = ArmorRenderer.class.getDeclaredMethod("renderTrim", ModelPart.class, ResourceKey.class,
            PoseStack.class, MultiBufferSource.class, int.class, ArmorTrim.class, boolean.class, boolean.class);
        trimMethod.setAccessible(true);
        Class<?> nativeKey = Class.forName("net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer$TrimTextureKey");
        Constructor<?> keyConstructor = nativeKey.getDeclaredConstructor(ArmorTrim.class, EquipmentClientInfo.LayerType.class, EquipmentClientInfo.class);
        keyConstructor.setAccessible(true);
        Method nativeResolve = nativeKey.getDeclaredMethod("getOrPrepareTexture", PalettedTextureManager.class);
        nativeResolve.setAccessible(true);
        Field assetsField = ArmorRenderer.class.getDeclaredField("equipmentAssets");
        assetsField.setAccessible(true);
        EquipmentAssetManager assets = (EquipmentAssetManager) assetsField.get(renderer);
        PalettedTextureManager palettes = Minecraft.getInstance().getPalettedTextureManager();
        int checked = 0;
        for (String pattern : new String[] {"sentry", "spire", "silence"})
        {
            MappedRegistry<TrimMaterial> materials = new MappedRegistry<>(Registries.TRIM_MATERIAL, Lifecycle.stable());
            for (String material : new String[] {"diamond", "gold", "redstone"})
            {
                Holder<TrimMaterial> holder = Registry.registerForHolder(materials, Identifier.withDefaultNamespace(material),
                    new TrimMaterial(Identifier.withDefaultNamespace("trim/" + material), Component.empty()));
                ArmorTrim trim = new ArmorTrim(holder,
                    Holder.direct(new TrimPattern(Identifier.withDefaultNamespace(pattern), Component.empty(), false)));
                for (int i = 0; i < slots.length; i++)
                {
                    boolean leggings = slots[i] == EquipmentSlot.LEGS;
                    EquipmentClientInfo.LayerType layer = leggings ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
                    PalettedTextureManager.Handle texture = (PalettedTextureManager.Handle) spriteMethod.invoke(renderer, EquipmentAssets.DIAMOND, trim, leggings);
                    Object key = keyConstructor.newInstance(trim, layer, assets.get(EquipmentAssets.DIAMOND));
                    PalettedTextureManager.Handle expected = (PalettedTextureManager.Handle) nativeResolve.invoke(key, palettes);
                    require(!texture.textureLocation().getPath().contains("missingno"), "Missing paletted trim texture");
                    require(texture.textureLocation().equals(expected.textureLocation()) && texture.getU(0F) == expected.getU(0F)
                        && texture.getV(0F) == expected.getV(0F), "Trim differs from vanilla palette or override");
                    require(Math.abs(texture.getU(1F) - texture.getU(0F)) < 1F, "Test did not use a packed palette slot");
                    HumanoidModel<?> model = (HumanoidModel<?>) modelMethod.invoke(renderer, slots[i]);
                    for (ArmorType part : parts[i])
                    {
                        ModelPart geometry = (ModelPart) partMethod.invoke(renderer, model, part);
                        require(vertices(geometry, renderer, null, leggings, trimMethod, null, null) > 0,
                            "Missing armor geometry: " + slots[i] + "/" + part);
                        require(vertices(geometry, renderer, trim, leggings, trimMethod, texture, null) > 0,
                            "Trim emitted no geometry: " + slots[i] + "/" + part);
                        for (SoftArmorPolicy.Layer softLayer : new SoftArmorPolicy.Layer[] {SoftArmorPolicy.Layer.TRIM_INNER, SoftArmorPolicy.Layer.TRIM_OUTER})
                        {
                            require(vertices(geometry, renderer, trim, leggings, trimMethod, texture, softLayer) > 0,
                                "Soft trim emitted no geometry");
                        }
                        checked++;
                    }
                }
            }
        }
        System.out.println("PASS: " + checked + " armor/trim combinations; helmet, chest, leggings and both boots emit geometry; palettes match vanilla and opaque/soft UVs stay inside their texture slots");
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
