package mchorse.bbs_mod.cubic.model.bobj;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.render.vao.EmoticonArmorVAO;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.DyeableArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.trim.ArmorTrim;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.systems.RenderSystem;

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

    private void renderTrim(EmoticonArmorVAO vao, Sprite sprite, MatrixStack stack, Supplier<ShaderProgram> shader,
        Color color, float alpha, int light, int overlay, ArmorTrim trim)
    {
        try (RenderPassState state = new RenderPassState())
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(alpha >= 0.99F);
            RenderSystem.setShaderTexture(0, sprite.getAtlasId());
            IrisArmorHooks.beginTrim(trim);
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

    public void render(IEntity target, MatrixStack stack, Supplier<ShaderProgram> shader, Color color, float alpha, int light, int overlay)
    {
        if (target == null || alpha <= 0F) return;
        int original = RenderSystem.getShaderTexture(0);
        stack.push();
        try
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
            for (int index = 0; index < this.vaos.size(); index++)
            {
                Piece piece = this.pieces.get(index);
                ItemStack equipped = target.getEquipmentStack(piece.slot());
                if (equipped == null || equipped.isEmpty() || !(equipped.getItem() instanceof ArmorItem item) || item.getSlotType() != piece.slot()) continue;
                EmoticonArmorVAO vao = this.vaos.get(index);
                vao.armature.setupMatrices();
                vao.updateMesh(null);
                try (IrisArmorHooks.Scope scope = IrisArmorHooks.beginEquippedItem(target, equipped))
                {
                    if (item instanceof DyeableArmorItem dyeable)
                    {
                        int tint = dyeable.getColor(equipped);
                        RenderSystem.setShaderTexture(0, ActorEntityRenderer.armorRenderer.getArmorTexture(item, piece.slot() == EquipmentSlot.LEGS, null));
                        vao.render(shader.get(), stack, color.r * ((tint >> 16) & 255) / 255F, color.g * ((tint >> 8) & 255) / 255F,
                            color.b * (tint & 255) / 255F, alpha, null, light, overlay, Map.of());
                        RenderSystem.setShaderTexture(0, ActorEntityRenderer.armorRenderer.getArmorTexture(item, piece.slot() == EquipmentSlot.LEGS, "overlay"));
                        vao.render(shader.get(), stack, color.r, color.g, color.b, alpha, null, light, overlay, Map.of());
                    }
                    else
                    {
                        RenderSystem.setShaderTexture(0, ActorEntityRenderer.armorRenderer.getArmorTexture(item, piece.slot() == EquipmentSlot.LEGS, null));
                        vao.render(shader.get(), stack, color.r, color.g, color.b, alpha, null, light, overlay, Map.of());
                    }
                    ArmorTrim trim = ArmorTrim.getTrim(target.getWorld().getRegistryManager(), equipped, true).orElse(null);
                    if (trim != null && ActorEntityRenderer.armorRenderer != null)
                    {
                        Sprite sprite = ActorEntityRenderer.armorRenderer.getTrimSprite(item, trim, piece.slot() == EquipmentSlot.LEGS);
                        this.renderTrim(vao, sprite, stack, shader, color, alpha, light, overlay, trim);
                    }
                }
            }
        }
        finally
        {
            stack.pop();
            RenderSystem.setShaderTexture(0, original);
        }
    }
}
