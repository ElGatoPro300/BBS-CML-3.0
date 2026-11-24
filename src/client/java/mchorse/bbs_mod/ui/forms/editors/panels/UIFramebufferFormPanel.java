package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

public class UIFramebufferFormPanel extends UIFormPanel<FramebufferForm>
{
    private static final int MIN_RESOLUTION = 2;
    private static final int MAX_RESOLUTION = 4096;

    public UITrackpad width;
    public UITrackpad height;
    public UIIcon resolutionLink;
    public UITrackpad scale;
    public UITrackpad viewExtentX;
    public UITrackpad viewExtentY;
    public UIIcon viewExtentLink;
    public UIToggle billboard;
    public UIToggle cameraContent;

    public UISection resolutionSection;
    public UISection viewExtentSection;
    public UISection optionsSection;

    private boolean linkResolution = true;
    private boolean linkViewExtents = true;
    private double resolutionAspect = 1D;

    public UIFramebufferFormPanel(UIForm editor)
    {
        super(editor);

        this.width = new UITrackpad((v) -> this.setResolutionWidth(v.intValue()));
        this.width.limit(MIN_RESOLUTION, MAX_RESOLUTION, true).tooltip(UIKeys.VIDEO_SETTINGS_WIDTH);
        this.height = new UITrackpad((v) -> this.setResolutionHeight(v.intValue()));
        this.height.limit(MIN_RESOLUTION, MAX_RESOLUTION, true).tooltip(UIKeys.VIDEO_SETTINGS_HEIGHT);

        this.resolutionLink = this.linkIcon(UIKeys.FORMS_EDITORS_FRAMEBUFFER_RESOLUTION_LINK, this::toggleResolutionLink);
        this.resolutionLink.active(this.linkResolution);

        this.scale = new UITrackpad((v) -> this.form.scale.set(v.floatValue()));
        this.scale.tooltip(UIKeys.TRANSFORMS_SCALE);

        this.viewExtentX = new UITrackpad((v) -> this.setViewExtentX(v.floatValue()));
        this.viewExtentX.limit(0.01D).tooltip(UIKeys.FORMS_EDITORS_FRAMEBUFFER_VIEW_EXTENT_X);
        this.viewExtentY = new UITrackpad((v) -> this.setViewExtentY(v.floatValue()));
        this.viewExtentY.limit(0.01D).tooltip(UIKeys.FORMS_EDITORS_FRAMEBUFFER_VIEW_EXTENT_Y);

        this.viewExtentLink = this.linkIcon(UIKeys.FORMS_EDITORS_FRAMEBUFFER_VIEW_EXTENT_LINK, this::toggleViewExtentLink);
        this.viewExtentLink.active(this.linkViewExtents);

        this.billboard = new UIToggle(UIKeys.FORMS_EDITORS_FRAMEBUFFER_BILLBOARD, false, (b) -> this.form.billboard.set(b.getValue()));
        this.billboard.tooltip(UIKeys.FORMS_EDITORS_FRAMEBUFFER_BILLBOARD_TOOLTIP);
        this.cameraContent = new UIToggle(UIKeys.FORMS_EDITORS_FRAMEBUFFER_CAMERA_CONTENT, false, (b) -> this.form.cameraContent.set(b.getValue()));
        this.cameraContent.tooltip(UIKeys.FORMS_EDITORS_FRAMEBUFFER_CAMERA_CONTENT_TOOLTIP);

        UIElement resolutionContent = UI.column(5, 0, UI.row(this.width, this.resolutionLink, this.height), this.scale);
        UIElement viewExtentContent = UI.column(5, 0, UI.row(this.viewExtentX, this.viewExtentLink, this.viewExtentY));
        UIElement optionsContent = UI.column(5, 0, this.billboard, this.cameraContent);

        this.resolutionSection = new UISection(UIKeys.VIDEO_SETTINGS_RESOLUTION, resolutionContent);
        this.viewExtentSection = new UISection(UIKeys.FORMS_EDITORS_FRAMEBUFFER_VIEW_EXTENT, viewExtentContent);
        this.optionsSection = new UISection(UIKeys.FORMS_EDITORS_FRAMEBUFFER_TITLE, optionsContent);

        this.options.add(this.resolutionSection, this.viewExtentSection, this.optionsSection);
    }

    @Override
    public void startEdit(FramebufferForm form)
    {
        super.startEdit(form);

        this.width.setValue(form.width.get());
        this.height.setValue(form.height.get());
        this.scale.setValue(form.scale.get());
        this.viewExtentX.setValue(form.viewExtentX.get());
        this.viewExtentY.setValue(form.viewExtentY.get());
        this.billboard.setValue(form.billboard.get());
        this.cameraContent.setValue(form.cameraContent.get());

        this.resolutionAspect = this.aspectOf(form.width.get(), form.height.get());
        this.resolutionLink.active(this.linkResolution);
        this.viewExtentLink.active(this.linkViewExtents);
    }

    private UIIcon linkIcon(IKey tooltip, Runnable toggle)
    {
        UIIcon icon = new UIIcon(Icons.LINK, (b) -> toggle.run());

        icon.tooltip(tooltip);
        icon.iconColor(Colors.GRAY).activeColor(Colors.ACTIVE);

        return icon;
    }

    private void setResolutionWidth(int value)
    {
        this.form.width.set(value);

        if (this.linkResolution)
        {
            int linked = this.clampResolution((int) Math.round(value / this.resolutionAspect));

            this.form.height.set(linked);
            this.height.setValue(linked);
        }
        else
        {
            this.resolutionAspect = this.aspectOf(value, this.form.height.get());
        }
    }

    private void setResolutionHeight(int value)
    {
        this.form.height.set(value);

        if (this.linkResolution)
        {
            int linked = this.clampResolution((int) Math.round(value * this.resolutionAspect));

            this.form.width.set(linked);
            this.width.setValue(linked);
        }
        else
        {
            this.resolutionAspect = this.aspectOf(this.form.width.get(), value);
        }
    }

    private void toggleResolutionLink()
    {
        this.linkResolution = !this.linkResolution;
        this.resolutionLink.active(this.linkResolution);

        if (this.linkResolution && this.form != null)
        {
            this.resolutionAspect = this.aspectOf(this.form.width.get(), this.form.height.get());
        }
    }

    private void setViewExtentX(float value)
    {
        this.form.viewExtentX.set(value);

        if (this.linkViewExtents)
        {
            this.form.viewExtentY.set(value);
            this.viewExtentY.setValue(value);
        }
    }

    private void setViewExtentY(float value)
    {
        this.form.viewExtentY.set(value);

        if (this.linkViewExtents)
        {
            this.form.viewExtentX.set(value);
            this.viewExtentX.setValue(value);
        }
    }

    private void toggleViewExtentLink()
    {
        this.linkViewExtents = !this.linkViewExtents;
        this.viewExtentLink.active(this.linkViewExtents);

        if (this.linkViewExtents && this.form != null)
        {
            float x = this.form.viewExtentX.get();

            this.form.viewExtentY.set(x);
            this.viewExtentY.setValue(x);
        }
    }

    private double aspectOf(int width, int height)
    {
        return height <= 0 ? 1D : width / (double) height;
    }

    private int clampResolution(int value)
    {
        return Math.max(MIN_RESOLUTION, Math.min(MAX_RESOLUTION, value));
    }
}
