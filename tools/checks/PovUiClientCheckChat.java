import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatSuggestions;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPovChatSuggestionsKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Native suggestions inspector, preservation of rich source data, and normal undo notifications. */
public final class PovUiClientCheckChat
{
    public static UIElement prepare(UIBaseMenu menu)
    {
        PovText tooltip = PovClientText.capture(Text.literal("Captured tooltip").formatted(Formatting.AQUA));
        PovChatSuggestions sample = new PovChatSuggestions(List.of(new PovChatSuggestions.Entry("give", tooltip),
            new PovChatSuggestions.Entry("gamemode", PovText.empty())), 1, 1, 0, -1, "ive", List.of(tooltip));
        if (!KeyframeFactories.POV_CHAT_SUGGESTIONS.fromData(KeyframeFactories.POV_CHAT_SUGGESTIONS.toData(sample)).equals(sample))
        {
            throw new AssertionError("Command assistance did not round-trip its typed native data");
        }
        PovChatClip clip = new PovChatClip();
        clip.suggestions.insert(7F, sample);
        clip.suggestions.insert(12F, PovChatSuggestions.empty());
        clip.formattedInput.insert(7F, tooltip);
        clip.sourceOffset.set(7);
        clip.tick.set(20);
        PovChatClip copy = new PovChatClip();
        copy.fromData(clip.toData());
        if (!copy.suggestions.interpolate(copy.sourceTick(20F)).equals(sample)
            || !copy.suggestions.interpolate(copy.sourceTick(25F)).equals(PovChatSuggestions.empty())
            || !copy.formattedInput.interpolate(7F).equals(tooltip))
        {
            throw new AssertionError("Saved/trimmed chat assistance did not preserve source-local seek state");
        }
        UIKeyframes keys = new UIKeyframes(key -> {});
        keys.addSheet(new UIKeyframeSheet("suggestions", UIKeys.POV.get("chat_assistance"), 0x55CCFF, false, clip.suggestions, null));
        keys.getGraph().selectKeyframe(clip.suggestions.get(0));
        UIKeyframeFactory<?> inspector = UIKeyframeFactory.createPanel(clip.suggestions.get(0), keys);
        if (!(inspector instanceof UIPovChatSuggestionsKeyframeFactory suggestions)) throw new AssertionError("Command assistance has no native keyframe inspector");
        UIFormUndoHandler undo = new UIFormUndoHandler(menu.main);
        clip.preCallback(undo::handlePreValues);
        suggestions.rows.callback.accept("give\ngamerule");
        if (!clip.suggestions.get(0).getValue().entries().getFirst().tooltip().equals(tooltip)
            || !clip.suggestions.get(0).getValue().entries().get(1).text().equals("gamerule"))
        {
            throw new AssertionError("Editing completion rows lost untouched imported tooltips or failed to commit");
        }
        undo.submitUndo();
        undo.getUndoManager().undo(clip);
        if (!clip.suggestions.get(0).getValue().equals(sample)) throw new AssertionError("Native command assistance undo lost its rich sample");
        undo.getUndoManager().redo(clip);
        if (!clip.suggestions.get(0).getValue().entries().get(1).text().equals("gamerule")) throw new AssertionError("Native command assistance redo failed");
        UIElement view = new UIElement();
        keys.relative(view).w(0.6F).h(1F);
        inspector.relative(view).x(0.6F).w(0.4F).h(1F);
        view.add(keys, inspector);
        menu.main.add(view);
        System.out.println("PASS: command assistance persistence/source-local seek, typed native inspector, rich tooltip preservation and undo/redo");
        return view;
    }
}
