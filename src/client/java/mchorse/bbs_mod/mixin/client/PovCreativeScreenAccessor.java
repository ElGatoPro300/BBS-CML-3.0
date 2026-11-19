package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemGroup;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CreativeInventoryScreen.class)
public interface PovCreativeScreenAccessor
{
    @Accessor("selectedTab")
    static ItemGroup bbs$getPovTab()
    {
        throw new AssertionError();
    }

    @Accessor("selectedTab")
    static void bbs$setPovTab(ItemGroup tab)
    {
        throw new AssertionError();
    }

    @Accessor("INVENTORY")
    static SimpleInventory bbs$getPovSharedInventory()
    {
        throw new AssertionError();
    }

    @Accessor("scrollPosition")
    float bbs$getPovScroll();

    @Accessor("scrollPosition")
    void bbs$setPovScroll(float scroll);

    @Accessor("searchBox")
    TextFieldWidget bbs$getPovSearch();

    @Accessor("operatorTabEnabled")
    boolean bbs$hasPovOperatorTab();

    @Invoker("setSelectedTab")
    void bbs$selectPovTab(ItemGroup group);

    @Invoker("search")
    void bbs$searchPovItems();
}
