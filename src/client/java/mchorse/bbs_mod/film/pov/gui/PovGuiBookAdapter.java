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

import net.minecraft.client.gui.EditBox;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.client.gui.screen.ingame.BookSigningScreen;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CursorMovement;
import net.minecraft.component.type.WritableBookContentComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

import java.util.ArrayList;
import java.util.List;

/** Preserve formatted reader pages and unsaved edits; replay never signs/sends a real book. */
public final class PovGuiBookAdapter
{
    public static void capture(PovGuiBooks book, Screen screen, int tick)
    {
        if (screen instanceof BookScreen reader)
        {
            PovBookScreenAccessor source = (PovBookScreenAccessor) reader;
            List<Text> pages = source.bbs$getPovBookContents().pages();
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
        else if (screen instanceof BookSigningScreen signing)
        {
            PovBookSigningAccessor source = (PovBookSigningAccessor) signing;
            captureEditor(book, (PovBookEditAccessor) source.bbs$getPovEditor(), tick);
            TextFieldWidget title = source.bbs$getPovTitleWidget();
            PovRecording.write(book.title, tick, title.getText());
            PovRecording.write(book.signing, tick, true);
            PovRecording.write(book.signedBy, tick, PovClientText.capture(source.bbs$getPovSignedBy()));
            PovRecording.write(book.titleCursor, tick, title.getCursor());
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

        EditBoxWidget widget = source.bbs$getPovPageWidget();
        if (widget != null)
        {
            EditBox field = ((PovBookPageWidgetAccessor) widget).bbs$getPovPageModel();
            PovRecording.write(book.cursor, tick, field.getCursor());
            PovRecording.write(book.selection, tick, ((PovBookPageSelectionAccessor) field).bbs$getPovSelectionAnchor());
        }
    }

    public static Screen create(PovGuiBooks.State book, PovGuiPlayer player, boolean editable)
    {
        if (editable)
        {
            BookEditScreen editor = new BookEditScreen(player, new ItemStack(Items.WRITABLE_BOOK), Hand.MAIN_HAND, WritableBookContentComponent.DEFAULT);
            return book.signing() ? ((PovBookEditAccessor) editor).bbs$getPovSigningScreen() : editor;
        }
        List<Text> pages = new ArrayList<>();
        for (PovText page : book.pages())
        {
            pages.add(PovClientText.resolve(page));
        }
        return new BookScreen(new BookScreen.Contents(pages));
    }

    public static void apply(Screen screen, PovGuiBooks.State book)
    {
        if (screen instanceof BookScreen reader)
        {
            List<Text> pages = new ArrayList<>();
            for (PovText page : book.pages())
            {
                pages.add(PovClientText.resolve(page));
            }
            reader.setPageProvider(new BookScreen.Contents(pages));
            reader.setPage(book.page());
        }
        else if (screen instanceof BookEditScreen editor)
        {
            PovBookEditAccessor target = (PovBookEditAccessor) editor;
            applyPages(target, book);
            target.bbs$updatePovPage();
            EditBox field = ((PovBookPageWidgetAccessor) target.bbs$getPovPageWidget()).bbs$getPovPageModel();
            field.setSelecting(false);
            field.moveCursor(CursorMovement.ABSOLUTE, book.selection());
            field.setSelecting(true);
            field.moveCursor(CursorMovement.ABSOLUTE, book.cursor());
            field.setSelecting(false);
        }
        else if (screen instanceof BookSigningScreen signing)
        {
            PovBookSigningAccessor target = (PovBookSigningAccessor) signing;
            applyPages((PovBookEditAccessor) target.bbs$getPovEditor(), book);
            TextFieldWidget title = target.bbs$getPovTitleWidget();
            title.setText(book.title());
            title.setCursor(book.titleCursor(), false);
            title.setSelectionEnd(book.titleSelection());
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
