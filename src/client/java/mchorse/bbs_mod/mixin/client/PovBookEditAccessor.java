package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.util.SelectionManager;
import net.minecraft.text.Text;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(BookEditScreen.class)
public interface PovBookEditAccessor
{
    @Accessor("pages")
    List<String> bbs$getPovBookPages();

    @Accessor("currentPage")
    int bbs$getPovBookPage();

    @Accessor("currentPage")
    void bbs$setPovBookPage(int index);

    @Accessor("signing")
    boolean bbs$isPovSigning();

    @Accessor("signing")
    void bbs$setPovSigning(boolean signing);

    @Accessor("title")
    String bbs$getPovBookTitle();

    @Accessor("title")
    void bbs$setPovBookTitle(String title);

    @Accessor("tickCounter")
    int bbs$getPovBookTicks();

    @Accessor("tickCounter")
    void bbs$setPovBookTicks(int tick);

    @Accessor("signedByText")
    Text bbs$getPovSignedBy();

    @Mutable
    @Accessor("signedByText")
    void bbs$setPovSignedBy(Text text);

    @Accessor("currentPageSelectionManager")
    SelectionManager bbs$getPovPageSelection();

    @Accessor("bookTitleSelectionManager")
    SelectionManager bbs$getPovTitleSelection();

    @Invoker("updateButtons")
    void bbs$updatePovBookButtons();

    @Invoker("invalidatePageContent")
    void bbs$invalidatePovBook();
}
