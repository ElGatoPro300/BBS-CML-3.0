package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiBooks;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.mixin.client.PovBookEditAccessor;
import mchorse.bbs_mod.mixin.client.PovBookScreenAccessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;

import java.util.ArrayList;
import java.util.List;

/** Preserve formatted reader pages and unsaved edits; replay never signs/sends a real book. */
public final class PovGuiBookAdapter
{
    public static void capture(PovGuiBooks book, Screen screen, int tick)
    {
        if (screen instanceof BookViewScreen reader)
        {
            PovBookScreenAccessor source = (PovBookScreenAccessor) reader;
            List<Component> pages = source.bbs$getPovBookContents().pages();
            for (int i = 0; i < pages.size(); i++)
            {
                PovRecording.write(book.page(i).text, tick, PovClientText.capture(pages.get(i)));
            }
            PovRecording.write(book.count, tick, pages.size());
            PovRecording.write(book.pageIndex, tick, source.bbs$getPovBookPage());
        }
        else if (screen instanceof BookEditScreen editor)
        {
            PovBookEditAccessor source = (PovBookEditAccessor) editor;
            List<String> pages = source.bbs$getPovBookPages();
            for (int i = 0; i < pages.size(); i++)
            {
                PovRecording.write(book.page(i).text, tick, new PovText("", pages.get(i)));
            }
            PovRecording.write(book.count, tick, pages.size());
            PovRecording.write(book.pageIndex, tick, source.bbs$getPovBookPage());
            PovRecording.write(book.title, tick, source.bbs$getPovBookTitle());
            PovRecording.write(book.signing, tick, source.bbs$isPovSigning());
            PovRecording.write(book.signedBy, tick, PovClientText.capture(source.bbs$getPovSignedBy()));
            PovRecording.write(book.cursor, tick, source.bbs$getPovPageSelection().getCursorPos());
            PovRecording.write(book.selection, tick, source.bbs$getPovPageSelection().getSelectionPos());
            PovRecording.write(book.titleCursor, tick, source.bbs$getPovTitleSelection().getCursorPos());
            PovRecording.write(book.titleSelection, tick, source.bbs$getPovTitleSelection().getSelectionPos());
        }
    }

    public static Screen create(PovGuiBooks.State book, PovGuiPlayer player, boolean editable)
    {
        if (editable)
        {
            return new BookEditScreen(player, new ItemStack(Items.WRITABLE_BOOK), InteractionHand.MAIN_HAND, WritableBookContent.EMPTY);
        }
        List<Component> pages = new ArrayList<>();
        for (PovText page : book.pages())
        {
            pages.add(PovClientText.resolve(page));
        }
        return new BookViewScreen(new BookViewScreen.BookAccess(pages));
    }

    public static void apply(Screen screen, PovGuiBooks.State book)
    {
        if (screen instanceof BookViewScreen reader)
        {
            List<Component> pages = new ArrayList<>();
            for (PovText page : book.pages())
            {
                pages.add(PovClientText.resolve(page));
            }
            reader.setBookAccess(new BookViewScreen.BookAccess(pages));
            reader.setPage(book.page());
        }
        else if (screen instanceof BookEditScreen editor)
        {
            PovBookEditAccessor target = (PovBookEditAccessor) editor;
            target.bbs$getPovBookPages().clear();
            for (PovText page : book.pages())
            {
                target.bbs$getPovBookPages().add(page.plain());
            }
            if (target.bbs$getPovBookPages().isEmpty())
            {
                target.bbs$getPovBookPages().add("");
            }
            target.bbs$setPovBookPage(book.page());
            target.bbs$setPovBookTitle(book.title());
            target.bbs$setPovSigning(book.signing());
            target.bbs$getPovPageSelection().setSelectionRange(book.cursor(), book.selection());
            target.bbs$getPovTitleSelection().setSelectionRange(book.titleCursor(), book.titleSelection());
            if (!book.signedBy().rich().isEmpty() || !book.signedBy().plain().isEmpty())
            {
                target.bbs$setPovSignedBy(PovClientText.resolve(book.signedBy()));
            }
            target.bbs$updatePovBookButtons();
            target.bbs$invalidatePovBook();
        }
    }

    private PovGuiBookAdapter()
    {}
}
