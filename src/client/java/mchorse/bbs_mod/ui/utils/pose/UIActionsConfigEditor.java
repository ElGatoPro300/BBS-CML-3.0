package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.Collection;
import java.util.function.Consumer;

public class UIActionsConfigEditor extends UIElement
{
    public UIStringList actions;
    public UISearchList<String> animations;
    public UIToggle loop;
    public UITrackpad speed;
    public UITrackpad fade;
    public UITrackpad tick;

    public UISection actionsSection;
    public UISection configSection;

    public final UITrackpad fadeOut;
    public final UIToggle smooth;
    public final UIToggle interruptible;
    public final UITrackpad priority;
    public final UITextbox syncGroup;
    public final UITextbox bones;
    public Consumer<String> selection;
    private ActionsConfig defaults = new ActionsConfig();
    private String selected;
    private ActionsConfig configs;
    private ActionConfig config;
    private Runnable preCallback;
    private Runnable postCallback;

    public UIActionsConfigEditor(Runnable preCallback, Runnable postCallback)
    {
        this.preCallback = preCallback;
        this.postCallback = postCallback;

        this.actions = new UIStringList((l) -> this.pickAction(l.get(0), false));
        this.actions.scroll.cancelScrolling();
        this.actions.background().h(112);

        this.animations = new UISearchList<>(new UIStringList((l) ->
        {
            this.callback(this.preCallback);
            this.config.name = this.animations.list.getIndex() == 0 ? "" : l.get(0);
            this.callback(this.postCallback);
        }));
        this.animations.list.cancelScrollEdge();
        this.animations.label(UIKeys.GENERAL_SEARCH).list.background();
        this.animations.h(112);
        this.loop = new UIToggle(UIKeys.FORMS_EDITORS_ACTIONS_LOOPS, (b) ->
        {
            this.callback(this.preCallback);
            this.config.loop = b.getValue();
            this.callback(this.postCallback);
        });
        this.speed = new UITrackpad((v) ->
        {
            this.callback(this.preCallback);
            this.config.speed = v.floatValue();
            this.callback(this.postCallback);
        });
        this.fade = new UITrackpad((v) ->
        {
            this.callback(this.preCallback);
            this.config.fade = v.floatValue();
            this.callback(this.postCallback);
        });
        this.fade.limit(0);
        this.tick = new UITrackpad((v) ->
        {
            this.callback(this.preCallback);
            this.config.tick = v.intValue();
            this.callback(this.postCallback);
        });
        this.tick.limit(0).integer();

        this.fadeOut = new UITrackpad(v -> this.edit(() -> this.config.fadeOut = v.floatValue()));
        this.fadeOut.limit(-1F);
        this.smooth = new UIToggle(UIKeys.ACTIONS_SMOOTH, b -> this.edit(() -> this.config.smooth = b.getValue()));
        this.interruptible = new UIToggle(UIKeys.ACTIONS_INTERRUPTIBLE, b -> this.edit(() -> this.config.interruptible = b.getValue()));
        this.priority = new UITrackpad(v -> this.edit(() -> this.config.priority = v.intValue()));
        this.priority.limit(-1F).integer();
        this.smooth.tooltip(UIKeys.ACTIONS_SMOOTH);
        this.interruptible.tooltip(UIKeys.ACTIONS_INTERRUPTIBLE);
        this.syncGroup = new UITextbox(v -> this.edit(() -> this.config.syncGroup = v));
        this.bones = new UITextbox(v -> this.edit(() -> this.config.bones = v));

        UISearchList<String> actionSearch = new UISearchList<>(this.actions);
        actionSearch.label(UIKeys.GENERAL_SEARCH).h(132);
        this.actionsSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_ACTIONS, actionSearch);

        UIElement configContent = UI.column(5, 0,
            new UIButton(UIKeys.VALUE_RESET, b -> this.resetAction()),
            this.animations,
            this.loop,
            UI.label(UIKeys.FORMS_EDITORS_ACTIONS_SPEED),
            this.speed,
            UI.label(UIKeys.FORMS_EDITORS_ACTIONS_FADE),
            this.fade,
            UI.label(UIKeys.FORMS_EDITORS_ACTIONS_TICK),
            this.tick,
            UI.label(UIKeys.ACTIONS_FADE_OUT).tooltip(UIKeys.ACTIONS_FADE_OUT), this.fadeOut,
            this.smooth, this.interruptible,
            UI.label(UIKeys.ACTIONS_PRIORITY).tooltip(UIKeys.ACTIONS_PRIORITY), this.priority,
            UI.label(UIKeys.ACTIONS_SYNC_GROUP).tooltip(UIKeys.ACTIONS_SYNC_GROUP), this.syncGroup,
            UI.label(UIKeys.ACTIONS_BONES).tooltip(UIKeys.ACTIONS_BONES), this.bones
        );
        this.configSection = new UISection(UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS, configContent);

        this.column().vertical().stretch();
        this.add(
            this.actionsSection,
            this.configSection.marginTop(4)
        );
    }

    public void resetAction()
    {
        if (this.configs == null || this.selected == null) return;
        this.callback(this.preCallback);
        this.configs.actions.remove(this.selected);
        this.callback(this.postCallback);
        this.pickAction(this.selected, true);
    }

    private void edit(Runnable edit)
    {
        this.callback(this.preCallback);
        edit.run();
        this.callback(this.postCallback);
    }

    private void callback(Runnable runnable)
    {
        if (runnable != null)
        {
            runnable.run();
            if (runnable == this.preCallback && this.config != null)
            {
                this.configs.actions.put(this.selected, this.config);
            }
        }
    }

    public void setConfigs(ActionsConfig configs, ModelForm form)
    {
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(form);
        ModelInstance model = renderer.getModel();

        renderer.ensureAnimator(0F);

        IAnimator animator = renderer.getAnimator();
        Collection<String> animations = model != null ? model.animations.animations.keySet() : null;
        Collection<String> actions = animator != null ? animator.getActions() : null;

        this.defaults = model == null ? new ActionsConfig() : model.actions;
        this.setConfigs(configs, animations, actions);
    }

    public void setConfigs(ActionsConfig configs, Collection<String> animations, Collection<String> actions)
    {
        this.configs = configs;

        this.animations.list.clear();
        this.actions.clear();

        if (animations != null)
        {
            this.animations.list.add(animations);
            this.animations.list.sort();
            this.animations.list.getList().add(0, UIKeys.GENERAL_NONE.get());
            this.animations.list.update();
        }

        if (actions != null)
        {
            this.actions.add(actions);
            this.actions.sort();

            this.pickAction(this.selected != null && actions.contains(this.selected) ? this.selected : "idle", true);
        }
    }

    private void pickAction(String key, boolean select)
    {
        this.selected = key;
        ActionsConfig config = this.configs;

        this.config = config.actions.get(key);

        if (this.config == null)
        {
            this.config = this.defaults.getConfig(key).copy();
        }

        this.animations.list.setCurrentScroll(this.config.name);

        if (this.animations.list.getIndex() == -1)
        {
            this.animations.list.setIndex(0);
        }

        this.loop.setValue(this.config.loop);
        this.speed.setValue(this.config.speed);
        this.fade.setValue(this.config.fade);
        this.tick.setValue(this.config.tick);
        this.fadeOut.setValue(this.config.fadeOut);
        this.smooth.setValue(this.config.smooth);
        this.interruptible.setValue(this.config.interruptible);
        this.priority.setValue(this.config.priority);
        this.syncGroup.setText(this.config.syncGroup);
        this.bones.setText(this.config.bones);
        if (this.selection != null) this.selection.accept(key);

        if (select)
        {
            this.actions.setCurrentScroll(key);
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putString("action", this.actions.getCurrentFirst());
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        this.pickAction(data.getString("action"), true);
    }
}
