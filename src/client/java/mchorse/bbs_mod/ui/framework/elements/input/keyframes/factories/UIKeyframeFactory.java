package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.camera.clips.hud.BossBarContent;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.IKeyframeShapeRenderer;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.KeyframeShapeRenderers;
import mchorse.bbs_mod.ui.framework.tooltips.InterpolationTooltip;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashMap;
import java.util.Map;

public abstract class UIKeyframeFactory <T> extends UIElement
{
    private static final Map<IKeyframeFactory, IUIKeyframeFactoryFactory> FACTORIES = new HashMap<>();
    private static final Map<String, IUIKeyframeFactoryFactory> PROPERTIES = new HashMap<>();
    private static final Map<IKeyframeFactory, Integer> SCROLLS = new HashMap<>();

    public UIScrollView scroll;
    public UITrackpad tick;
    public UITrackpad duration;
    public UIIcon interp;

    public UIIcon shape;
    public UIColor color;

    protected Keyframe<T> keyframe;
    protected UIKeyframes editor;

    public static void setup()
    {
        register(KeyframeFactories.ANCHOR, UIAnchorKeyframeFactory::new);
        register(KeyframeFactories.ACTOR_LINK, UIActorLinkKeyframeFactory::new);
        register(KeyframeFactories.MOUNT_LINK, UIMountLinkKeyframeFactory::new);
        register(KeyframeFactories.BOOLEAN, UIBooleanKeyframeFactory::new);
        register(KeyframeFactories.COLOR, UIColorKeyframeFactory::new);
        register(KeyframeFactories.FLOAT, UIFloatKeyframeFactory::new);
        register(KeyframeFactories.DOUBLE, UIDoubleKeyframeFactory::new);
        register(KeyframeFactories.INTEGER, UIIntegerKeyframeFactory::new);
        register(KeyframeFactories.LONG, UILongKeyframeFactory::new);
        register(KeyframeFactories.LINK, UILinkKeyframeFactory::new);
        register(KeyframeFactories.POSE, UIPoseKeyframeFactory::new);
        register(KeyframeFactories.POSE_TRANSFORM, UIPoseTransformKeyframeFactory::new);
        register(KeyframeFactories.STRING, UIStringKeyframeFactory::new);
        register(KeyframeFactories.NBT_VALUE, UINbtTrackValueKeyframeFactory::new);
        register(KeyframeFactories.FORMULA, UIFormulaKeyframeFactory::new);
        register(KeyframeFactories.TRANSFORM, UITransformKeyframeFactory::new);
        register(KeyframeFactories.VECTOR3F, UIVector3fKeyframeFactory::new);
        register(KeyframeFactories.VECTOR3F_SCALE, UIVector3fKeyframeFactory::new);
        register(KeyframeFactories.VECTOR4F, UIVector4fKeyframeFactory::new);
        register(KeyframeFactories.CURSOR_CROP, UICursorCropKeyframeFactory::new);
        register(KeyframeFactories.BLOCK_STATE, UIBlockStateKeyframeFactory::new);
        register(KeyframeFactories.ITEM_STACK, UIItemStackKeyframeFactory::new);
        register(KeyframeFactories.ITEM_SNAPSHOT, UIItemSnapshotKeyframeFactory::new);
        register(KeyframeFactories.BLOCK_SNAPSHOT, UIBlockSnapshotKeyframeFactory::new);
        register(KeyframeFactories.PARTICLE_SNAPSHOT, UIParticleSnapshotKeyframeFactory::new);
        register(KeyframeFactories.POV_CHAT_HISTORY, UIPovChatHistoryKeyframeFactory::new);
        register(KeyframeFactories.POV_CHAT_SUGGESTIONS, UIPovChatSuggestionsKeyframeFactory::new);
        register(KeyframeFactories.POV_TEXT, UIPovTextKeyframeFactory::new);
        register(KeyframeFactories.ACTIONS_CONFIG, UIActionsConfigKeyframeFactory::new);
        register(KeyframeFactories.ACTIONS_OVERLAY, UIActionsOverlayKeyframeFactory::new);
        register(KeyframeFactories.SHAPE_KEYS, UIShapeKeysKeyframeFactory::new);
        register(KeyframeFactories.PARTICLE_SETTINGS, UIParticleSettingsKeyframeFactory::new);
        register(KeyframeFactories.IK, UIIKKeyframeFactory::new);
        register(KeyframeFactories.IK_REACH, UIIKReachKeyframeFactory::new);
        register(KeyframeFactories.PHYSICS, UIPhysicsKeyframeFactory::new);
        register(KeyframeFactories.BONE_CONSTRAINTS, UIBoneConstraintsKeyframeFactory::new);
        register(KeyframeFactories.WIND, UIWindKeyframeFactory::new);
        register(KeyframeFactories.FRAMEBUFFER_RESOLUTION, UIFramebufferResolutionKeyframeFactory::new);
        register(KeyframeFactories.FRAMEBUFFER_VIEW_EXTENT, UIFramebufferViewExtentKeyframeFactory::new);

        /* The colour track of a form carries the no shading flag. */
        registerProperty("mobNbt", UINbtTextKeyframeFactory::new);
        registerProperty("color", UIKeyframeFactory::createFormColor);
        registerProperty(PathPointTracks.CHANNEL, UIPathPointKeyframeFactory::create);
        registerProperty("model", UIKeyframeFactory::createModel);
        registerProperty("item_pose", UIKeyframeFactory::createItemPose);
        registerProperty("active_hand", UIKeyframeFactory::createActiveHand);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeFactory createFormColor(Keyframe keyframe, UIKeyframes editor)
    {
        if (keyframe.getFactory() != KeyframeFactories.COLOR)
        {
            return null;
        }

        /* Only the colour of a form carries the no shading flag, not a colour that is inside it */
        UIKeyframeSheet sheet = editor == null || editor.getGraph() == null ? null : editor.getGraph().getSheet(keyframe);

        return sheet != null && !FormProperties.isColorTrack(sheet.id) ? null : new UIFormColorKeyframeFactory(keyframe, editor);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeFactory createModel(Keyframe keyframe, UIKeyframes editor)
    {
        return keyframe.getFactory() == KeyframeFactories.STRING ? new UIModelKeyframeFactory(keyframe, editor) : null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeFactory createItemPose(Keyframe keyframe, UIKeyframes editor)
    {
        return keyframe.getFactory() == KeyframeFactories.POSE ? new UIPovItemPoseKeyframeFactory(keyframe, editor) : null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeFactory createActiveHand(Keyframe keyframe, UIKeyframes editor)
    {
        return keyframe.getFactory() == KeyframeFactories.INTEGER ? new UIPovActiveHandKeyframeFactory(keyframe, editor) : null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeFactory createBossBarChoice(Keyframe keyframe, UIKeyframes editor)
    {
        return new UIBossBarChoiceKeyframeFactory(keyframe, editor);
    }

    public static <T> void register(IKeyframeFactory<T> clazz, IUIKeyframeFactoryFactory<T> factory)
    {
        FACTORIES.put(clazz, factory);
    }

    /**
     * The editor of the keyframes of a property, by its name. A property can have several: the last registered is asked first,
     * and when it declines a keyframe (returns {@code null}: another form's property of the same name) the one before it is asked.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T> void registerProperty(String property, IUIKeyframeFactoryFactory<T> factory)
    {
        IUIKeyframeFactoryFactory previous = PROPERTIES.get(property);

        if (previous == null)
        {
            PROPERTIES.put(property, factory);

            return;
        }

        PROPERTIES.put(property, (IUIKeyframeFactoryFactory) (keyframe, editor) ->
        {
            UIKeyframeFactory created = factory.create(keyframe, editor);

            return created != null ? created : previous.create(keyframe, editor);
        });
    }

    public static void saveScroll(UIKeyframeFactory editor)
    {
        if (editor != null)
        {
            SCROLLS.put(editor.keyframe.getFactory(), (int) editor.scroll.scroll.getScroll());
        }
    }

    /**
     * The target and attachment tracks of a tracker clip pick an actor or a bone from a menu instead
     * of taking a typed value, so they get their own editors.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeFactory createTrackerPanel(Keyframe keyframe, UIKeyframes editor)
    {
        BaseValue parent = keyframe.getParent();

        while (parent != null && !(parent instanceof TrackerClip))
        {
            parent = parent.getParent();
        }

        if (parent == null || editor == null || editor.getGraph() == null)
        {
            return null;
        }

        UIKeyframeSheet sheet = editor.getGraph().getSheet(keyframe);

        if (sheet == null)
        {
            return null;
        }

        if (keyframe.getFactory() == KeyframeFactories.DOUBLE && "target".equals(sheet.id))
        {
            return new UITrackerTargetKeyframeFactory(keyframe, editor);
        }

        if (keyframe.getFactory() == KeyframeFactories.STRING && "attachment".equals(sheet.id))
        {
            return new UITrackerAttachmentKeyframeFactory(keyframe, editor);
        }

        return null;
    }

    public static <T> UIKeyframeFactory createPanel(Keyframe<T> keyframe, UIKeyframes editor)
    {
        UIKeyframeFactory tracker = createTrackerPanel(keyframe, editor);

        if (tracker != null)
        {
            tracker.scroll.scroll.setScroll(SCROLLS.getOrDefault(keyframe.getFactory(), 0));

            return tracker;
        }

        IUIKeyframeFactoryFactory<T> factory = getPropertyFactory(keyframe, editor);

        if (factory == null)
        {
            factory = FACTORIES.get(keyframe.getFactory());
        }

        UIKeyframeFactory uiEditor = factory == null ? null : factory.create(keyframe, editor);

        /* A property factory may decline a keyframe of another type that shares the property name. */
        if (uiEditor == null && FACTORIES.get(keyframe.getFactory()) != null)
        {
            uiEditor = FACTORIES.get(keyframe.getFactory()).create(keyframe, editor);
        }

        if (uiEditor != null)
        {
            uiEditor.scroll.scroll.setScroll(SCROLLS.getOrDefault(keyframe.getFactory(), 0));
        }

        return uiEditor;
    }

    private static <T> IUIKeyframeFactoryFactory<T> getPropertyFactory(Keyframe<T> keyframe, UIKeyframes editor)
    {
        IUIKeyframeGraph graph = editor == null ? null : editor.getGraph();
        UIKeyframeSheet sheet = graph == null ? null : graph.getSheet(keyframe);

        if (sheet == null || sheet.isBoneTrack)
        {
            return null;
        }

        if (sheet.channel.getFactory() == KeyframeFactories.DOUBLE
            && sheet.channel.getParent() instanceof HudProperty<?> property && property.getParent() instanceof BossBarContent
            && (property.getId().equals("palette") || property.getId().equals("style")))
        {
            return UIKeyframeFactory::createBossBarChoice;
        }

        boolean handSlot = sheet.channel.getParent() instanceof PovHandTracks && switch (sheet.channel.getId())
        {
            case "item_pose", "active_hand", "model" -> true;
            default -> false;
        };
        if (sheet.property == null && !handSlot) return null;

        return PROPERTIES.get(StringUtils.fileName(sheet.channel.getId()));
    }

    public UIKeyframeFactory(Keyframe<T> keyframe, UIKeyframes editor)
    {
        this.keyframe = keyframe;
        this.editor = editor;

        this.scroll = UI.scrollView(UIConstants.MARGIN, Math.max(UIConstants.SCROLL_PADDING, 4));
        this.scroll.scroll.cancelScrolling();
        this.scroll.full(this);

        this.tick = new UITrackpad(this::setTick);
        this.tick.tooltip(UIKeys.KEYFRAMES_TICK);
        this.tick.getEvents().register(UITrackpadDragStartEvent.class, (e) -> this.editor.cacheKeyframes());
        this.tick.getEvents().register(UITrackpadDragEndEvent.class, (e) -> this.editor.submitKeyframes());
        this.duration = new UITrackpad((v) -> this.setDuration(v.floatValue()));
        this.duration.limit(0, Float.MAX_VALUE).tooltip(UIKeys.KEYFRAMES_FORCED_DURATION);
        this.interp = new UIIcon(Icons.GRAPH, (b) ->
        {
            Interpolation interp = new Interpolation("interp", this.keyframe.getInterpolation().getMap());

            interp.copy(this.keyframe.getInterpolation());
            UIInterpolationContextMenu menu = new UIInterpolationContextMenu(interp);

            this.getContext().replaceContextMenu(menu.callback(() ->
            {
                this.editor.getGraph().setInterpolation(interp);
                this.editor.triggerChange();
            }));
        });
        this.interp.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.interp.tooltip(new InterpolationTooltip(0F, 0.5F, () -> this.keyframe.getInterpolation()));
        this.interp.keys().register(Keys.KEYFRAMES_INTERP, this.interp::clickItself).category(UIKeys.KEYFRAMES_KEYS_CATEGORY);

        this.color = new UIColor((c) ->
        {
            for (UIKeyframeSheet sheet : this.editor.getGraph().getSheets())
            {
                for (Keyframe kf : sheet.selection.getSelected()) kf.setColor(new Color().set(c));
            }
        });
        this.color.setColor(keyframe.getColor() == null ? 0 : keyframe.getColor().getRGBColor());
        this.color.tooltip(UIKeys.KEYFRAMES_CHANGE_COLOR);
        this.color.context((menu) ->
        {
            menu.action(Icons.COLOR, UIKeys.KEYFRAMES_RESET_COLOR, () ->
            {
                for (UIKeyframeSheet sheet : this.editor.getGraph().getSheets())
                {
                    for (Keyframe kf : sheet.selection.getSelected()) kf.setColor(null);
                }

                this.color.setColor(0);
            });
        });

        this.shape = new UIIcon(Icons.SHAPES, (b) ->
        {
            KeyframeShape currentShape = keyframe.getShape() == null ? KeyframeShape.SQUARE : keyframe.getShape();

            this.getContext().replaceContextMenu((menu) ->
            {
                for (KeyframeShape shape : KeyframeShape.values())
                {
                    IKeyframeShapeRenderer shapeRenderer = KeyframeShapeRenderers.SHAPES.get(shape);

                    menu.action(shapeRenderer.getIcon(), shapeRenderer.getLabel(), shape == currentShape, () ->
                    {
                        for (UIKeyframeSheet sheet : this.editor.getGraph().getSheets())
                        {
                            for (Keyframe kf : sheet.selection.getSelected())
                            {
                                kf.setShape(shape);
                            }
                        }
                    });
                }
            });
        });
        this.shape.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.shape.tooltip(UIKeys.KEYFRAMES_CHANGE_SHAPE);

        this.scroll.add(UI.column(0, 0, 0,
            UI.row(UIConstants.MARGIN, 0, 0, this.interp, this.tick, this.duration),
            UI.row(UIConstants.MARGIN, 0, 0, this.shape, this.color).marginTop(UIConstants.SECTION_GAP)
        ));

        this.add(this.scroll);

        /* Fill data */
        this.tick.setValue(TimeUtils.toTime(keyframe.getTick()));
        this.duration.setValue(TimeUtils.toTime(keyframe.getDuration()));
    }

    public Keyframe<T> getKeyframe()
    {
        return this.keyframe;
    }

    public void setTick(double tick)
    {
        double time = TimeUtils.fromTime(tick);

        this.editor.getGraph().setTick((float) time, false);
    }

    public void setDuration(float value)
    {
        this.editor.getGraph().setDuration(value);
    }

    public void setValue(Object value)
    {
        this.editor.getGraph().setValue(value, true);
    }

    public void update()
    {
        this.tick.setValue(TimeUtils.toTime(this.keyframe.getTick()));
    }

    public static interface IUIKeyframeFactoryFactory <T>
    {
        public UIKeyframeFactory<T> create(Keyframe<T> keyframe, UIKeyframes editor);
    }
}
