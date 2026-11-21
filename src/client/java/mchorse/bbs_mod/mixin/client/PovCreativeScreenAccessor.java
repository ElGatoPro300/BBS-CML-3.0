package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.CreativeModeTab;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CreativeModeInventoryScreen.class)
public interface PovCreativeScreenAccessor
{
    @Accessor("selectedTab")
    static CreativeModeTab bbs$getPovTab()
    {
        throw new AssertionError();
    }

    @Accessor("selectedTab")
    static void bbs$setPovTab(CreativeModeTab tab)
    {
        throw new AssertionError();
    }

    @Accessor("CONTAINER")
    static SimpleContainer bbs$getPovSharedInventory()
    {
        throw new AssertionError();
    }

    @Accessor("scrollOffs")
    float bbs$getPovScroll();

    @Accessor("scrollOffs")
    void bbs$setPovScroll(float scroll);

    @Accessor("searchBox")
    EditBox bbs$getPovSearch();

    @Accessor("displayOperatorCreativeTab")
    boolean bbs$hasPovOperatorTab();

    @Invoker("setSelectedTab")
    void bbs$selectPovTab(CreativeModeTab group);

    @Invoker("refreshSearchResults")
    void bbs$searchPovItems();
}
