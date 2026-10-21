package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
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

/**
 * UICreatorPropertiesPanel — Advanced context-sensitive, flexible properties inspector.
 *
 * <p>Features collapsible accordion cards, 3x3 visual anchor grid, dynamic
 * context-specific inspection, and document-level canvas settings.</p>
 */
public class UICreatorPropertiesPanel extends UIElement
{
    private final UIScrollView scroll;
    private UIElement target;
    private final UIElement parentCanvas;
    private final Runnable onChange;

    /* Accordion Sections */
    private UIAccordionSection canvasSection;
    private UIAccordionSection transformSection;
    private UIAccordionSection contentSection;
    private UIAccordionSection appearanceSection;
    private UIAccordionSection containerSection;

    /* Canvas / Document Mode Fields */
    private UILabel statsLabel;
    private UIColor canvasBgColor;

    /* Geometry Inputs */
    private UITrackpad x;
    private UITrackpad y;
    private UITrackpad w;
    private UITrackpad h;

    /* Content & Styling Inputs */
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

        this.scroll = UI.scrollView(4, 6, 190);
        this.scroll.full(this);

        this.setupSections();
        this.add(this.scroll);
    }

    public void setTarget(UIElement target)
    {
        this.target = target;
        this.syncFromTarget();
    }

    private void setupSections()
    {
        /* 1. Canvas / Document Section (shown when nothing selected) */
        this.statsLabel = UI.label(UIKeys.UI_CREATOR_CUSTOM_UI);
        this.canvasBgColor = new UIColor((c) ->
        {
            if (this.parentCanvas != null)
            {
                this.notifyChange();
            }
        }).withAlpha();
        this.canvasBgColor.setColor(0xFF1E1E24);

        UIElement canvasBox = UI.column(
            UI.label(UIKeys.UI_CREATOR_CUSTOM_UI),
            this.statsLabel,
            UI.label(UIKeys.UI_CREATOR_ACCENT_COLOR),
            this.canvasBgColor
        );
        this.canvasSection = new UIAccordionSection(UIKeys.UI_CREATOR_CONFIGURATION_SETTINGS, canvasBox, this::recomputeLayout);

        /* 2. Transform Section & 3x3 Visual Anchor Matrix */
        this.x = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.x((int) (double) v);
                this.notifyChange();
            }
        }).integer();

        this.y = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.y((int) (double) v);
                this.notifyChange();
            }
        }).integer();

        this.w = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.w(Math.max(5, (int) (double) v));
                this.notifyChange();
            }
        }).integer().limit(5, 4096);

        this.h = new UITrackpad((v) ->
        {
            if (this.target != null)
            {
                this.target.h(Math.max(5, (int) (double) v));
                this.notifyChange();
            }
        }).integer().limit(5, 4096);

        UIElement transformBox = UI.column(
            UI.row(this.x, this.y),
            UI.row(this.w, this.h)
        );
        this.transformSection = new UIAccordionSection(UIKeys.UI_CREATOR_GEOMETRY, transformBox, this::recomputeLayout);

        /* 4. Content & Typography Section */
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

        UIElement contentBox = UI.column(
            UI.label(UIKeys.UI_CREATOR_TEXT_ASSET),
            this.labelInput
        );
        this.contentSection = new UIAccordionSection(UIKeys.UI_CREATOR_TYPOGRAPHY, contentBox, this::recomputeLayout);

        /* 5. Appearance & Styling Section */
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
        }).integer().limit(1, 20);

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

        UIElement appearanceBox = UI.column(
            UI.label(UIKeys.UI_CREATOR_ACCENT_COLOR),
            UI.row(this.primaryColor, this.secondaryColor),
            UI.label(UIKeys.UI_CREATOR_SHAPE),
            this.shapeType,
            UI.label(UIKeys.MODEL_OUTLINE_THICKNESS),
            this.thickness
        );
        this.appearanceSection = new UIAccordionSection(UIKeys.UI_CREATOR_APPEARANCE, appearanceBox, this::recomputeLayout);

        /* 6. Container Flow Section */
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
        }).integer().limit(0, 50);

        this.containerMargin = new UITrackpad((v) ->
        {
            if (this.target instanceof UICreatorContainer ctn)
            {
                ctn.margin = (int) (double) v;
                ctn.applyLayout();
                this.notifyChange();
            }
        }).integer().limit(0, 50);

        UIButton packBtn = new UIButton(UIKeys.UI_CREATOR_APPLY_MOVE, (b) ->
        {
            if (this.target instanceof UICreatorContainer ctn)
            {
                UICreatorOperations.packContainer(ctn);
                this.syncFromTarget();
                this.notifyChange();
            }
        });

        UIElement containerBox = UI.column(
            UI.label(UIKeys.UI_CREATOR_CONTAINER_LAYOUT),
            this.containerLayout,
            UI.row(this.containerPadding, this.containerMargin),
            packBtn
        );
        this.containerSection = new UIAccordionSection(UIKeys.UI_CREATOR_CONTAINER_LAYOUT, containerBox, this::recomputeLayout);

        /* Add all accordion sections to the scroll list */
        this.scroll.add(
            this.canvasSection,
            this.transformSection,
            this.contentSection,
            this.appearanceSection,
            this.containerSection
        );
    }

    private void recomputeLayout()
    {
        this.scroll.resize();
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
        boolean hasTarget = this.target != null;

        this.canvasSection.setVisible(!hasTarget);
        this.transformSection.setVisible(hasTarget);

        if (!hasTarget)
        {
            int count = this.parentCanvas != null ? this.parentCanvas.getChildren().size() : 0;
            this.statsLabel.label = UIKeys.UI_CREATOR_S_CONTAINER.format(count);
            this.recomputeLayout();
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

        boolean hasContent = false;
        boolean hasAppearance = false;
        boolean isContainer = this.target instanceof UICreatorContainer;

        if (this.target instanceof UIButton btn && btn.label != null)
        {
            this.labelInput.setText(btn.label.get());
            hasContent = true;
        }
        else if (this.target instanceof UILabel lbl && lbl.label != null)
        {
            this.labelInput.setText(lbl.label.get());
            hasContent = true;
        }
        else if (this.target instanceof UITextbox tb)
        {
            this.labelInput.setText(tb.getText());
            hasContent = true;
        }
        else if (this.target instanceof UICreatorContainer ctn)
        {
            this.labelInput.setText(ctn.getTitleKey().get());
            this.containerLayout.setValue(ctn.layoutMode);
            this.containerPadding.setValue(ctn.padding);
            this.containerMargin.setValue(ctn.margin);
            this.primaryColor.setColor(ctn.backgroundColor);
            this.secondaryColor.setColor(ctn.borderColor);
            hasContent = true;
            hasAppearance = true;
        }
        else if (this.target instanceof UICreatorShape s)
        {
            this.primaryColor.setColor(s.primaryColor);
            this.secondaryColor.setColor(s.secondaryColor);
            this.thickness.setValue(s.thickness);
            this.shapeType.setValue(s.shapeType);
            hasAppearance = true;
        }
        else if (this.target instanceof UICreatorImage img)
        {
            this.labelInput.setText(img.texture == null ? "" : img.texture.path);
            this.primaryColor.setColor(img.color);
            hasContent = true;
            hasAppearance = true;
        }
        else if (this.target instanceof UIColor clr)
        {
            this.primaryColor.setColor(clr.picker.color.getARGBColor());
            hasAppearance = true;
        }

        this.contentSection.setVisible(hasContent);
        this.appearanceSection.setVisible(hasAppearance);
        this.containerSection.setVisible(isContainer);

        this.recomputeLayout();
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

    /**
     * UIAccordionSection — Collapsible section container with header toggle.
     */
    public static class UIAccordionSection extends UIElement
    {
        private final UIButton toggleBtn;
        private final UIElement body;
        private final Runnable onToggle;
        private final IKey title;
        private boolean open = true;

        public UIAccordionSection(IKey title, UIElement body, Runnable onToggle)
        {
            super();

            this.title = title;
            this.body = body;
            this.onToggle = onToggle;

            this.toggleBtn = new UIButton(IKey.raw("▾  " + title.get()), (b) ->
            {
                this.open = !this.open;
                this.body.setVisible(this.open);
                b.label = IKey.raw((this.open ? "▾  " : "▸  ") + this.title.get());
                this.updateHeight();
                if (this.onToggle != null)
                {
                    this.onToggle.run();
                }
            });
            this.toggleBtn.relative(this).w(1F).h(18);

            this.body.relative(this).y(20).w(1F);

            this.add(this.toggleBtn, this.body);
            this.updateHeight();
        }

        private void updateHeight()
        {
            if (this.open)
            {
                int bodyH = 0;

                for (IUIElement child : this.body.getChildren())
                {
                    if (child instanceof UIElement uie && uie.isVisible())
                    {
                        int h = uie.getFlex().h.offset > 0 ? uie.getFlex().h.offset : (uie.area.h > 0 ? uie.area.h : 20);

                        bodyH += h + 4;
                    }
                }

                this.h(Math.max(40, 24 + bodyH));
            }
            else
            {
                this.h(20);
            }
        }

        @Override
        public void resize()
        {
            super.resize();
            this.updateHeight();
        }
    }
}
