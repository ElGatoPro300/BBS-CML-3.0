import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.pov.PovSystemToastText;
import mchorse.bbs_mod.film.pov.PovToastPresets;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.pov.UIPovToastClip;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Language;

import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Full reference preset catalog, native picker, undo and typed rich persistence. */
public final class PovUiClientCheckToasts
{
    public static UIPovToastClip prepare(UIBaseMenu menu, IUIClipsDelegate delegate)
    {
        Set<String> ids = new HashSet<>();
        for (PovToastPresets.Entry entry : PovToastPresets.entries())
        {
            if (!ids.add(entry.id()) || !entry.messageKey().isEmpty() && !Language.getInstance().hasTranslation(entry.messageKey()))
            {
                throw new AssertionError("Duplicate or untranslated notification preset: " + entry);
            }
            PovToastClip candidate = new PovToastClip();
            candidate.sourceOffset.set(7);
            candidate.tick.set(30);
            candidate.layout.uniform.x.set(-19D);
            PovToastPresets.apply(candidate, entry);
            PovToastClip saved = new PovToastClip();
            saved.fromData(candidate.toData());
            if (saved.heading.getFactory() != KeyframeFactories.POV_TEXT || saved.heading.interpolate(7F).rich().isEmpty()
                || saved.message.interpolate(7F).rich().isEmpty() || saved.tick.get() != 30 || saved.sourceOffset.get() != 7
                || saved.layout.uniform.x.get() != -19D || PovClientText.resolve(saved.heading.interpolate(7F)).getString().contains("%s"))
            {
                throw new AssertionError("Preset lost rich text, timing, layout or tutorial key substitutions: " + entry);
            }
            if (entry.type().equals("tutorial")) TutorialToast.Type.valueOf(saved.tutorialIcon.get());
            if (entry.id().equals("move") && !saved.heading.interpolate(7F).rich().contains("key.forward"))
            {
                throw new AssertionError("Tutorial movement preset baked current physical keys into its saved component");
            }
        }
        if (ids.size() != 43) throw new AssertionError("Incomplete reference notification preset catalog");
        verifyNativeUpgrade();
        verifyNativeSources();
        PovToastClip clip = new PovToastClip();
        UIFormUndoHandler undo = new UIFormUndoHandler(menu.main);
        clip.preCallback(undo::handlePreValues);
        UIPovToastClip inspector = new UIPovToastClip(clip, delegate);
        inspector.fillData();
        menu.main.add(inspector);
        UIButton presets = inspector.getChildren(UIButton.class).stream()
            .filter(button -> button.label.get().equals(UIKeys.GENERAL_PRESETS.get())).findFirst().orElseThrow();
        presets.callback.accept(presets);
        UILabelListOverlayPanel overlay = menu.getRoot().getChildren(UILabelListOverlayPanel.class).getFirst();
        if (overlay.strings.list.getList().size() != 43) throw new AssertionError("Native preset picker omitted templates");
        overlay.strings.filter(PovToastPresets.label(PovToastPresets.entries().stream()
            .filter(entry -> entry.id().equals("story/mine_diamond")).findFirst().orElseThrow()).getString(), true);
        overlay.strings.list.callback.accept(List.of(overlay.strings.list.getList().stream()
            .filter(label -> label.value.equals("story/mine_diamond")).findFirst().orElseThrow()));
        undo.submitUndo();
        if (!clip.message.interpolate(0F).rich().contains("advancements.story.mine_diamond.title"))
        {
            throw new AssertionError("Native preset picker did not apply the selected localized template");
        }
        undo.getUndoManager().undo(clip);
        if (!clip.heading.isEmpty()) throw new AssertionError("Preset undo retained authored notification content");
        undo.getUndoManager().redo(clip);
        if (clip.message.isEmpty()) throw new AssertionError("Preset redo lost the selected notification content");
        overlay.getParent().removeFromParent();
        System.out.println("PASS: all 43 localized native notification templates, rich persistence, searchable picker and undo/redo");
        return inspector;
    }

    private static void verifyNativeUpgrade()
    {
        MapType old = new PovToastClip().toData().asMap();
        KeyframeChannel<String> heading = new KeyframeChannel<>("heading", KeyframeFactories.STRING);
        heading.insert(3F, "Earlier native title");
        old.put("heading", heading.toData());
        PovToastClip loaded = new PovToastClip();
        loaded.fromData(old);
        if (!loaded.heading.interpolate(3F).equals(new PovText("", "Earlier native title"))
            || !old.getMap("heading").getString("type").equals("string"))
        {
            throw new AssertionError("Earlier native string notifications were lost or input save data was mutated");
        }
    }

    private static void verifyNativeSources()
    {
        Text logical = Text.literal("مرحبا بالعالم");
        SystemToast toast = new SystemToast(SystemToast.Type.NARRATOR_TOGGLE, Text.empty(), logical);
        if (!((PovSystemToastText) toast).bbs$povDescription().getString().equals(logical.getString()))
        {
            throw new AssertionError("Native system-toast constructor lost logical RTL ordering");
        }
        toast.setContent(Text.empty(), Text.translatable("recipe.toast.description"));
        if (!PovClientText.capture(((PovSystemToastText) toast).bbs$povDescription()).rich().contains("recipe.toast.description"))
        {
            throw new AssertionError("Updating native system-toast content retained a stale description snapshot");
        }
        KeyBinding forward = MinecraftClient.getInstance().options.forwardKey;
        InputUtil.Key original = InputUtil.fromTranslationKey(forward.getBoundKeyTranslationKey());
        try
        {
            forward.setBoundKey(InputUtil.fromKeyCode(GLFW.GLFW_KEY_F8, 0));
            KeyBinding.updateKeysByCode();
            PovToastClip movement = new PovToastClip();
            PovToastPresets.apply(movement, PovToastPresets.entries().stream().filter(entry -> entry.id().equals("move")).findFirst().orElseThrow());
            if (!PovClientText.resolve(movement.heading.interpolate(0F)).getString().contains(forward.getBoundKeyLocalizedText().getString()))
            {
                throw new AssertionError("Saved tutorial keybind components ignore native remapped controls");
            }
        }
        finally
        {
            forward.setBoundKey(original);
            KeyBinding.updateKeysByCode();
        }
    }
}
