package example.bbs;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.client.compat.ClientVanillaAccess;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.replays.ReplayChannelSheetBuilder;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;

import java.util.List;
import java.util.Map;

public final class ClientChecks
{
    public static void run()
    {
        AddonChecks checks = new AddonChecks();

        try
        {
            ExampleForm form = (ExampleForm) BBSMod.getForms().create(Link.create("bbs_example:model"));
            checks.check(FormUtilsClient.getRenderer(form) != null, "custom form inherits renderer");
            UIModelForm editor = (UIModelForm) UIFormEditor.createPanel(form);
            checks.check(editor != null && editor.panels.stream().anyMatch(panel -> panel instanceof ExampleFormPanel),
                "addon form panel instantiated by registered extension");
            checks.check(UIClip.createPanel(new ExampleClip(), null) instanceof ExampleClipPanel, "custom clip editor instantiated");
            checks.check(BBSModClient.getModels().getAvailableKeys().contains("bbs_example:models/cube"), "namespaced JAR model discovered");
            checks.check(BBSModClient.getModels().loadModel(Link.create("bbs_example:models/cube")) != null, "namespaced JAR model loaded");
            checks.check(!L10n.lang("bbs_example.signal").get().equals("bbs_example.signal"), "addon translation loaded");
            Replay replay = new Replay("example");
            replay.form.set(form);
            ReplayChannelSheetBuilder.Result actions = ReplayChannelSheetBuilder.build(replay, UIReplaysEditor.ReplayCategory.ACTIONS, true);
            UIKeyframeSheet signal = actions.sheets.stream().filter(sheet -> sheet.id.equals("bbs_example:signal")).findFirst().orElseThrow();
            UIKeyframeSheet detail = actions.sheets.stream().filter(sheet -> sheet.id.equals("bbs_example:detail")).findFirst().orElseThrow();
            checks.check(signal.color == 0x51d4c6 && detail.color == 0x76aaf0, "addon action colors applied");
            checks.check(actions.poseTabs.get(signal).contains(detail), "addon track parent-child hierarchy applied");
            checks.check(UIKeyframeTrackLayout.arrange(List.of(signal, detail), Map.of()).get(0) instanceof UIKeyframeGroup,
                "addon track group created");
            ModelForm root = new ModelForm();
            BodyPart part = new BodyPart("0");
            part.setForm(form);
            root.parts.addBodyPart(part);
            replay.form.set(root);
            ReplayChannelSheetBuilder.Result model = ReplayChannelSheetBuilder.build(replay, UIReplaysEditor.ReplayCategory.MODEL, true);
            UIKeyframeSheet strength = model.sheets.stream().filter(sheet -> sheet.id.equals("0/bbs_example:strength")).findFirst().orElseThrow();
            checks.check(strength.color == 0xe9a15e, "bodypart addon property presentation applied");
            UIKeyframeSheet propertyDetail = model.sheets.stream().filter(sheet -> sheet.id.equals("0/bbs_example:strength_detail")).findFirst().orElseThrow();
            checks.check(model.poseTabs.get(strength).contains(propertyDetail), "bodypart addon hierarchy stays inside its form");
            checks.check(UIKeyframeTrackLayout.arrange(model.sheets, Map.of()).stream().anyMatch(element -> element instanceof UIKeyframeGroup),
                "bodypart timeline grouping remains available");
            checks.check(ClientVanillaAccess.client() != null, "client access bridge available");
        }
        catch (Exception | AssertionError error)
        {
            checks.checkFailure(error);
        }

        checks.write("client-results.txt");
    }
}
