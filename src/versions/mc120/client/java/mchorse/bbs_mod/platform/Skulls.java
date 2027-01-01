package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SkullBlock;

import com.mojang.authlib.GameProfile;

/** The heads that are worn. */
public final class Skulls
{
    private Skulls()
    {}

    /** The layer of a head, with the skin of whom the stack is of. */
    public static RenderType layer(SkullBlock.Type type, ItemStack stack)
    {
        CompoundTag nbt = stack.getTag();
        GameProfile profile = nbt != null && nbt.contains("SkullOwner", Tag.TAG_COMPOUND) ? NbtUtils.readGameProfile(nbt.getCompound("SkullOwner")) : null;

        return SkullBlockRenderer.getRenderType(type, profile);
    }
}
