package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.BodyPartManager;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.constraint.KeptTargets;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UISetupFaceOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.presets.PresetManager;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;

import org.joml.Vector4f;

import java.util.List;

/**
 * Body-part tree CRUD, clipboard suppliers, context menu, and setup-face for {@link UIFormEditor}.
 */
public class FormEditorBodyPartActions
{
    private final UIFormEditor editor;
    private final UICopyPasteController copyPasteController;

    public FormEditorBodyPartActions(UIFormEditor editor)
    {
        this.editor = editor;
        this.copyPasteController = new UICopyPasteController(PresetManager.BODY_PARTS, "_FormEditorBodyPart")
            .supplier(this::copyBodyPart)
            .consumer(this::pasteBodyPart)
            .canCopy(() ->
            {
                /* formsList is wired after UIFormOutliner construction; guard ctor chrome updates. */
                if (this.editor.formsList == null)
                {
                    return false;
                }

                UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

                return current != null && current.part != null;
            })
            .canPaste(() ->
            {
                if (this.editor.formsList == null)
                {
                    return false;
                }

                UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

                return current != null && current.getForm() != null;
            });
    }

    public UICopyPasteController getCopyPasteController()
    {
        return this.copyPasteController;
    }

    public void createFormContextMenu(ContextMenuManager menu)
    {
        UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

        if (current == null)
        {
            return;
        }

        menu.custom(new UIPresetContextMenu(this.copyPasteController)
            .labels(UIKeys.FORMS_EDITOR_CONTEXT_COPY, UIKeys.FORMS_EDITOR_CONTEXT_PASTE));

        if (current.getForm() != null)
        {
            menu.action(Icons.ADD, UIKeys.FORMS_EDITOR_CONTEXT_ADD, () -> this.addBodyPart(new BodyPart("")));
        }

        if (current.part != null)
        {
            if (current.getForm() instanceof FramebufferForm framebuffer && current.form instanceof ModelForm parent)
            {
                menu.action(Icons.CAMERA, UIKeys.FORMS_EDITOR_CONTEXT_SETUP_FACE, () ->
                {
                    UIOverlay.addOverlay(this.editor.getContext(), new UISetupFaceOverlayPanel((model, offset) -> this.setupFace(framebuffer, parent, model, offset)), 240, 170);
                });
            }

            menu.action(Icons.REMOVE, UIKeys.FORMS_EDITOR_CONTEXT_REMOVE, this::removeBodyPart);

            List<BodyPart> all = current.part.getManager().getAllTyped();

            if (all.size() > 1)
            {
                int index = all.indexOf(current.part);

                if (index > 0)
                {
                    menu.action(Icons.ARROW_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () -> this.moveBodyPart(current, -1));
                }

                if (index < all.size() - 1)
                {
                    menu.action(Icons.ARROW_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () -> this.moveBodyPart(current, 1));
                }
            }
        }
    }

    /**
     * Fill a framebuffer form with the pieces a face is made of: the parent model's own texture
     * as a flat billboard, its face square erased from the parent so the framebuffer shows
     * through, and a rig for the eyes on top of it.
     */
    public void setupFace(FramebufferForm framebuffer, ModelForm parent, String model, double verticalOffset)
    {
        BaseValue.edit(parent, (v) ->
        {
            BillboardForm face = new BillboardForm();
            ModelForm eyes = new ModelForm();
            BodyPart facePart = new BodyPart("");
            BodyPart eyesPart = new BodyPart("");

            /* The stored one: what is shown may be a runtime texture, which must not be saved */
            face.texture.set(parent.texture.getOriginalValue());

            if (face.texture.get() == null)
            {
                ModelInstance parentModel = ModelFormRenderer.getModel(parent);

                if (parentModel != null)
                {
                    face.texture.set(parentModel.texture);
                }
            }

            Link texture = face.texture.get();
            Vector4f crop = new Vector4f(8F, 8F, 48F, 48F);

            if (texture != null)
            {
                Texture skin = BBSModClient.getTextures().getTexture(texture);
                int textureScale = 1;

                if (skin.width >= 64 && skin.width % 64 == 0)
                {
                    textureScale = skin.width / 64;
                    crop.set(8F * textureScale, 8F * textureScale, skin.width - 16F * textureScale, skin.height - 16F * textureScale);
                }

                MultiLink multi = texture instanceof MultiLink existing ? (MultiLink) existing.copy() : new MultiLink();

                if (!(texture instanceof MultiLink))
                {
                    multi.children.add(new FilteredLink(texture));
                }

                FilteredLink erase = new FilteredLink(Link.assets("textures/pixel.png"));

                erase.erase = true;
                erase.shiftX = 8 * textureScale;
                erase.shiftY = 8 * textureScale;
                erase.scale = 8F * textureScale;
                multi.children.add(erase);
                multi.recalculateId();
                parent.texture.set(multi);
            }

            face.resizeCrop.set(true);
            face.crop.set(crop);
            facePart.setForm(face);
            facePart.transform.get().translate.set(0F, -0.5F, 0F);

            eyes.model.set(model);
            eyesPart.setForm(eyes);
            eyesPart.transform.get().translate.set(0F, (float) (-1D + verticalOffset / 8D), -0.495F);
            eyesPart.transform.get().scale.set(2F);

            framebuffer.transform.get().translate.set(0F, 0.5F, 0.25F);
            framebuffer.parts.addBodyPart(facePart);
            framebuffer.parts.addBodyPart(eyesPart);
        });

        this.editor.refreshFormList();
        this.editor.switchEditor(framebuffer);
        this.editor.refillState();
    }

    public void moveBodyPart(UIForms.FormEntry current, int direction)
    {
        BodyPartManager manager = current.part.getManager();
        List<BodyPart> all = manager.getAllTyped();
        int index = all.indexOf(current.part);
        int newIndex = MathUtils.clamp(index + direction, 0, all.size() - 1);

        if (newIndex != index)
        {
            KeptTargets.keep(this.editor.form, () -> manager.moveBodyPart(current.part, newIndex));
            this.editor.formsList.setForm(this.editor.form);

            UIForms.FormEntry selection = null;

            for (UIForms.FormEntry entry : this.editor.formsList.getList())
            {
                if (entry.part == current.part)
                {
                    selection = entry;

                    break;
                }
            }

            if (selection != null)
            {
                this.editor.formsList.setCurrentScroll(selection);
                this.editor.pickForm(selection);
            }
        }

        this.editor.refillState();
    }

    public void addBodyPart(BodyPart part)
    {
        UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

        /* One that was cut has the tracks it had */
        KeptTargets.keep(this.editor.form, () -> current.getForm().parts.addBodyPart(part));
        this.editor.refreshFormList();
    }

    private MapType copyBodyPart()
    {
        return this.editor.formsList.getCurrentFirst().part.toData().asMap();
    }

    private void pasteBodyPart(MapType data, int mouseX, int mouseY)
    {
        BodyPart part = new BodyPart("");

        part.fromData(data);
        this.addBodyPart(part);
        this.editor.refillState();
    }

    public void removeBodyPart()
    {
        UIForms.FormEntry current = this.editor.formsList.getCurrentFirst();

        if (current == null || current.part == null)
        {
            return;
        }

        int index = this.editor.formsList.getIndex();

        KeptTargets.keep(this.editor.form, () -> current.form.parts.removeBodyPart(current.part));
        this.editor.refreshFormList();
        this.editor.formsList.setIndex(Math.max(0, index - 1));

        UIForms.FormEntry next = this.editor.formsList.getCurrentFirst();

        if (next != null)
        {
            this.editor.pickForm(next);
        }

        this.editor.refillState();
    }
}
