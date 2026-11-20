package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.components.EditBox;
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

    @Accessor("INVENTORY")
    static SimpleContainer bbs$getPovSharedInventory()
    {
        throw new AssertionError();
    }

    @Accessor("scrollPosition")
    float bbs$getPovScroll();

    @Accessor("scrollPosition")
    void bbs$setPovScroll(float scroll);

    @Accessor("searchBox")
    EditBox bbs$getPovSearch();

    @Accessor("operatorTabEnabled")
    boolean bbs$hasPovOperatorTab();

    @Invoker("setSelectedTab")
    void bbs$selectPovTab(CreativeModeTab group);

    @Invoker("search")
    void bbs$searchPovItems();
}
