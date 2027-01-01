package mchorse.bbs_mod.cubic.model.bobj;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.render.vao.EmoticonArmorVAO;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.model.BobjPoseSnapshot;
import mchorse.bbs_mod.forms.renderers.model.SoftFaceReplay;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.platform.WornTrim;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Model-owned sidecars share only the original armature; equipment and tint are passed explicitly per draw. */
public final class EmoticonArmor
{
    private record Piece(EquipmentSlot slot, BOBJLoader.CompiledData data) {}
    private final List<Piece> pieces = new ArrayList<>();
    private final List<EmoticonArmorVAO> vaos = new ArrayList<>();
    private final boolean bend;

    private void renderTrim(EmoticonArmorVAO vao, TextureAtlasSprite sprite, PoseStack stack, Supplier<GpuProgram> shader,
        Color color, float alpha, int light, int overlay, ArmorTrim trim)
    {
        try (RenderPassState state = new RenderPassState())
        {
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(770, 771, 1, 0);

            if (alpha * vao.updateVertexAlpha() < 0.99F)
            {
                GlStateManager._depthMask(false);
            }


            if (Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ARMOR_TRIMS).getTextureView().texture() instanceof GlTexture glTexture)
            {
                GlStateManager._bindTexture(glTexture.glId());
            }
            IrisArmorHooks.beginTrim(new WornTrim(trim));
            try
            {
                vao.renderTrim(sprite, stack, shader, color.r, color.g, color.b, alpha, light, overlay);
            }
            finally
            {
                IrisArmorHooks.endTrim();
            }
        }
    }

    private EmoticonArmor(boolean bend)
    {
        this.bend = bend;
    }

    public static EmoticonArmor load(String id, Link folder, ModelManager manager, BOBJArmature armature)
    {
        String alias = switch (id)
        {
            case "emoticons/steve", "emoticons/alex" -> id;
            case "emoticons/steve_simple", "emoticons/steve_bend", "emoticons/steve_bends" -> "emoticons/steve_bend";
            case "emoticons/alex_simple", "emoticons/alex_bend", "emoticons/alex_bends" -> "emoticons/alex_bend";
            default -> null;
        };
        if (alias == null) return null;

        for (Link link : List.of(folder.combine("armor.bobj"), Link.assets("models/" + alias.replace("_bend", "_simple") + "/armor.bobj")))
        {
            try (InputStream stream = manager.provider.getAsset(link))
            {
                if (stream == null) continue;
                BOBJLoader.BOBJData data = BOBJLoader.readData(stream);
                EmoticonArmor armor = new EmoticonArmor(alias.endsWith("_bend"));
                for (BOBJLoader.BOBJMesh mesh : data.meshes)
                {
                    EquipmentSlot slot = switch (mesh.name)
                    {
                        case "armor_helmet" -> EquipmentSlot.HEAD;
                        case "armor_chest" -> EquipmentSlot.CHEST;
                        case "armor_leggings" -> EquipmentSlot.LEGS;
                        case "armor_feet" -> EquipmentSlot.FEET;
                        default -> null;
                    };
                    if (slot == null) continue;
                    mesh.armature = armature;
                    mesh.armatureName = armature.name;
                    armor.pieces.add(new Piece(slot, BOBJLoader.compileMesh(data, mesh)));
                }
                if (armor.pieces.isEmpty()) continue;
                manager.registerDependency(id, link);
                return armor;
            }
            catch (Exception exception)
            {
                /* An adjacent override is optional; packaged sidecars are tried next. */
            }
        }
        return null;
    }

    public void setup()
    {
        for (Piece piece : this.pieces) this.vaos.add(new EmoticonArmorVAO(piece.data(), this.bend));
    }

    public void delete()
    {
        for (EmoticonArmorVAO vao : this.vaos) vao.delete();
        this.vaos.clear();
    }

    /** @param formApplies whether the form asks its armor to follow its opacity ({@code color.a}) */
    public void render(IEntity target, PoseStack stack, Supplier<GpuProgram> shader, Color color, boolean formApplies, boolean ui, int light, int overlay)
    {
        /* A glint redraw replaces the layers of the vertex consumers, which this armor does not use: it would only be drawn again */
        if (target == null || GlintContext.isActive())
        {
            return;
        }

        /* The same distance as the body, which is one entry too: the far faces go before it and the near ones after it */
        double distance = SoftFlatDraw.eyeDistanceSq(stack);
        PoseStack turned = SoftFlatDraw.copyOf(stack);

        turned.mulPose(Axis.YP.rotationDegrees(180F));

        for (int index = 0; index < this.vaos.size(); index++)
        {
            Piece piece = this.pieces.get(index);
            ItemStack equipped = target.getEquipmentStack(piece.slot());

            Equippable equippable = equipped == null || equipped.isEmpty() || equipped.is(Items.ELYTRA) ? null : equipped.get(DataComponents.EQUIPPABLE);

            if (equippable == null || equippable.slot() != piece.slot() || equippable.assetId().isEmpty())
            {
                continue;
            }

            EmoticonArmorVAO vao = this.vaos.get(index);
            Color tint = new Color(color.r, color.g, color.b, color.a);
            float alpha = vao.setOpacity(formApplies, color.a) * vao.updateVertexAlpha();

            if (SoftArmorPolicy.isVisible(alpha) && !vao.isEveryVertexHidden())
            {
                this.submit(vao, turned, distance, alpha, ui, () -> this.renderPiece(target, equipped, equippable, vao, turned, shader, tint, formApplies, light, overlay));
            }
        }
    }

    /** Queues a translucent piece with the pose the armature has now, or draws it. */
    private void submit(EmoticonArmorVAO vao, PoseStack stack, double distance, float alpha, boolean ui, Runnable draw)
    {
        if (!BBSModClient.getSoftTransparency().getGate().shouldDefer(alpha, ui, false))
        {
            draw.run();

            return;
        }

        BobjPoseSnapshot pose = BobjPoseSnapshot.capture(vao.armature);
        SoftSortKey key = SoftSortKey.of(0D, distance);

        if (SoftArmorPolicy.writesDepth(alpha))
        {
            SoftFlatDraw.tryDefer(alpha, ui, false, true, key.withTieBreak(1), () -> pose.during(draw));

            return;
        }

        boolean flip = SoftFaceReplay.flipsWinding(BBSRendering.getModelViewMatrix(), stack.last().pose());

        SoftFlatDraw.tryDefer(alpha, ui, false, false, key.withTieBreak(-1), () -> pose.during(() -> SoftFaceReplay.single(true, flip, draw)));
        SoftFlatDraw.tryDefer(alpha, ui, false, false, key.withTieBreak(1), () -> pose.during(() -> SoftFaceReplay.single(false, flip, draw)));
    }

    private void renderPiece(IEntity target, ItemStack equipped, Equippable equippable, EmoticonArmorVAO vao, PoseStack stack, Supplier<GpuProgram> shader, Color color, boolean formApplies, int light, int overlay)
    {
        int original = ShaderDrawScope.getShaderTexture(0);
        ResourceKey<EquipmentAsset> assetKey = equippable.assetId().get();
        String materialName = assetKey.identifier().getPath();
        boolean leggings = equippable.slot() == EquipmentSlot.LEGS;
        boolean dyeable = assetKey == EquipmentAssets.LEATHER;
        float alpha = vao.setOpacity(formApplies, color.a);

        vao.armature.setupMatrices();
        vao.updateMesh(null);

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);

        try (IrisArmorHooks.Scope scope = IrisArmorHooks.beginEquippedItem(target, equipped))
        {
            int tint = dyeable ? DyedItemColor.getOrDefault(equipped, -6265536) : -1;

            this.bindTexture(this.armorTexture(materialName, leggings, null));
            vao.render(shader.get(), stack, color.r * ((tint >> 16) & 255) / 255F, color.g * ((tint >> 8) & 255) / 255F,
                color.b * (tint & 255) / 255F, alpha, null, light, overlay, Map.of());

            /* Only what can be dyed has a picture over it that keeps its own color */
            if (dyeable)
            {
                this.bindTexture(this.armorTexture(materialName, leggings, "overlay"));
                vao.render(shader.get(), stack, color.r, color.g, color.b, alpha, null, light, overlay, Map.of());
            }

            ArmorTrim trim = equipped.get(DataComponents.TRIM);

            if (trim != null && ActorEntityRenderer.armorRenderer != null)
            {
                TextureAtlasSprite sprite = ActorEntityRenderer.armorRenderer.getTrimSprite(assetKey, trim, leggings);

                this.renderTrim(vao, sprite, stack, shader, color, alpha, light, overlay, trim);
            }
        }
        finally
        {
            ShaderDrawScope.setShaderTexture(0, original);
            GlStateManager._disableBlend();
        }
    }

    private Identifier armorTexture(String materialName, boolean leggings, String overlay)
    {
        if (ActorEntityRenderer.armorRenderer != null)
        {
            return ActorEntityRenderer.armorRenderer.getArmorTexture(materialName, leggings, overlay);
        }
        String layer = leggings ? "humanoid_leggings" : "humanoid";
        return Identifier.fromNamespaceAndPath("minecraft", "textures/entity/equipment/" + layer + "/" + materialName + (overlay == null ? "" : "_" + overlay) + ".png");
    }

    private void bindTexture(Identifier texture)
    {
        if (Minecraft.getInstance().getTextureManager().getTexture(texture).getTextureView().texture() instanceof GlTexture glTexture)
        {
            GlStateManager._bindTexture(glTexture.glId());
        }
    }
}
