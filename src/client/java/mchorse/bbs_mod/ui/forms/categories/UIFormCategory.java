package mchorse.bbs_mod.ui.forms.categories;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.sync.ModelDeleteActions;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.data.DataStringifier;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormFavorites;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.sections.UserFormSection;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.Players;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.library.FormCategoryDragController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class UIFormCategory extends UIElement
{
    public static final int CARD_W = 168;
    public static final int CARD_H = 132;

    public UIFormList list;
    public FormCategory category;
    public Form selected;
    public UIFormSection section;

    private String search = "";
    private List<Form> searched = new ArrayList<>();

    public UIFormCategory(FormCategory category, UIFormList list)
    {
        this.category = category;
        this.list = list;

        this.wh(CARD_W, CARD_H);

        this.context((menu) ->
        {
            FormCategories formCategories = BBSModClient.getFormCategories();
            UserFormSection userForms = formCategories.getUserForms();
            boolean canEditForms = BbsOpClientState.canUsePanels() && BbsOpClientState.canEdit(BbsOpDomain.MODEL_EDITOR);

            if (this.selected != null && canEditForms)
            {
                menu.action(Icons.EDIT, UIKeys.GENERAL_EDIT, () ->
                {
                    this.list.palette.toggleEditor();
                });
            }

            if (this.selected instanceof ModelForm modelForm && modelForm.hasModelFiles())
            {
                menu.action(Icons.FOLDER, UIKeys.FORMS_CATEGORIES_CONTEXT_OPEN_MODEL_FOLDER, () ->
                {
                    UIUtils.openFolder(BBSMod.getAssetsPath(ModelManager.MODELS_PREFIX + modelForm.model.get() + "/"));
                });

                boolean favorite = FormFavorites.isFavorite(this.selected);

                menu.action(Icons.FIVE_STAR, favorite ? UIKeys.FORMS_CATEGORIES_CONTEXT_REMOVE_FROM_FAVORITES : UIKeys.FORMS_CATEGORIES_CONTEXT_ADD_TO_FAVORITES, () -> FormFavorites.toggle(this.selected));

                ModelDeleteActions.addActions(menu, this, this.selected);

                if (AssetLockClient.canManage())
                {
                    menu.action(Icons.LOCKED, AssetLockUi.lockActionLabel(AssetLockType.MODEL), () ->
                    {
                        AssetLockUi.openMenu(this.getContext(), AssetLockType.MODEL, modelForm.model.get());
                    });
                }
            }

            if (canEditForms)
            {
                menu.action(Icons.ADD, UIKeys.FORMS_CATEGORIES_CONTEXT_ADD_CATEGORY, () ->
                {
                    this.list.createCategory(null);
                });
            }

            if (this.selected != null)
            {
                menu.action(Icons.COPY, UIKeys.FORMS_CATEGORIES_CONTEXT_COPY_FORM, () -> Window.setClipboard(FormUtils.toData(this.selected)));

                if (canEditForms)
                {
                    menu.action(Icons.COPY, UIKeys.FORMS_CATEGORIES_CONTEXT_COPY_TO_CATEGORY, () ->
                {
                    this.getContext().replaceContextMenu((m) ->
                    {
                        for (UserFormCategory formCategory : userForms.categories)
                        {
                            if (formCategory == this.category)
                            {
                                continue;
                            }

                                m.action(Icons.ADD, UIKeys.FORMS_CATEGORIES_CONTEXT_COPY_TO.format(formCategory.getProcessedTitle()), () ->
                                {
                                    formCategory.addForm(FormUtils.copy(this.selected));
                                });
                            }
                        });
                    });
                }
                menu.action(Icons.COPY, UIKeys.FORMS_CATEGORIES_CONTEXT_COPY_COMMAND, () ->
                {
                    MapType data = FormUtils.toData(this.selected);
                    DataStringifier stringifier = new DataStringifier();
                    String name = Players.name(Minecraft.getInstance().player.getGameProfile());

                    stringifier.jsonLike();
                    stringifier.indent = "";

                    Window.setClipboard("/bbs morph " + name + " " + stringifier.toString(data));
                });

                Collection<PlayerInfo> playerList = Minecraft.getInstance().getConnection().getOnlinePlayers();

                if (playerList.size() > 1)
                {
                    menu.action(Icons.ARROW_RIGHT, UIKeys.FORMS_CATEGORIES_CONTEXT_SHARE_FORM, () ->
                    {
                        this.getContext().replaceContextMenu((newMenu) ->
                        {
                            for (PlayerInfo entry : playerList)
                            {
                                if (Players.id(entry.getProfile()).equals(Players.id(Minecraft.getInstance().player.getGameProfile())))
                                {
                                    continue;
                                }

                                newMenu.action(Icons.ARROW_RIGHT, IKey.constant(Players.name(entry.getProfile())), () ->
                                {
                                    ClientNetwork.sendSharedForm(this.selected, Players.id(entry.getProfile()));
                                });
                            }
                        });
                    });
                }
            }
        });
    }

    @Override
    public UIContextMenu createContextMenu(UIContext context)
    {
        if (!BbsOpClientState.canEdit(BbsOpDomain.MORPH) || isSelectedModelLocked(this.selected))
        {
            return null;
        }

        return super.createContextMenu(context);
    }

    private static boolean isSelectedModelLocked(Form form)
    {
        if (!(form instanceof ModelForm modelForm))
        {
            return false;
        }

        String id = modelForm.model.get();

        return id != null && !AssetLockClient.canEdit(AssetLockType.MODEL, id);
    }

    /** Cards of lists that fill up as the user works (recent, favorites) are not shown while empty. */
    public boolean hidesWhenEmpty()
    {
        return false;
    }

    public void setSection(UIFormSection section)
    {
        this.section = section;
    }

    public void search(String search)
    {
        this.search = search.toLowerCase();
        this.searched.clear();

        if (this.hidesWhenEmpty() && this.category.getForms().isEmpty())
        {
            this.setVisible(false);
            return;
        }

        if (search.isEmpty())
        {
            this.setVisible(true);
            return;
        }

        boolean matchesTitle = this.category.getProcessedTitle().toLowerCase().contains(this.search);

        for (Form form : this.category.getForms())
        {
            if (form.getFormId().toLowerCase().contains(this.search) || form.getDisplayName().toLowerCase().contains(this.search))
            {
                this.searched.add(form);
            }
        }

        this.setVisible(matchesTitle || !this.searched.isEmpty());
    }

    public List<Form> getForms()
    {
        if (this.search.isEmpty())
        {
            return this.category.getForms();
        }

        return this.searched.isEmpty() ? this.category.getForms() : this.searched;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context))
        {
            /* Eye visibility toggle icon in top-right corner */
            int eyeX = this.area.ex() - 18;
            int eyeY = this.area.y + 4;

            if (context.mouseX >= eyeX && context.mouseX <= eyeX + 14 &&
                context.mouseY >= eyeY && context.mouseY <= eyeY + 14)
            {
                if (context.mouseButton == 0)
                {
                    this.category.visible.set(!this.category.visible.get());
                    return true;
                }
            }

            if (context.mouseButton == 0 && this.list.isCategoryOrderUnlocked() && FormCategoryDragController.isMovable(this))
            {
                /* Unlocked order: the gesture decides between a click and a drag on release */
                this.list.categoryDrag.arm(context, this);

                return true;
            }

            if (context.mouseButton == 0)
            {
                if (this.section != null)
                {
                    this.section.toggleCategory(this);
                }

                return true;
            }
            else if (context.mouseButton == 1)
            {
                return super.subMouseClicked(context);
            }
        }

        return super.subMouseClicked(context);
    }

    public void select(Form form, boolean notify)
    {
        if (this.list != null)
        {
            this.list.selectCategory(this, form, notify);
        }

        this.selected = form;
    }

    @Override
    public void render(UIContext context)
    {
        boolean isActive = this.section != null && this.section.isCategoryActive(this);
        boolean isHovered = this.area.isInside(context);
        int primary = BBSSettings.primaryColor.get();
        int outline = BBSSettings.outlineFor(BBSSettings.surfaceRecessed());

        /* Card Surface Background: Aurora blur if enabled, solid opaque if disabled */
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);

            if (isActive)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25 | primary);
            }
            else if (isHovered)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x33000000 | primary);
            }
        }
        else
        {
            int solidBg = isActive ? (Colors.A25 | primary) : (isHovered ? 0xff1e1f29 : 0xff14141a);
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), solidBg);
        }

        int border = isActive
            ? (Colors.A100 | primary)
            : (isHovered ? BBSSettings.primaryColor(Colors.A75) : outline);

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border, 1);

        /* Card Header: Category Title + Eye Toggle */
        FontRenderer font = context.batcher.getFont();
        String title = this.category.getProcessedTitle();
        boolean folder = this.section != null && this.section.hasChildren(this);
        int titleX = this.area.x + (folder ? 24 : 6);
        int maxTitleW = this.area.ex() - 22 - titleX;

        if (folder)
        {
            context.batcher.icon(Icons.FOLDER, Colors.WHITE, this.area.x + 4, this.area.y + 2);
        }

        if (font.getWidth(title) > maxTitleW)
        {
            while (title.length() > 3 && font.getWidth(title + "...") > maxTitleW)
            {
                title = title.substring(0, title.length() - 1);
            }
            title = title + "...";
        }

        context.batcher.textCard(title, titleX, this.area.y + 5, Colors.WHITE, 0);

        /* Eye Icon */
        int eyeX = this.area.ex() - 18;
        int eyeY = this.area.y + 4;
        boolean visible = this.category.visible.get();
        int eyeColor = visible ? (isHovered ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.7F)) : Colors.setA(Colors.WHITE, 0.35F);

        context.batcher.icon(visible ? Icons.VISIBLE : Icons.INVISIBLE, eyeColor, eyeX, eyeY);

        /* 2x2 Preview Grid */
        int gridX = this.area.x + 6;
        int gridY = this.area.y + 22;
        int gridW = this.area.w - 12;
        int gridH = this.area.h - 28;

        int cellW = (gridW - 4) / 2;
        int cellH = (gridH - 4) / 2;

        if (visible)
        {
            List<Form> forms = this.getForms();
            int totalCount = forms.size();
            int previewCount = Math.min(4, totalCount);

            for (int i = 0; i < 4; i++)
            {
                int col = i % 2;
                int row = i / 2;

                int cx = gridX + col * (cellW + 4);
                int cy = gridY + row * (cellH + 4);

                /* Cell background */
                int cellBg = BBSSettings.isSurfaceBlur() ? 0x18000000 : 0xff101016;
                context.batcher.box(cx, cy, cx + cellW, cy + cellH, cellBg);
                context.batcher.outline(cx, cy, cx + cellW, cy + cellH, 0x15ffffff);

                if (i < previewCount)
                {
                    Form form = forms.get(i);

                    context.batcher.clip(cx + 1, cy + 1, cellW - 2, cellH - 2, context);

                    if (this.category instanceof UserFormCategory)
                    {
                        FormUtilsClient.renderUICached(form, context, cx, cy, cx + cellW, cy + cellH, false);
                    }
                    else
                    {
                        FormUtilsClient.renderUI(form, context, cx, cy, cx + cellW, cy + cellH);
                    }

                    /* Overlay +N in 4th slot if overflow. Form UI (especially mobs) fills
                     * the depth buffer; clear it so badge box/text are not depth-rejected.
                     * Do not toggle depth test on/off — GuiGraphicsExtractor text re-enables it. */
                    if (i == 3 && totalCount > 4)
                    {
                        int overflow = totalCount - 3;
                        String badgeStr = "+" + overflow;

                        DepthConvention.clearDepth();
                        GlState.depthFunc(GL11.GL_ALWAYS);
                        context.batcher.box(cx, cy, cx + cellW, cy + cellH, 0xbb0f1016);
                        context.batcher.textCard(badgeStr, cx + cellW / 2 - font.getWidth(badgeStr) / 2, cy + cellH / 2 - font.getHeight() / 2, Colors.WHITE, 0);
                    }

                    context.batcher.unclip(context);
                }
            }
        }

        int insertion = this.list.categoryDrag.getInsertion(this);

        if (insertion != 0)
        {
            int lineX = insertion < 0 ? this.area.x - 2 : this.area.ex() + 1;

            context.batcher.box(lineX, this.area.y, lineX + 2, this.area.ey(), BBSSettings.primaryColor(Colors.A100));
        }

        if (this.list.drag.isTarget(this))
        {
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.primaryColor(Colors.A100), 2);
        }

        super.render(context);
    }
}
