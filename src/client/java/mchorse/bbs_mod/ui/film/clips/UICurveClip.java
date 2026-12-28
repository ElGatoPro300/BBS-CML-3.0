package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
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
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Classification;
import mchorse.bbs_mod.utils.shaders.ShaderMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class UICurveClip extends UIClip<CurveClip>
{
    public UIKeyframeEditor keyframes;
    public UIButton edit;
    public UISection curveSection;

    public UICurveClip(CurveClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    public static void offerCurveKeys(UIContext context, List<String> existing, Consumer<String> callback)
    {
        offerCurveKeys(context, existing, callback, null);
    }

    public static void offerCurveKeys(UIContext context, List<String> existing, Consumer<String> callback, Consumer<String> onRemove)
    {
        if (BBSSettings.shaderCurvesEnabled.get())
        {
            ShaderMenu menu = BBSRendering.buildShaderMenu();

            if (menu != null)
            {
                String language = BBSModClient.getLanguageKey();
                Map<String, String> rawLang = BBSRendering.getShadersRawLanguageMap(language);
                UIShaderCurvePickerOverlayPanel picker = new UIShaderCurvePickerOverlayPanel(
                    menu,
                    rawLang,
                    existing,
                    callback,
                    onRemove,
                    () -> offerLegacyCurveKeys(context, existing, callback)
                );

                UIOverlay.addOverlay(context, picker, 0.78F, 0.78F);

                return;
            }
        }

        offerLegacyCurveKeys(context, existing, callback);
    }

    public static void offerLegacyCurveKeys(UIContext context, List<String> existing, Consumer<String> callback)
    {
        List<Label<String>> list = new ArrayList<>();
        String language = BBSModClient.getLanguageKey();
        Map<String, String> languageMap = BBSRendering.getShadersLanguageMap(language);

        for (ShaderCurves.ShaderVariable value : ShaderCurves.getVariables())
        {
            if (existing.contains(value.name) || existing.contains(CurveClip.SHADER_CURVES_PREFIX + value.name))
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

        for (String id : SkyCurves.getIds())
        {
            if (!existing.contains(id))
            {
                list.add(new Label<>(CurveClipTrackCatalog.getSkyTitle(id), id));
            }
        }

        UILabelListOverlayPanel panel = new UILabelListOverlayPanel(UIKeys.CAMERA_PANELS_PICK_KEY, list, callback);

        panel.strings.list.sort();

        UIOverlay.addOverlay(context, panel, 0.9F, 0.5F);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.keyframes = UIClip.inspect(new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer)), this.editor);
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
                        existing.add(CurveClip.CHROMA_SKY_ENABLED);
                        existing.add(CurveClip.CHROMA_SKY_COLOR);
                        existing.add(CurveClip.CHROMA_SKY_TERRAIN);
                        existing.add(CurveClip.CHROMA_SKY_CLOUDS);
                        existing.add(CurveClip.CHROMA_SKY_BILLBOARD);
                    }
                    else
                    {
                        this.addChannel(s);
                        existing.add(s);
                    }

                    this.fillData();
                }, (s) ->
                {
                    this.removeCurveKey(s, existing);
                    this.fillData();
                });
            }).order(-3);

            int mouseY = this.getContext().mouseY;
            UIKeyframeSheet sheet = this.keyframes.view.getDopeSheet().getSheet(mouseY);

            if (sheet != null)
            {
                menu.action(Icons.REMOVE, UIKeys.CAMERA_PANELS_CURVE_REMOVE, Colors.RED, () ->
                {
                    this.clip.channels.removeChannel(sheet.channel);
                    this.fillData();
                });
            }
            else
            {
                UIKeyframeGroup group = this.keyframes.view.getDopeSheet().getGroup(mouseY);

                if (group != null)
                {
                    List<UIKeyframeSheet> groupSheets = new ArrayList<>();

                    this.collectGroupSheets(group, groupSheets);

                    if (!groupSheets.isEmpty())
                    {
                        menu.action(Icons.REMOVE, UIKeys.CAMERA_PANELS_CURVE_REMOVE, Colors.RED, () ->
                        {
                            BaseValue.edit(this.clip, (clip) ->
                            {
                                for (UIKeyframeSheet target : groupSheets)
                                {
                                    clip.channels.removeChannel(target.channel);
                                }
                            });
                            this.fillData();
                        });
                    }
                }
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

    @SuppressWarnings("unchecked")
    private void addChannel(String id)
    {
        KeyframeChannel<Object> channel = (KeyframeChannel<Object>) this.clip.channels.addChannel(id, CurveClip.getFactory(id));
        Object start = SkyCurves.getStart(id);

        if (start != null)
        {
            channel.insert(0F, start);
        }
    }

    private void collectGroupSheets(UIKeyframeGroup group, List<UIKeyframeSheet> out)
    {
        for (UIKeyframeElement child : group.children)
        {
            if (child instanceof UIKeyframeSheet childSheet)
            {
                out.add(childSheet);
            }
            else if (child instanceof UIKeyframeGroup childGroup)
            {
                this.collectGroupSheets(childGroup, out);
            }
        }
    }

    private UIKeyframeSheet createKeyframeSheet(KeyframeChannel<?> channel, CurveClipTrackCatalog.Context context, Classification classification)
    {
        int sheetColor = CurveClipTrackCatalog.getTrackColor(channel.getId(), classification);
        IKey label = CurveClipTrackCatalog.getTrackTitle(channel.getId(), context);
        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), label, sheetColor, false, channel, null);

        sheet.icon(CurveClipTrackCatalog.getTrackIcon(classification));

        return sheet;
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

    private void removeCurveKey(String key, List<String> existing)
    {
        if (CurveClip.CHROMA_SKY.equals(key))
        {
            List<String> chromaIds = List.of(
                CurveClip.CHROMA_SKY_ENABLED,
                CurveClip.CHROMA_SKY_COLOR,
                CurveClip.CHROMA_SKY_TERRAIN,
                CurveClip.CHROMA_SKY_CLOUDS,
                CurveClip.CHROMA_SKY_BILLBOARD
            );

            BaseValue.edit(this.clip, (clip) ->
            {
                for (String id : chromaIds)
                {
                    KeyframeChannel<?> channel = (KeyframeChannel<?>) clip.channels.get(id);

                    if (channel != null)
                    {
                        clip.channels.removeChannel(channel);
                    }
                }
            });

            existing.removeAll(chromaIds);

            return;
        }

        String rawOption = ShaderCurveCatalog.isShaderChannel(key) ? ShaderCurveCatalog.stripShaderPrefix(key) : null;

        BaseValue.edit(this.clip, (clip) ->
        {
            KeyframeChannel<?> channel = (KeyframeChannel<?>) clip.channels.get(key);

            if (channel != null)
            {
                clip.channels.removeChannel(channel);
            }

            if (rawOption != null)
            {
                KeyframeChannel<?> rawChannel = (KeyframeChannel<?>) clip.channels.get(rawOption);

                if (rawChannel != null)
                {
                    clip.channels.removeChannel(rawChannel);
                }
            }
        });

        existing.remove(key);

        if (rawOption != null)
        {
            existing.remove(rawOption);
        }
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

        CurveClipTrackCatalog.Context catalogContext = CurveClipTrackCatalog.Context.capture();
        List<ChannelEntry> entries = new ArrayList<>();

        for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
        {
            Classification classification = CurveClipTrackCatalog.classify(channel.getId(), catalogContext);
            String displayName = CurveClipTrackCatalog.getTrackTitle(channel.getId(), catalogContext).get();

            entries.add(new ChannelEntry(channel, classification, displayName));
        }

        entries.sort((a, b) ->
        {
            int catCmp = Integer.compare(
                ShaderCurveCatalog.getCategoryOrderIndex(a.classification.category),
                ShaderCurveCatalog.getCategoryOrderIndex(b.classification.category)
            );

            if (catCmp != 0)
            {
                return catCmp;
            }

            int subA = a.classification.subcategory == null ? -1 : a.classification.subcategory.order;
            int subB = b.classification.subcategory == null ? -1 : b.classification.subcategory.order;
            int subCmp = Integer.compare(subA, subB);

            if (subCmp != 0)
            {
                return subCmp;
            }

            int fixedCmp = Integer.compare(
                ShaderCurveCatalog.getChannelOrderWithinGroup(a.channel.getId()),
                ShaderCurveCatalog.getChannelOrderWithinGroup(b.channel.getId())
            );

            if (fixedCmp != 0)
            {
                return fixedCmp;
            }

            return a.displayName.compareToIgnoreCase(b.displayName);
        });

        for (ChannelEntry entry : entries)
        {
            this.keyframes.view.addSheet(this.createKeyframeSheet(entry.channel, catalogContext, entry.classification));
        }

        this.keyframes.view.organizeTracks();
    }

    private static final class ChannelEntry
    {
        final KeyframeChannel<?> channel;
        final Classification classification;
        final String displayName;

        ChannelEntry(KeyframeChannel<?> channel, Classification classification, String displayName)
        {
            this.channel = channel;
            this.classification = classification;
            this.displayName = displayName == null ? "" : displayName;
        }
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
