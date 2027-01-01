package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiBooks;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.mixin.client.PovBookEditAccessor;
import mchorse.bbs_mod.mixin.client.PovBookPageSelectionAccessor;
import mchorse.bbs_mod.mixin.client.PovBookPageWidgetAccessor;
import mchorse.bbs_mod.mixin.client.PovBookScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovBookSigningAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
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
            captureEditor(book, (PovBookEditAccessor) editor, tick);
            PovRecording.write(book.signing, tick, false);
        }
        else if (screen instanceof BookSignScreen signing)
        {
            PovBookSigningAccessor source = (PovBookSigningAccessor) signing;
            captureEditor(book, (PovBookEditAccessor) source.bbs$getPovEditor(), tick);
            EditBox title = source.bbs$getPovTitleWidget();
            PovRecording.write(book.title, tick, title.getValue());
            PovRecording.write(book.signing, tick, true);
            PovRecording.write(book.signedBy, tick, PovClientText.capture(source.bbs$getPovSignedBy()));
            PovRecording.write(book.titleCursor, tick, title.getCursorPosition());
            PovRecording.write(book.titleSelection, tick, ((PovTextFieldAccessor) title).bbs$getPovSelectionEnd());
        }
    }

    private static void captureEditor(PovGuiBooks book, PovBookEditAccessor source, int tick)
    {
        List<String> pages = source.bbs$getPovBookPages();
        for (int i = 0; i < pages.size(); i++)
        {
            PovRecording.write(book.page(i).text, tick, new PovText("", pages.get(i)));
        }
        PovRecording.write(book.count, tick, pages.size());
        PovRecording.write(book.pageIndex, tick, source.bbs$getPovBookPage());

        MultiLineEditBox widget = source.bbs$getPovPageWidget();
        if (widget != null)
        {
            MultilineTextField field = ((PovBookPageWidgetAccessor) widget).bbs$getPovPageModel();
            PovRecording.write(book.cursor, tick, field.cursor());
            PovRecording.write(book.selection, tick, ((PovBookPageSelectionAccessor) field).bbs$getPovSelectionAnchor());
        }
    }

    public static Screen create(PovGuiBooks.State book, PovGuiPlayer player, boolean editable)
    {
        if (editable)
        {
            BookEditScreen editor = new BookEditScreen(player, new ItemStack(Items.WRITABLE_BOOK), InteractionHand.MAIN_HAND, WritableBookContent.EMPTY);
            return book.signing() ? ((PovBookEditAccessor) editor).bbs$getPovSigningScreen() : editor;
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
            applyPages(target, book);
            target.bbs$updatePovPage();
            MultilineTextField field = ((PovBookPageWidgetAccessor) target.bbs$getPovPageWidget()).bbs$getPovPageModel();
            field.setSelecting(false);
            field.seekCursor(Whence.ABSOLUTE, book.selection());
            field.setSelecting(true);
            field.seekCursor(Whence.ABSOLUTE, book.cursor());
            field.setSelecting(false);
        }
        else if (screen instanceof BookSignScreen signing)
        {
            PovBookSigningAccessor target = (PovBookSigningAccessor) signing;
            applyPages((PovBookEditAccessor) target.bbs$getPovEditor(), book);
            EditBox title = target.bbs$getPovTitleWidget();
            title.setValue(book.title());
            title.moveCursorTo(book.titleCursor(), false);
            title.setHighlightPos(book.titleSelection());
            if (!book.signedBy().rich().isEmpty() || !book.signedBy().plain().isEmpty())
            {
                target.bbs$setPovSignedBy(PovClientText.resolve(book.signedBy()));
            }
        }
    }

    private static void applyPages(PovBookEditAccessor target, PovGuiBooks.State book)
    {
        target.bbs$getPovBookPages().clear();
        for (PovText page : book.pages())
        {
            target.bbs$getPovBookPages().add(page.plain());
        }
        if (target.bbs$getPovBookPages().isEmpty())
        {
            target.bbs$getPovBookPages().add("");
        }
        target.bbs$setPovBookPage(Math.clamp(book.page(), 0, target.bbs$getPovBookPages().size() - 1));
    }

    private PovGuiBookAdapter()
    {}
}
