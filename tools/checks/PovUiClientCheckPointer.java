import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.forms.editors.utils.UICropOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UICursorCropKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;

import org.joml.Vector4f;

/** Exercises the same sheet ownership, selection and commit path as the native editor. */
public final class PovUiClientCheckPointer
{
    public static UIElement prepare(UIBaseMenu menu)
    {
        Replay replay = new Replay("pointer-editor");
        replay.pov.hud.cursorTexture.insert(0F, Link.assets("textures/icons.png"));
        replay.pov.hud.cursorCrop.insert(0F, new Vector4f(0F));
        UIKeyframes keys = new UIKeyframes(key -> {});
        UIKeyframeSheet sheet = new UIKeyframeSheet("crop", UIKeys.POV.get("cursor_crop"), 0x55CCFF, false,
            replay.pov.hud.cursorCrop, null);
        keys.addSheet(sheet);
        keys.addSheet(new UIKeyframeSheet("texture", UIKeys.POV.get("cursor_texture"), 0x55CCFF, false,
            replay.pov.hud.cursorTexture, null));
        keys.addSheet(new UIKeyframeSheet("scale", UIKeys.POV.get("cursor_scale"), 0x55CCFF, false,
            replay.pov.hud.cursorScale, null));
        keys.getGraph().selectKeyframe(replay.pov.hud.cursorCrop.get(0));
        UIKeyframeFactory<?> inspector = UIKeyframeFactory.createPanel(replay.pov.hud.cursorCrop.get(0), keys);
        if (!(inspector instanceof UICursorCropKeyframeFactory))
        {
            throw new AssertionError("Pointer crop must use its typed native inspector");
        }
        menu.main.add(inspector);
        UIButton crop = inspector.getChildren(UIButton.class).stream()
            .filter(button -> button.label.get().equals(UIKeys.TEX_CROP.get())).findFirst().orElseThrow();
        int[] notifications = new int[2];
        UIFormUndoHandler undo = new UIFormUndoHandler(menu.main);
        replay.preCallback(undo::handlePreValues);
        replay.pov.hud.cursorCrop.preCallback((value, flag) -> notifications[0]++);
        replay.pov.hud.cursorCrop.postCallback((value, flag) -> notifications[1]++);
        crop.callback.accept(crop);
        UICropOverlayPanel overlay = menu.getRoot().getChildren(UICropOverlayPanel.class).getFirst();
        overlay.cropEditor.left.callback.accept(2D);
        overlay.cropEditor.top.callback.accept(3D);
        if (!replay.pov.hud.cursorCrop.get(0).getValue().equals(new Vector4f(0F)))
        {
            throw new AssertionError("Crop dialog mutated the source keyframe before commit");
        }
        overlay.onClose();
        if (!replay.pov.hud.cursorCrop.get(0).getValue().equals(new Vector4f(2F, 3F, 0F, 0F))
            || notifications[0] != 1 || notifications[1] != 1)
        {
            throw new AssertionError("Crop dialog must commit through the native pre/post undo notifications: "
                + replay.pov.hud.cursorCrop.get(0).getValue() + ", pre=" + notifications[0] + ", post=" + notifications[1]);
        }
        overlay.getParent().removeFromParent();
        undo.submitUndo();
        undo.getUndoManager().undo(replay);
        if (!replay.pov.hud.cursorCrop.get(0).getValue().equals(new Vector4f(0F)))
        {
            throw new AssertionError("Native cursor crop undo did not restore every margin");
        }
        undo.getUndoManager().redo(replay);
        if (!replay.pov.hud.cursorCrop.get(0).getValue().equals(new Vector4f(2F, 3F, 0F, 0F)))
        {
            throw new AssertionError("Native cursor crop redo did not restore the committed crop");
        }
        System.out.println("PASS: native cursor crop dialog resolves its texture, isolates edits and commits through undo notifications");
        UIElement view = new UIElement();
        inspector.removeFromParent();
        keys.relative(view).w(0.6F).h(1F);
        inspector.relative(view).x(0.6F).w(0.4F).h(1F);
        view.add(keys, inspector);
        menu.main.add(view);
        return view;
    }
}
