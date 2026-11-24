package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class UICurveClip extends UIClip<CurveClip>
{
    public UIKeyframeEditor keyframes;
    public UIButton edit;
    public UISection curveSection;
    private UIKeyframeGroup chromaGroup;

    public UICurveClip(CurveClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    public static void offerCurveKeys(UIContext context, List<String> existing, Consumer<String> callback)
    {
        List<Label<String>> list = new ArrayList<>();
        String language = BBSModClient.getLanguageKey();
        Map<String, String> languageMap = BBSRendering.getShadersLanguageMap(language);

        for (ShaderCurves.ShaderVariable value : ShaderCurves.getVariables())
        {
            if (existing.contains(value.name))
            {
                continue;
            }

            String key = value.name;
            String newKey = languageMap.get("option." + key);

            if (newKey != null)
            {
                key = newKey + " (" + key + ")";
            }

            list.add(new Label<>(IKey.constant(key), CurveClip.SHADER_CURVES_PREFIX + value.name));
        }

        if (!existing.contains(ShaderCurves.BRIGHTNESS)) list.add(new Label<>(UIKeys.CAMERA_PANELS_CURVES_BRIGHTNESS, ShaderCurves.BRIGHTNESS));
        if (!existing.contains(ShaderCurves.SUN_ROTATION)) list.add(new Label<>(UIKeys.CAMERA_PANELS_CURVES_SUN_ROTATION, ShaderCurves.SUN_ROTATION));
        if (!existing.contains(CurveClip.SUN_PATH_ROTATION)) list.add(new Label<>(UIKeys.WORLD_SUN_PATH_ROTATION, CurveClip.SUN_PATH_ROTATION));
        if (!existing.contains(ShaderCurves.WEATHER)) list.add(new Label<>(UIKeys.CAMERA_PANELS_CURVES_WEATHER, ShaderCurves.WEATHER));
        if (!existing.containsAll(List.of(CurveClip.CHROMA_SKY_ENABLED, CurveClip.CHROMA_SKY_COLOR, CurveClip.CHROMA_SKY_TERRAIN, CurveClip.CHROMA_SKY_CLOUDS, CurveClip.CHROMA_SKY_BILLBOARD))) list.add(new Label<>(UIKeys.CHROMA_SKY_TITLE, CurveClip.CHROMA_SKY));

        UILabelListOverlayPanel panel = new UILabelListOverlayPanel(UIKeys.CAMERA_PANELS_PICK_KEY, list, callback);

        panel.strings.list.sort();

        UIOverlay.addOverlay(context, panel, 0.9F, 0.5F);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.view.backgroundRenderer((context) ->
        {
            UIReplaysEditor.renderBackground(context, this.keyframes.view, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("curve_keyframes");

        this.keyframes.view.context((menu) ->
        {
            menu.action(Icons.ADD, UIKeys.CAMERA_PANELS_CURVE_ADD, () ->
            {
                List<String> existing = new ArrayList<>();

                for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
                {
                    existing.add(channel.getId());
                }

                offerCurveKeys(this.getContext(), existing, (s) ->
                {
                    if (CurveClip.CHROMA_SKY.equals(s))
                    {
                        this.addChromaChannels(existing);
                    }
                    else if (CurveClip.isColorChannelId(s))
                    {
                        this.clip.channels.addChannel(s, KeyframeFactories.COLOR);
                    }
                    else
                    {
                        this.clip.channels.addChannel(s, KeyframeFactories.DOUBLE);
                    }

                    this.fillData();
                });
            }).order(-3);

            UIKeyframeSheet sheet = this.keyframes.view.getDopeSheet().getSheet(this.getContext().mouseY);

            if (sheet != null)
            {
                menu.action(Icons.REMOVE, UIKeys.CAMERA_PANELS_CURVE_REMOVE, Colors.RED, () ->
                {
                    this.clip.channels.removeChannel(sheet.channel);
                    this.fillData();
                });
            }
        });

        this.edit = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }

    private UIKeyframeSheet createKeyframeSheet(KeyframeChannel<?> channel)
    {
        int sheetColor = switch (channel.getId())
        {
            case CurveClip.CHROMA_SKY_ENABLED -> 0xEEEEEE;
            case CurveClip.CHROMA_SKY_COLOR -> 0xEA80FC;
            case CurveClip.CHROMA_SKY_TERRAIN -> 0x74C66A;
            case CurveClip.CHROMA_SKY_CLOUDS -> 0x84C9EF;
            case CurveClip.CHROMA_SKY_BILLBOARD -> 0xE9B45A;
            default -> channel.getId().hashCode() & Colors.RGB;
        };

        IKey label = switch (channel.getId())
        {
            case CurveClip.SUN_PATH_ROTATION -> UIKeys.WORLD_SUN_PATH_ROTATION;
            case ShaderCurves.SUN_ROTATION -> UIKeys.CAMERA_PANELS_CURVES_SUN_ROTATION;
            case ShaderCurves.BRIGHTNESS -> UIKeys.CAMERA_PANELS_CURVES_BRIGHTNESS;
            case ShaderCurves.WEATHER -> UIKeys.CAMERA_PANELS_CURVES_WEATHER;
            case CurveClip.CHROMA_SKY_ENABLED -> UIKeys.CHROMA_SKY_ENABLED;
            case CurveClip.CHROMA_SKY_TERRAIN -> UIKeys.CHROMA_SKY_TERRAIN;
            case CurveClip.CHROMA_SKY_CLOUDS -> UIKeys.CHROMA_SKY_CLOUDS;
            case CurveClip.CHROMA_SKY_BILLBOARD -> UIKeys.CHROMA_SKY_BILLBOARD;
            case CurveClip.CHROMA_SKY_COLOR -> UIKeys.CHROMA_SKY_COLOR;
            default -> IKey.constant(channel.getId());
        };
        return new UIKeyframeSheet(channel.getId(), label, sheetColor, false, channel, null);
    }

    private void addChromaChannels(List<String> existing)
    {
        for (String id : List.of(CurveClip.CHROMA_SKY_ENABLED, CurveClip.CHROMA_SKY_TERRAIN, CurveClip.CHROMA_SKY_CLOUDS))
        {
            if (!existing.contains(id)) this.clip.channels.addChannel(id, KeyframeFactories.BOOLEAN);
        }
        if (!existing.contains(CurveClip.CHROMA_SKY_COLOR)) this.clip.channels.addChannel(CurveClip.CHROMA_SKY_COLOR, KeyframeFactories.COLOR);
        if (!existing.contains(CurveClip.CHROMA_SKY_BILLBOARD)) this.clip.channels.addChannel(CurveClip.CHROMA_SKY_BILLBOARD, KeyframeFactories.DOUBLE);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.curveSection = new UISection(UIKeys.C_CLIP.get("bbs:curve"), this.edit);
        this.panels.add(this.curveSection);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.keyframes.view.removeAllSheets();

        boolean collapsed = this.chromaGroup == null || this.chromaGroup.collapsed;
        this.chromaGroup = new UIKeyframeGroup(UIKeys.CHROMA_SKY_TITLE);
        this.chromaGroup.collapsed = collapsed;
        for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
        {
            UIKeyframeSheet sheet = this.createKeyframeSheet(channel);
            if (channel.getId().startsWith(CurveClip.CHROMA_SKY + "_")) this.chromaGroup.add(sheet);
            else this.keyframes.view.addSheet(sheet);
        }
        List<String> chromaOrder = List.of(CurveClip.CHROMA_SKY_ENABLED, CurveClip.CHROMA_SKY_COLOR,
            CurveClip.CHROMA_SKY_TERRAIN, CurveClip.CHROMA_SKY_CLOUDS, CurveClip.CHROMA_SKY_BILLBOARD);
        this.chromaGroup.children.sort((a, b) -> Integer.compare(
            chromaOrder.indexOf(((UIKeyframeSheet) a).channel.getId()), chromaOrder.indexOf(((UIKeyframeSheet) b).channel.getId())));
        this.keyframes.view.organizeTracks();
        if (!this.chromaGroup.children.isEmpty()) this.keyframes.view.addElement(this.chromaGroup);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        if (data.getString("embed").equals("curve"))
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }

        super.applyUndoData(data);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "curve");
        }

        super.collectUndoData(data);
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }
}
