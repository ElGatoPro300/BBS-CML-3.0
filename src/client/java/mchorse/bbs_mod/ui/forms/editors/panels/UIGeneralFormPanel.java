package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobSizes;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierPreviewControls;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIKeybind;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;

import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;

public class UIGeneralFormPanel extends UIFormPanel
{
    public UIKeybind hotkey;

    public UIToggle visible;
    public UIToggle animatable;
    public UIToggle boneTracks;
    
    public UITextbox trackName;
    public UIToggle lighting;
    public UIToggle lightFixed;
    public UITrackpad lightLevel;
    public UIToggle lightTruncate;
    public UIToggle shaderShadow;
    public UIToggle noShading;
    public UITrackpad uiScale;
    public UITextbox name;
    public UIPropTransform transform;

    public UIToggle hitbox;
    public UITrackpad hitboxWidth;
    public UITrackpad hitboxHeight;
    public UITrackpad hitboxSneakMultiplier;
    public UITrackpad hitboxEyeHeight;
    public UIButton hitboxFitMob;

    public UIToggle filmInvulnerable;
    public UITrackpad hp;
    public UITrackpad speed;
    public UITrackpad stepHeight;

    public UISection previewSection;
    public UIModifierPreviewControls previewControls;
    public UISection displaySection;
    private UIElement displayContent;
    private UIElement hitboxContent;
    public UISection transformSection;
    public UISection hitboxSection;
    public UISection statsSection;

    public UIGeneralFormPanel(UIForm editor)
    {
        super(editor);

        this.hotkey = new UIKeybind((combo) ->
        {
            this.form.hotkey.set(combo.keys.isEmpty() ? 0 : combo.keys.get(0));
        });
        this.hotkey.single().tooltip(UIKeys.FORMS_EDITORS_GENERAL_HOTKEY);

        this.visible = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_VISIBLE, (b) -> this.form.visible.set(b.getValue()));
        this.animatable = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_ANIMATABLE, (b) -> this.form.animatable.set(b.getValue()));
        this.animatable.tooltip(UIKeys.FORMS_EDITORS_GENERAL_ANIMATABLE_TOOLTIP);
        this.boneTracks = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_BONE_TRACKS, (b) ->
        {
            if (this.form instanceof ModelForm m) m.boneTracks.set(b.getValue());
        });
        this.boneTracks.tooltip(UIKeys.FORMS_EDITORS_GENERAL_BONE_TRACKS_TOOLTIP);
        this.trackName = new UITextbox(120, (t) -> this.form.trackName.set(t));
        this.trackName.tooltip(UIKeys.FORMS_EDITORS_GENERAL_TRACK_NAME_TOOLTIP);
        this.lighting = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_LIGHTING, (b) -> this.form.lighting.set(b.getValue() ? 1F : 0F));
        this.lighting.tooltip(UIKeys.FORMS_EDITORS_GENERAL_LIGHTING_TOOLTIP);
        this.lightFixed = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_LIGHT_FIXED, (b) ->
        {
            this.form.lightFixed.set(b.getValue());
            this.updateLightFields();
        });
        this.lightFixed.tooltip(UIKeys.FORMS_EDITORS_GENERAL_LIGHT_FIXED_TOOLTIP);
        this.lightLevel = new UITrackpad((v) -> this.form.lightLevel.set(v.floatValue()));
        this.lightLevel.limit(0D, 15D);
        this.lightLevel.tooltip(UIKeys.FORMS_EDITORS_GENERAL_LIGHT_LEVEL_TOOLTIP);
        this.lightTruncate = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_LIGHT_TRUNCATE, (b) ->
        {
            this.form.lightTruncate.set(b.getValue());
            this.updateLightFields();
        });
        this.lightTruncate.tooltip(UIKeys.FORMS_EDITORS_GENERAL_LIGHT_TRUNCATE_TOOLTIP);
        this.shaderShadow = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_SHADER_SHADOW, (b) -> this.form.shaderShadow.set(b.getValue()));
        this.noShading = new UIToggle(UIKeys.FORMS_EDITORS_NOSHADING_SHADERS, (b) -> this.form.noshadingOpacity.set(b.getValue()));
        this.noShading.tooltip(UIKeys.FORMS_EDITORS_COLOR_NOSHADING_OPACITY_TOOLTIP);
        this.uiScale = new UITrackpad((v) -> this.form.uiScale.set(v.floatValue()));
        this.uiScale.limit(0.01D, 100D);
        this.name = new UITextbox(120, (t) -> this.form.name.set(t));

        this.transform = new UIPropTransform().callbacks(() -> this.form.transform);
        this.transform.enableHotkeys().relative(this).x(0.5F).y(1F, -10).anchor(0.5F, 1F);

        this.hitbox = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_HITBOX, (b) ->
        {
            this.form.hitbox.set(b.getValue());
            this.hitboxFitMob.setEnabled(b.getValue());
        });
        this.hitboxFitMob = new UIButton(UIKeys.FORMS_EDITORS_GENERAL_HITBOX_FIT_MOB, (b) -> this.fitHitboxToMob());
        this.hitboxFitMob.tooltip(UIKeys.FORMS_EDITORS_GENERAL_HITBOX_FIT_MOB_TOOLTIP);
        this.hitboxWidth = new UITrackpad((v) -> this.form.hitboxWidth.set(v.floatValue()));
        this.hitboxWidth.limit(0).tooltip(UIKeys.FORMS_EDITORS_GENERAL_HITBOX_WIDTH);
        this.hitboxHeight = new UITrackpad((v) -> this.form.hitboxHeight.set(v.floatValue()));
        this.hitboxHeight.limit(0).tooltip(UIKeys.FORMS_EDITORS_GENERAL_HITBOX_HEIGHT);
        this.hitboxSneakMultiplier = new UITrackpad((v) -> this.form.hitboxSneakMultiplier.set(v.floatValue()));
        this.hitboxSneakMultiplier.limit(0, 1);
        this.hitboxEyeHeight = new UITrackpad((v) -> this.form.hitboxEyeHeight.set(v.floatValue()));
        this.hitboxEyeHeight.limit(0, 1);

        this.hp = new UITrackpad((v) -> this.form.hp.set(v.floatValue()));
        this.hp.limit(1F);
        this.speed = new UITrackpad((v) -> this.form.speed.set(v.floatValue()));
        this.speed.limit(0F);
        this.stepHeight = new UITrackpad((v) -> this.form.stepHeight.set(v.floatValue()));
        this.stepHeight.limit(0F);
        this.filmInvulnerable = new UIToggle(UIKeys.FORMS_EDITORS_GENERAL_FILM_INVULNERABLE, (b) -> this.form.filmInvulnerable.set(b.getValue()));
        this.filmInvulnerable.tooltip(UIKeys.FORMS_EDITORS_GENERAL_FILM_INVULNERABLE_TOOLTIP);

        /* The same controls as the modifiers tab, on the same clock: what one shows the other shows. Only for a form that plays on it */
        this.previewControls = new UIModifierPreviewControls();
        this.previewSection = new UISection(UIKeys.FORMS_EDITORS_GENERAL_PREVIEW, this.previewControls);
        this.previewSection.setVisible(false);

        this.displayContent = UI.column(5, 0,
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_DISPLAY),
            this.name,
            this.hotkey,
            this.visible,
            this.animatable,
            this.boneTracks,
            this.trackName,
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_UI_SCALE),
            this.uiScale,
            this.lighting,
            this.lightFixed,
            this.lightLevel,
            this.lightTruncate,
            this.shaderShadow,
            this.noShading
        );
        this.displaySection = new UISection(UIKeys.FORMS_EDITORS_GENERAL, this.displayContent);

        this.transformSection = new UISection(UIKeys.FORMS_EDITORS_TRANSFORMS, this.transform);

        this.hitboxContent = UI.column(5, 0,
            this.hitbox,
            UI.row(this.hitboxWidth, this.hitboxHeight),
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_HITBOX_SNEAK_MULTIPLIER),
            this.hitboxSneakMultiplier,
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_HITBOX_EYE_HEIGHT),
            this.hitboxEyeHeight
        );
        this.hitboxSection = new UISection(UIKeys.FORMS_EDITORS_GENERAL_HITBOX, this.hitboxContent);

        UIElement statsContent = UI.column(5, 0,
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_HP),
            this.hp,
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_MOVEMENT_SPEED),
            this.speed.tooltip(UIKeys.FORMS_EDITORS_GENERAL_MOVEMENT_SPEED_TOOLTIP),
            UI.label(UIKeys.FORMS_EDITORS_GENERAL_STEP_HEIGHT),
            this.stepHeight,
            this.filmInvulnerable.marginTop(4)
        );
        this.statsSection = new UISection(UIKeys.FORMS_EDITORS_GENERAL_HP, statsContent);

        this.options.add(
            this.previewSection,
            this.displaySection.marginTop(4),
            this.transformSection.marginTop(4),
            this.hitboxSection.marginTop(4),
            this.statsSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(Form form)
    {
        super.startEdit(form);

        this.previewControls.setClock(this.editor != null && this.editor.editor != null ? this.editor.editor.getPreviewClock() : null);
        this.syncPreviewSection(form);

        this.hotkey.setKeyCombo(new KeyCombo(IKey.EMPTY, form.hotkey.get()));

        this.visible.setValue(form.visible.get());
        this.animatable.setValue(form.animatable.get());
        this.syncBoneTracks(form);
        this.syncHitboxFitMob(form);
        this.trackName.setText(form.trackName.get());
        this.lighting.setValue(form.lighting.get() > 0F);
        this.lightFixed.setValue(form.lightFixed.get());
        this.lightTruncate.setValue(form.lightTruncate.get());
        this.updateLightFields();
        this.lightLevel.setValue(form.lightLevel.get());
        this.shaderShadow.setValue(form.shaderShadow.get());
        this.noShading.setValue(form.noshadingOpacity.get());
        this.uiScale.setValue(form.uiScale.get());
        this.name.setText(form.name.get());
        this.transform.setTransform(form.transform.get());

        this.hitbox.setValue(form.hitbox.get());
        this.hitboxWidth.setValue(form.hitboxWidth.get());
        this.hitboxHeight.setValue(form.hitboxHeight.get());
        this.hitboxSneakMultiplier.setValue(form.hitboxSneakMultiplier.get());
        this.hitboxEyeHeight.setValue(form.hitboxEyeHeight.get());

        this.hp.setValue(form.hp.get());
        this.speed.setValue(form.speed.get());
        this.stepHeight.setValue(form.stepHeight.get());
        this.filmInvulnerable.setValue(form.filmInvulnerable.get());
    }

    /** The preview clock controls are only here for a form that plays on that clock; the others have them in the modifiers tab. */
    private void syncPreviewSection(Form form)
    {
        boolean show = form.playsOnPreviewClock() && this.previewControls.hasClock();

        if (this.previewSection.isVisible() != show)
        {
            this.previewSection.setVisible(show);
            this.options.resize();
        }
    }

    /** The button only exists for a mob form, and only works while the custom hitbox is on. */
    private void syncHitboxFitMob(Form form)
    {
        boolean mob = form instanceof MobForm;
        boolean present = this.hitboxFitMob.getParent() != null;

        this.hitboxFitMob.setEnabled(form.hitbox.get());

        if (mob && !present)
        {
            this.hitboxContent.add(this.hitboxFitMob);
        }
        else if (!mob && present)
        {
            this.hitboxFitMob.removeFromParent();
        }

        if (mob != present)
        {
            this.hitboxContent.resize();
            this.hitboxSection.resize();
            this.options.resize();
        }
    }

    /** Gives the custom hitbox the size and eye height the mob of the form has in the game. */
    private void fitHitboxToMob()
    {
        if (!(this.form instanceof MobForm mobForm))
        {
            return;
        }

        /* A mob of its own, so the one being drawn is not touched */
        Entity entity = MobFormRenderer.createEntity(mobForm);

        if (entity == null)
        {
            return;
        }

        /* The baby property only applies with the manual animation, like when the mob is drawn */
        if (mobForm.mobAnimationEnabled.get())
        {
            if (entity instanceof AgeableMob passive) passive.setBaby(mobForm.mobBaby.get());
            else if (entity instanceof Zombie zombie) zombie.setBaby(mobForm.mobBaby.get());
        }

        MobSizes.fitHitbox(mobForm, entity);

        this.hitboxWidth.setValue(this.form.hitboxWidth.get());
        this.hitboxHeight.setValue(this.form.hitboxHeight.get());
        this.hitboxSneakMultiplier.setValue(this.form.hitboxSneakMultiplier.get());
        this.hitboxEyeHeight.setValue(this.form.hitboxEyeHeight.get());
    }

    /**
     * The toggle only exists for a model form. It is taken out of the column (and put back before the track name) instead of hidden, since a hidden
     * element keeps its row and leaves an empty gap that the section does not recalculate.
     */
    /** The level only applies with the fixed mode on, and the whole levels switch only with it. */
    private void updateLightFields()
    {
        boolean fixed = this.lightFixed.getValue();

        this.lightLevel.setEnabled(fixed);
        this.lightTruncate.setEnabled(fixed);
        this.lightLevel.limit(0D, 15D, fixed && this.lightTruncate.getValue());
    }

    private void syncBoneTracks(Form form)
    {
        boolean model = form instanceof ModelForm modelForm && modelForm.hasModelFiles();
        boolean present = this.boneTracks.getParent() != null;

        if (model)
        {
            this.boneTracks.setValue(((ModelForm) form).boneTracks.get());
            this.boneTracks.setVisible(true);

            if (!present)
            {
                this.displayContent.addBefore(this.trackName, this.boneTracks);
            }
        }
        else if (present)
        {
            this.boneTracks.removeFromParent();
        }

        if (model != present)
        {
            this.displayContent.resize();
            this.displaySection.resize();
            this.options.resize();
        }
    }
}
