package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.value.ValueGamepadBinding;
import mchorse.bbs_mod.settings.value.ValueGamepadDevice;
import mchorse.bbs_mod.settings.value.ValueKeyCombo;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.IIconToolbarValue;
import mchorse.bbs_mod.settings.values.ui.ValueFormEditorGizmoToolbar;
import mchorse.bbs_mod.settings.values.ui.ValueGizmoToolbar;
import mchorse.bbs_mod.settings.values.ui.ValueIKDebug;
import mchorse.bbs_mod.settings.values.ui.ValueLanguage;
import mchorse.bbs_mod.settings.values.ui.ValueModelDebug;
import mchorse.bbs_mod.settings.values.ui.ValuePhysicsDebug;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;
import mchorse.bbs_mod.settings.values.ui.ValueViewportToolbar;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.GizmoToolbarButtons;
import mchorse.bbs_mod.ui.film.ViewportToolbarButtons;
import mchorse.bbs_mod.ui.film.converter.UICml2MigrationOverlay;
import mchorse.bbs_mod.ui.forms.editors.FormEditorGizmoToolbarButtons;
import mchorse.bbs_mod.ui.forms.editors.utils.UIDebugOverlayContextMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UIRemovedEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIKeybind;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.IKeyframeShapeRenderer;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.KeyframeShapeRenderers;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIFontOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.framework.input.GamepadBindings;
import mchorse.bbs_mod.ui.framework.input.GamepadSettings;
import mchorse.bbs_mod.ui.utils.ClientFFmpegDownloader;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.OS;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public class UIValueMap
{
    private static final int CONTROL_WIDTH = 90;
    private static final int SLIDER_WIDTH = 130;

    private static Map<Class<? extends BaseValue>, IUIValueFactory<? extends BaseValue>> factories = new HashMap<>();

    /** Some actions only live in the toolbar menus, so hiding the toolbars asks first; closing the dialog keeps them. */
    private static void warnHiddenToolbar(ValueBoolean value, UIToggle toggle)
    {
        if (toggle.getValue())
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(UIKeys.CONFIG_TIMELINE_TOOLBAR_TITLE, UIKeys.CONFIG_TIMELINE_TOOLBAR_WARNING, (confirmed) ->
        {
            if (!confirmed)
            {
                value.set(true);
                toggle.setValue(true);
            }
        });

        UIOverlay.addOverlay(toggle.getContext(), panel);
    }

    /** The order editor of a bar of icons, the same one its overlay shows. */
    private static List<UIElement> toolbarOrderUI(BaseValue value, IIconToolbarValue toolbar, Function<String, Icon> icons, Function<String, IKey> tooltips)
    {
        UIIconToolbarOrderEditor editor = new UIIconToolbarOrderEditor(toolbar, icons, tooltips, null);

        editor.w(1F);

        /* On the row of its label, like the other options; what does not fit scrolls sideways */
        return Arrays.asList(UIValueFactory.column(editor, value));
    }

    public static void setup()
    {
        register(ValueIKDebug.class, (value, ui) -> debugOverlayUI(value));
        register(ValuePhysicsDebug.class, (value, ui) -> debugOverlayUI(value));

        register(ValueGizmoToolbar.class, (value, ui) -> toolbarOrderUI(value, value, GizmoToolbarButtons::getIcon, GizmoToolbarButtons::getTooltip));
        register(ValueFormEditorGizmoToolbar.class, (value, ui) -> toolbarOrderUI(value, value, FormEditorGizmoToolbarButtons::getIcon, FormEditorGizmoToolbarButtons::getTooltip));

        register(ValueViewportToolbar.class, (value, ui) -> toolbarOrderUI(value, value, ViewportToolbarButtons::getIcon, ViewportToolbarButtons::getTooltip));

        register(ValueBoolean.class, (value, ui) ->
        {
            UIToggle toggle = UIValueFactory.booleanUI(value, value == BBSSettings.editorTimelineToolbar
                ? (element) -> warnHiddenToolbar(value, element)
                : null);
            toggle.resetFlex();
            return Arrays.asList(toggle);
        });

        register(ValueDouble.class, (value, ui) ->
        {
            UITrackpad trackpad = UIValueFactory.doubleUI(value, null);

            /* Sliders carry a value box beside their track, so they need the extra room */
            trackpad.w(trackpad.isSlider() ? SLIDER_WIDTH : CONTROL_WIDTH);

            return Arrays.asList(UIValueFactory.column(trackpad, value));
        });

        register(ValueFloat.class, (value, ui) ->
        {
            UITrackpad trackpad = UIValueFactory.floatUI(value, null);

            if (value == BBSSettings.userIntefaceScale)
            {
                trackpad.sliderStep(1D);
            }

            /* Sliders carry a value box beside their track, so they need the extra room */
            trackpad.w(trackpad.isSlider() ? SLIDER_WIDTH : CONTROL_WIDTH);

            return Arrays.asList(UIValueFactory.column(trackpad, value));
        });

        register(ValueInt.class, (value, ui) ->
        {
            if (value == GamepadSettings.buttonStyle)
            {
                return Arrays.asList(UIValueFactory.column(GamepadBindings.createStyleDropdown(value), value));
            }

            if (value == BBSSettings.modelPreviewMode)
            {
                UIDropdown button = new UIDropdown(null);
                button.addLabel(UIKeys.CONFIG_MODEL_PREVIEW_CLASSIC);
                button.addLabel(UIKeys.CONFIG_MODEL_PREVIEW_FROZEN);
                button.addLabel(UIKeys.CONFIG_MODEL_PREVIEW_OPTIMIZED);
                button.callback = (b) -> value.set(button.getValue());
                button.setValue(value.get());
                button.w(CONTROL_WIDTH);

                return Arrays.asList(UIValueFactory.column(button, value));
            }

            if (value == BBSSettings.editorPreviewSizeMode)
            {
                UICirculate button = new UIDropdown(null);
                button.addLabel(UIKeys.CONFIG_EDITOR_PREVIEW_MODE_EXPORT);
                button.addLabel(UIKeys.CONFIG_EDITOR_PREVIEW_MODE_CUSTOM);
                button.addLabel(UIKeys.CONFIG_EDITOR_PREVIEW_MODE_AUTO);
                button.callback = (b) ->
                {
                    value.set(button.getValue());

                    if (ui instanceof UISettingsOverlayPanel panel)
                    {
                        panel.refresh();
                    }
                };
                button.setValue(value.get());
                button.w(90);

                return Arrays.asList(UIValueFactory.column(button, value));
            }

            if (value.getSubtype() == ValueInt.Subtype.COLOR || value.getSubtype() == ValueInt.Subtype.COLOR_ALPHA)
            {
                UIColor color = UIValueFactory.colorUI(value, null);

                color.w(90);

                return Arrays.asList(UIValueFactory.column(color, value));
            }
            else if (value == BBSSettings.keyframeDefaultShape)
            {
                UIIcon button = new UIIcon(() ->
                {
                    IKeyframeShapeRenderer r = KeyframeShapeRenderers.SHAPES.get(shapeAt(value.get()));

                    return r != null ? r.getIcon() : Icons.SHAPES;
                }, (b) -> b.getContext().replaceContextMenu((menu) ->
                {
                    KeyframeShape current = shapeAt(value.get());

                    for (KeyframeShape shape : KeyframeShape.values())
                    {
                        IKeyframeShapeRenderer renderer = KeyframeShapeRenderers.SHAPES.get(shape);

                        if (renderer == null)
                        {
                            continue;
                        }

                        menu.action(renderer.getIcon(), renderer.getLabel(), shape == current, () -> value.set(shape.ordinal()));
                    }
                }));
                button.tooltip(shapeButtonLabel(value.get()));

                return Arrays.asList(UIValueFactory.column(button, value));
            }
            else if (value.getSubtype() == ValueInt.Subtype.MODES)
            {
                UICirculate button = new UIDropdown(null);

                for (IKey key : value.getLabels())
                {
                    button.addLabel(key);
                }

                button.callback = (b) -> value.set(button.getValue());
                button.setValue(value.get());
                button.w(90);

                return Arrays.asList(UIValueFactory.column(button, value));
            }

            UITrackpad trackpad = UIValueFactory.intUI(value, null);

            /* Sliders carry a value box beside their track, so they need the extra room */
            trackpad.w(trackpad.isSlider() ? SLIDER_WIDTH : CONTROL_WIDTH);

            return Arrays.asList(UIValueFactory.column(trackpad, value));
        });

        register(ValueGamepadBinding.class, (value, ui) -> Arrays.asList(GamepadBindings.createRow(value)));

        register(ValueGamepadDevice.class, (value, ui) -> Arrays.asList(UIValueFactory.column(GamepadBindings.createDeviceButton(value), value)));

        register(ValueLanguage.class, (value, ui) ->
        {
            UILanguageDropdown dropdown = new UILanguageDropdown(null);

            dropdown.callback = (b) -> value.set(dropdown.getSelectedLanguage());
            dropdown.selectLanguage(value.get());
            dropdown.w(CONTROL_WIDTH);

            UIText credits = new UIText().text(UIKeys.LANGUAGE_CREDITS).updates();

            return Arrays.asList(UIValueFactory.column(dropdown, value), credits.marginBottom(8));
        });

        register(ValueLink.class, (value, ui) ->
        {
            UIButton pick = new UIButton(UIKeys.TEXTURE_PICK_TEXTURE, (button) ->
            {
                UITexturePicker.open(ui.getContext(), value.get(), value::set);
            });

            pick.w(90);

            return Arrays.asList(UIValueFactory.column(pick, value));
        });

        register(ValueString.class, (value, ui) ->
        {
            if (value == BBSMod.getStorageConnection().library)
            {
                return StorageSettingsUI.path(value);
            }

            if (value == BBSSettings.editorCml2Migration)
            {
                UIButton open = new UIButton(UIKeys.CML2_MIGRATION_OPEN, (button) ->
                {
                    UIContext context = button.getContext();

                    if (context != null)
                    {
                        UIOverlay.addOverlay(context, new UICml2MigrationOverlay(), UICml2MigrationOverlay.WIDTH, UICml2MigrationOverlay.HEIGHT);
                    }
                });

                open.w(120);

                return Arrays.asList(UIValueFactory.column(open, value));
            }

            if (value == BBSSettings.uiFont)
            {
                UIButton pick = new UIButton(UIFontOverlayPanel.labelFor(BBSSettings.uiFont.get()), (button) ->
                {
                    UIContext context = button.getContext();

                    if (context != null)
                    {
                        UIFontOverlayPanel.open(context, BBSSettings.uiFont.get(), (selected) ->
                        {
                            BBSSettings.uiFont.set(selected == null ? "" : selected);
                            button.label = UIFontOverlayPanel.labelFor(selected);
                        });
                    }
                });

                pick.w(120);

                return Arrays.asList(UIValueFactory.column(pick, value));
            }

            UITextbox textbox = UIValueFactory.stringUI(value, null);

            textbox.w(90);

            if (value == BBSSettings.videoEncoderPath && OS.CURRENT == OS.WINDOWS)
            {
                textbox.context((menu) ->
                {
                    menu.action(Icons.SEARCH, UIKeys.GENERAL_FFMPEG_FIND, () ->
                    {
                        textbox.getContext().replaceContextMenu((submenu) ->
                        {
                            File[] files = File.listRoots();
                            File file = files.length == 0 ? new File("C:\\") : files[0];
                            Optional<Path> ffmpeg = FFMpegUtils.findFFMpeg(file.toPath());

                            if (ffmpeg.isPresent())
                            {
                                Path path = ffmpeg.get();
                                String pathString = path.toAbsolutePath().toString();

                                submenu.action(Icons.VIDEO_CAMERA, IKey.constant(pathString), () ->
                                {
                                    textbox.setText(pathString);
                                    value.set(pathString);
                                });
                            }
                        });
                    });
                });
            }

            if (value == BBSSettings.videoEncoderPath)
            {
                ClientFFmpegDownloader downloader = new ClientFFmpegDownloader();
                UIIcon browse = new UIIcon(Icons.FOLDER, (button) ->
                {
                    button.setEnabled(false);
                    NativeFolderPicker.selectFile(UIKeys.GENERAL_FFMPEG_FIND, new File(value.get()), (selected) ->
                    {
                        button.setEnabled(true);

                        if (selected != null)
                        {
                            value.set(selected.getAbsolutePath());
                            textbox.setText(value.get());
                        }
                    });
                });
                browse.tooltip(UIKeys.GENERAL_FFMPEG_FIND);

                UIIcon download = new UIIcon(Icons.DOWNLOAD, (button) ->
                {
                    if (downloader.isRunning())
                    {
                        downloader.cancel();

                        return;
                    }

                    browse.setEnabled(false);
                    UIContext context = textbox.getContext();

                    if (context != null)
                    {
                        context.notifyOrUpdate(UIKeys.WELCOME_FFMPEG_FETCHING, Colors.BLUE);
                    }

                    downloader.start(new ClientFFmpegDownloader.Listener()
                    {
                        @Override
                        public void onProgress(IKey status, float progress)
                        {
                            if (context != null)
                            {
                                context.notifyOrUpdate(status, Colors.BLUE);
                            }
                        }

                        @Override
                        public void onSuccess(Path installedPath)
                        {
                            browse.setEnabled(true);
                            textbox.setText(value.get());

                            if (context != null)
                            {
                                context.notifySuccess(UIKeys.GENERAL_FFMPEG_DOWNLOAD_SUCCESS);
                            }
                        }

                        @Override
                        public void onError(IKey error)
                        {
                            browse.setEnabled(true);

                            if (context != null)
                            {
                                context.notifyError(error);
                            }
                        }

                        @Override
                        public void onCancelled()
                        {
                            browse.setEnabled(true);
                        }
                    });
                });
                download.tooltip(UIKeys.GENERAL_FFMPEG_DOWNLOAD);

                return Arrays.asList(UI.labelRow(UIValueFactory.label(value), 40, UI.row(0, download, browse)),
                    UIValueFactory.commetTooltip(textbox.w(0), value));
            }

            return Arrays.asList(UIValueFactory.column(textbox, value));
        });

        register(ValueKeyCombo.class, (value, ui) ->
        {
            UILabel label = UI.label(value.get().label, 0).labelAnchor(0, 0.5F);
            UIKeybind keybind = new UIKeybind(value::set).mouse().escape();

            keybind.setKeyCombo(value.get());
            keybind.w(100);

            return Arrays.asList(UI.row(label, keybind).tooltip(value.get().label));
        });

        register(ValueVideoSettings.class, (value, ui) ->
        {
            return Arrays.asList(new UIVideoSettingsEditor(value));
        });
    }

    /** Same controls as the debug row of the IK and physics form panels. */
    private static List<UIElement> debugOverlayUI(ValueModelDebug value)
    {
        UIToggle toggle = new UIToggle(L10n.lang(UIValueFactory.getValueLabelKey(value)), value.enabled.get(), (b) -> value.enabled.set(b.getValue()));
        UIIcon gear = new UIIcon(Icons.GEAR, (b) ->
        {
            UIDebugOverlayContextMenu menu = new UIDebugOverlayContextMenu(value);

            /* The menu can flip the enabled flag too */
            menu.getEvents().register(UIRemovedEvent.class, (e) -> toggle.setValue(value.enabled.get()));
            b.getContext().replaceContextMenu(menu);
        });

        gear.tooltip(UIKeys.MODEL_DEBUG_CONFIGURE);
        gear.wh(20, 20);

        UIElement row = new UIElement();

        row.row(0).preferred(0).height(20);
        row.add(toggle, gear);

        return Arrays.asList(UIValueFactory.commetTooltip(row, value));
    }

    private static KeyframeShape shapeAt(int ordinal)
    {
        KeyframeShape[] values = KeyframeShape.values();

        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : KeyframeShape.SQUARE;
    }

    private static IKey shapeButtonLabel(int ordinal)
    {
        IKeyframeShapeRenderer renderer = KeyframeShapeRenderers.SHAPES.get(shapeAt(ordinal));

        return renderer != null ? renderer.getLabel() : UIKeys.KEYFRAMES_SHAPES_SQUARE;
    }

    public static <T extends BaseValue> void register(Class<T> clazz, IUIValueFactory<T> factory)
    {
        factories.put(clazz, factory);
    }

    public static <T extends BaseValue> List<UIElement> create(T value, UIElement element)
    {
        IUIValueFactory<T> factory = (IUIValueFactory<T>) factories.get(value.getClass());

        return factory == null ? Collections.emptyList() : factory.create(value, element);
    }

    public static interface IUIValueFactory <T extends BaseValue>
    {
        public List<UIElement> create(T value, UIElement element);
    }
}
