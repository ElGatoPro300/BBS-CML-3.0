package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

/**
 * UICreatorPropertiesPanel — Context-sensitive properties inspector.
 *
 * <p>Inspects and edits element bounds (x, y, w, h), alignment, typography,
 * shape colors/thickness, texture links, and container layout modes.</p>
 */
public class UICreatorPropertiesPanel extends UIElement
{
    private final UIScrollView scroll;
    private UIElement target;
    private UIElement parentCanvas;
    private Runnable onChange;

    /* Geometry inputs */
    private UITrackpad x;
    private UITrackpad y;
    private UITrackpad w;
    private UITrackpad h;

    /* Content & Styling inputs */
    private UITextbox labelInput;
    private UIColor primaryColor;
    private UIColor secondaryColor;
    private UITrackpad thickness;
    private UICirculate shapeType;
    private UICirculate containerLayout;
    private UITrackpad containerPadding;
    private UITrackpad containerMargin;

    public UICreatorPropertiesPanel(UIElement parentCanvas, Runnable onChange)
    {
        super();

        this.parentCanvas = parentCanvas;
        this.onChange = onChange;

        this.scroll = UI.scrollView(4, 6, 170);
        this.scroll.full(this);

        this.setupInputs();
        this.add(this.scroll);
    }

    public void setTarget(UIElement target)
    {
        this.target = target;
        this.syncFromTarget();
    }

    private void setupInputs()
    {
        /* Geometry */
        this.x = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.x((int) (double) v);
                this.notifyChange();
            }
        });
        this.x.integer();

        this.y = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.y((int) (double) v);
                this.notifyChange();
            }
        });
        this.y.integer();

        this.w = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.w(Math.max(5, (int) (double) v));
                this.notifyChange();
            }
        });
        this.w.integer().limit(5, 4096);

        this.h = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.h(Math.max(5, (int) (double) v));
                this.notifyChange();
            }
        });
        this.h.integer().limit(5, 4096);

        /* Quick Alignment Buttons */
        UIButton alignLeft = new UIButton(UIKeys.GIZMO_ALIGN_LEFT, (b) -> { UICreatorOperations.alignLeft(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });
        UIButton alignCenterH = new UIButton(UIKeys.GIZMO_ALIGN_HORIZONTAL, (b) -> { UICreatorOperations.alignCenterH(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });
        UIButton alignRight = new UIButton(UIKeys.GIZMO_ALIGN_RIGHT, (b) -> { UICreatorOperations.alignRight(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });

        UIButton alignTop = new UIButton(UIKeys.GIZMO_ALIGN_TOP, (b) -> { UICreatorOperations.alignTop(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });
        UIButton alignCenterV = new UIButton(UIKeys.GIZMO_ALIGN_VERTICAL, (b) -> { UICreatorOperations.alignCenterV(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });
        UIButton alignBottom = new UIButton(UIKeys.GIZMO_ALIGN_BOTTOM, (b) -> { UICreatorOperations.alignBottom(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });

        UIButton alignCenterBoth = new UIButton(UIKeys.GIZMO_ALIGN_BOTH, (b) -> { UICreatorOperations.alignCenterBoth(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });
        UIButton alignFill = new UIButton(UIKeys.UI_CREATOR_FILL_PARENT, (b) -> { UICreatorOperations.alignFill(this.target, this.getParentArea()); this.syncFromTarget(); this.notifyChange(); });

        /* Content Text */
        this.labelInput = new UITextbox((s) ->
        {
            if (this.target instanceof UIButton btn) btn.label = IKey.raw(s);
            else if (this.target instanceof UILabel lbl) lbl.label = IKey.raw(s);
            else if (this.target instanceof UIText txt) txt.text(IKey.raw(s));
            else if (this.target instanceof UITextbox tb) tb.setText(s);
            else if (this.target instanceof UICreatorContainer c) c.title = s;
            else if (this.target instanceof UICreatorImage img) img.setTexture(Link.assets(s));

            this.notifyChange();
        });

        /* Colors & Style */
        this.primaryColor = new UIColor((c) ->
        {
            if (this.target instanceof UICreatorShape s) s.primaryColor = c;
            else if (this.target instanceof UICreatorImage img) img.color = c;
            else if (this.target instanceof UICreatorContainer ctn) ctn.backgroundColor = c;
            else if (this.target instanceof UIColor clr) clr.setColor(c);

            this.notifyChange();
        }).withAlpha();

        this.secondaryColor = new UIColor((c) ->
        {
            if (this.target instanceof UICreatorShape s) s.secondaryColor = c;
            else if (this.target instanceof UICreatorContainer ctn) ctn.borderColor = c;

            this.notifyChange();
        }).withAlpha();

        this.thickness = new UITrackpad((v) ->
        {
            if (this.target instanceof UICreatorShape s)
            {
                s.thickness = (int) (double) v;
                this.notifyChange();
            }
        });
        this.thickness.integer().limit(1, 20);

        this.shapeType = new UICirculate((b) ->
        {
            if (this.target instanceof UICreatorShape s)
            {
                s.shapeType = b.getValue();
                this.notifyChange();
            }
        });

        for (IKey name : UICreatorShape.SHAPE_NAMES)
        {
            this.shapeType.addLabel(name);
        }

        /* Container auto-layout */
        this.containerLayout = new UICirculate((b) ->
        {
            if (this.target instanceof UICreatorContainer ctn)
            {
                ctn.layoutMode = b.getValue();
                ctn.applyLayout();
                this.notifyChange();
            }
        });
        this.containerLayout.addLabel(UIKeys.UI_CREATOR_LAYOUT_FREEFORM);
        this.containerLayout.addLabel(UIKeys.UI_CREATOR_LAYOUT_ROW);
        this.containerLayout.addLabel(UIKeys.UI_CREATOR_LAYOUT_COLUMN);

        this.containerPadding = new UITrackpad((v) ->
        {
            if (this.target instanceof UICreatorContainer ctn)
            {
                ctn.padding = (int) (double) v;
                ctn.applyLayout();
                this.notifyChange();
            }
        });
        this.containerPadding.integer().limit(0, 50);

        this.containerMargin = new UITrackpad((v) ->
        {
            if (this.target instanceof UICreatorContainer ctn)
            {
                ctn.margin = (int) (double) v;
                ctn.applyLayout();
                this.notifyChange();
            }
        });
        this.containerMargin.integer().limit(0, 50);

        this.scroll.add(
            UI.label(UIKeys.UI_CREATOR_GEOMETRY),
            UI.row(this.x, this.y),
            UI.row(this.w, this.h).marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.GIZMO_MENU_ALIGN),
            UI.row(alignLeft, alignCenterH, alignRight),
            UI.row(alignTop, alignCenterV, alignBottom),
            UI.row(alignCenterBoth, alignFill).marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.UI_CREATOR_TEXT_ASSET),
            this.labelInput.marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.UI_CREATOR_APPEARANCE),
            UI.row(this.primaryColor, this.secondaryColor),
            this.thickness,
            this.shapeType.marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.UI_CREATOR_CONTAINER_LAYOUT),
            this.containerLayout,
            UI.row(this.containerPadding, this.containerMargin)
        );
    }

    private UIElement getParentArea()
    {
        if (this.target != null && this.target.hasParent())
        {
            return this.target.getParent();
        }

        return this.parentCanvas;
    }

    public void syncFromTarget()
    {
        if (this.target == null)
        {
            this.x.setValue(0);
            this.y.setValue(0);
            this.w.setValue(0);
            this.h.setValue(0);
            this.labelInput.setText("");

            return;
        }

        Area a = this.target.area;
        UIElement parent = this.getParentArea();
        int parentX = parent != null ? parent.area.x : 0;
        int parentY = parent != null ? parent.area.y : 0;

        this.x.setValue(a.x - parentX);
        this.y.setValue(a.y - parentY);
        this.w.setValue(a.w);
        this.h.setValue(a.h);

        if (this.target instanceof UIButton btn && btn.label != null) this.labelInput.setText(btn.label.get());
        else if (this.target instanceof UILabel lbl && lbl.label != null) this.labelInput.setText(lbl.label.get());
        else if (this.target instanceof UITextbox tb) this.labelInput.setText(tb.getText());
        else if (this.target instanceof UICreatorContainer ctn)
        {
            this.labelInput.setText(ctn.getTitleKey().get());
            this.containerLayout.setValue(ctn.layoutMode);
            this.containerPadding.setValue(ctn.padding);
            this.containerMargin.setValue(ctn.margin);
            this.primaryColor.setColor(ctn.backgroundColor);
            this.secondaryColor.setColor(ctn.borderColor);
        }
        else if (this.target instanceof UICreatorShape s)
        {
            this.primaryColor.setColor(s.primaryColor);
            this.secondaryColor.setColor(s.secondaryColor);
            this.thickness.setValue(s.thickness);
            this.shapeType.setValue(s.shapeType);
        }
        else if (this.target instanceof UICreatorImage img)
        {
            this.labelInput.setText(img.texture == null ? "" : img.texture.path);
            this.primaryColor.setColor(img.color);
        }
        else if (this.target instanceof UIColor clr)
        {
            this.primaryColor.setColor(clr.picker.color.getARGBColor());
        }
    }

    private void notifyChange()
    {
        if (this.parentCanvas != null)
        {
            this.parentCanvas.resize();
        }

        if (this.onChange != null)
        {
            this.onChange.run();
        }
    }

    @Override
    public void render(UIContext context)
    {
        Area a = this.area;
        context.batcher.box(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceDark());
        context.batcher.outline(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceOutline(), 1);

        super.render(context);
    }
}
