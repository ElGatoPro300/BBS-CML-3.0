package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.Direction;

/**
 * Form-editor outliner chrome: hierarchy list + body-part tree actions.
 * Parent layout (single right stack vs dual sidebars) stays on {@link UIFormEditor}.
 */
public class UIFormOutliner extends UIElement
{
    private final UIFormEditor editor;
    private final UICopyPasteController copyPasteController;

    public final UIElement header;
    public final UIForms formsList;
    public final UIIcon addBodyPartBtn;
    public final UIIcon copyBodyPartBtn;
    public final UIIcon pasteBodyPartBtn;
    public final UIIcon removeBodyPartBtn;
    public final UIIcon bodyPartGizmoIcon;

    private boolean bodyPartGizmo;

    public UIFormOutliner(UIFormEditor editor, UICopyPasteController copyPasteController, UIElement modeSwitch)
    {
        this.editor = editor;
        this.copyPasteController = copyPasteController;

        this.formsList = new UIForms((list) ->
        {
            if (!list.isEmpty())
            {
                this.editor.pickForm(list.get(0));
            }
        });
        this.formsList.setReorderCallback(() ->
        {
            this.editor.pickForm(this.formsList.getCurrentFirst());
            this.editor.refillState();
        });
        this.formsList.relative(this).y(20).w(1F).h(1F, -20);
        this.formsList.context(this.editor::createFormContextMenu);
        this.formsList.keys().register(Keys.COPY, () ->
        {
            if (this.copyPasteController.copy())
            {
                this.updateBodyPartListButtons();
            }
        }).inside().label(UIKeys.FORMS_EDITOR_CONTEXT_COPY).active(this.copyPasteController::canCopy);
        this.formsList.keys().register(Keys.CUT, () ->
        {
            if (this.copyPasteController.cut(this.editor::removeBodyPart))
            {
                this.updateBodyPartListButtons();
            }
        }).inside().active(this.copyPasteController::canCopy);
        this.formsList.keys().register(Keys.PASTE, () ->
        {
            if (this.copyPasteController.paste(0, 0))
            {
                this.updateBodyPartListButtons();
            }
        }).inside().label(UIKeys.FORMS_EDITOR_CONTEXT_PASTE).active(this.copyPasteController::canPaste);
        this.formsList.keys().register(Keys.DELETE, () ->
        {
            this.editor.removeBodyPart();
            this.updateBodyPartListButtons();
        }).inside().label(UIKeys.FORMS_EDITOR_CONTEXT_REMOVE).active(this::hasSelectedBodyParts);

        this.addBodyPartBtn = new UIIcon(Icons.ADD, (b) ->
        {
            UIForms.FormEntry current = this.formsList.getCurrentFirst();

            if (current != null && current.getForm() != null)
            {
                this.editor.addBodyPart(new BodyPart(""));
                this.updateBodyPartListButtons();
            }
        });
        this.addBodyPartBtn.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_ADD, Direction.BOTTOM);

        this.copyBodyPartBtn = new UIIcon(Icons.COPY, (b) ->
        {
            if (this.copyPasteController.copy())
            {
                this.updateBodyPartListButtons();
                UIUtils.playClick();
            }
        });
        this.copyBodyPartBtn.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_COPY, Direction.BOTTOM);

        this.pasteBodyPartBtn = new UIIcon(Icons.PASTE, (b) ->
        {
            if (this.copyPasteController.paste(0, 0))
            {
                this.updateBodyPartListButtons();
                UIUtils.playClick();
            }
        });
        this.pasteBodyPartBtn.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_PASTE, Direction.BOTTOM);

        this.removeBodyPartBtn = new UIIcon(Icons.REMOVE, (b) ->
        {
            if (this.hasSelectedBodyParts())
            {
                this.editor.removeBodyPart();
                this.updateBodyPartListButtons();
                UIUtils.playClick();
            }
        });
        this.removeBodyPartBtn.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_REMOVE, Direction.BOTTOM);

        this.bodyPartGizmoIcon = new UIIcon(Icons.ALL_DIRECTIONS, (b) -> this.toggleBodyPartGizmo());
        this.bodyPartGizmoIcon.activePrimary();
        this.bodyPartGizmoIcon.active(this.bodyPartGizmo);
        this.bodyPartGizmoIcon.tooltip(UIKeys.FORMS_EDITOR_BODY_PART_GIZMO, Direction.BOTTOM);
        this.bodyPartGizmoIcon.keys().register(Keys.FORMS_TOGGLE_BODY_PART_GIZMO, this.bodyPartGizmoIcon::clickItself);
        this.bodyPartGizmoIcon.setEnabled(false);

        this.header = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + 1, outline);
                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
        this.header.relative(this).w(1F).h(20);

        /* ADD / COPY / PASTE / REMOVE / body-part gizmo — mode switch docks on the right. */
        UIElement treeActions = UI.row(0,
            this.addBodyPartBtn,
            this.copyBodyPartBtn,
            this.pasteBodyPartBtn,
            this.removeBodyPartBtn,
            this.bodyPartGizmoIcon);
        treeActions.relative(this.header).x(0).y(0).w(100).h(20);

        if (modeSwitch != null)
        {
            modeSwitch.relative(this.header).x(1F).y(0).w(40).h(20).anchorX(1F);
            this.header.add(treeActions, modeSwitch);
        }
        else
        {
            this.header.add(treeActions);
        }

        this.add(this.header, this.formsList);
        /* Button enablement runs after UIFormEditor wires formsList (see editor ctor). */
    }

    public boolean isBodyPartGizmo()
    {
        return this.bodyPartGizmo;
    }

    /** Outliner-only body-part gizmo toggle (independent of toolbar FORM↔POSE TARGET). */
    public void toggleBodyPartGizmo()
    {
        this.bodyPartGizmo = !this.bodyPartGizmo;
        this.bodyPartGizmoIcon.active(this.bodyPartGizmo);
    }

    public void setBodyPartGizmo(boolean enabled)
    {
        this.bodyPartGizmo = enabled;
        this.bodyPartGizmoIcon.active(this.bodyPartGizmo);
    }

    public void syncSelectionChrome()
    {
        UIForms.FormEntry current = this.formsList.getCurrentFirst();
        boolean hasPart = current != null && current.part != null;

        this.bodyPartGizmoIcon.setEnabled(hasPart && current.getForm() != null);
        this.updateBodyPartListButtons();
    }

    public void updateBodyPartListButtons()
    {
        this.copyBodyPartBtn.setEnabled(this.copyPasteController.canCopy());
        this.pasteBodyPartBtn.setEnabled(this.copyPasteController.canPaste());
        this.removeBodyPartBtn.setEnabled(this.hasSelectedBodyParts());

        UIForms.FormEntry current = this.formsList.getCurrentFirst();

        this.addBodyPartBtn.setEnabled(current != null && current.getForm() != null);
    }

    private boolean hasSelectedBodyParts()
    {
        for (UIForms.FormEntry entry : this.formsList.getCurrent())
        {
            if (entry.part != null)
            {
                return true;
            }
        }

        return false;
    }
}
