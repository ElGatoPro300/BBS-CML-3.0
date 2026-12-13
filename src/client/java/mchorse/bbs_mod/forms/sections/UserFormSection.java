package mchorse.bbs_mod.forms.sections;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.categories.RecentFormCategory;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.library.LibraryOrder;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class UserFormSection extends FormSection
{
    public List<UserFormCategory> categories = new ArrayList<>();

    public static File getUserCategoriesFile(int index)
    {
        return BBSMod.getSettingsPath("forms/" + index + ".json");
    }

    public UserFormSection(FormCategories parent)
    {
        super(parent);
    }

    @Override
    public IKey getTitle()
    {
        return UIKeys.FORMS_CATEGORIES_USER;
    }

    @Override
    public void initiate()
    {
        this.categories.clear();

        File folder = getUserCategoriesFile(0).getParentFile();

        if (folder.isDirectory())
        {
            this.loadNewCategories();
        }
    }

    private void loadNewCategories()
    {
        /* Just in case 420 categories, because it's blazing */
        for (int i = 0; i < 420; i++)
        {
            File file = getUserCategoriesFile(i);

            if (!file.isFile())
            {
                break;
            }

            UserFormCategory category = new UserFormCategory(IKey.EMPTY, this.parent.visibility.get(UUID.randomUUID().toString()), this);

            try
            {
                MapType data = (MapType) DataToString.read(file);

                category.fromData(data);
                this.categories.add(category);
            }
            catch (Exception e)
            {
                System.err.println("Failed to load user form category: " + file.getAbsolutePath());
                e.printStackTrace();
            }
        }
    }

    @Override
    public List<FormCategory> getCategories()
    {
        List<FormCategory> categoryList = new ArrayList<>();

        for (UserFormCategory category : this.categories)
        {
            categoryList.add(category);
        }

        return categoryList;
    }

    public void writeUserCategories()
    {
        for (int i = 0; i < this.categories.size(); i++)
        {
            this.writeUserCategory(i, this.categories.get(i));
        }

        this.parent.markDirty();
    }

    public void writeUserCategories(UserFormCategory formCategory)
    {
        int index = this.categories.indexOf(formCategory);

        if (index >= 0)
        {
            this.writeUserCategory(index, formCategory);
            this.parent.markDirty();
        }
    }

    public Form transferForm(FormCategory source, UserFormCategory destination, Form form, int insertionIndex)
    {
        if (!this.categories.contains(destination) || LibraryOrder.identityIndex(source.getForms(), form) < 0)
        {
            return null;
        }

        if (source instanceof UserFormCategory userSource && this.categories.contains(userSource))
        {
            List<Form> originalSource = new ArrayList<>(source.getForms());
            List<Form> originalDestination = new ArrayList<>(destination.getForms());

            if (LibraryOrder.transfer(source.getDirectForms(), destination.getDirectForms(), form, insertionIndex))
            {
                /* Persist the destination first so a failed source save cannot lose the form. */
                if (!this.writeUserCategory(this.categories.indexOf(destination), destination)
                    || source != destination && !this.writeUserCategory(this.categories.indexOf(userSource), source))
                {
                    source.getDirectForms().clear();
                    source.getDirectForms().addAll(originalSource);

                    if (source != destination)
                    {
                        destination.getDirectForms().clear();
                        destination.getDirectForms().addAll(originalDestination);
                    }

                    this.writeUserCategory(this.categories.indexOf(destination), destination);
                    return null;
                }

                this.parent.markDirty();
            }

            return form;
        }

        Form copy = FormUtils.copy(form);

        if (copy == null)
        {
            return null;
        }

        destination.getDirectForms().add(Math.max(0, Math.min(insertionIndex, destination.getForms().size())), copy);

        if (!this.writeUserCategory(this.categories.indexOf(destination), destination))
        {
            destination.getDirectForms().remove(LibraryOrder.identityIndex(destination.getForms(), copy));
            return null;
        }

        this.parent.markDirty();

        return copy;
    }

    private boolean writeUserCategory(int index, FormCategory category)
    {
        File file = getUserCategoriesFile(index);

        file.getParentFile().mkdirs();

        try
        {
            DataToString.write(file, category.toData(), true);
            return true;
        }
        catch (Exception e)
        {
            System.err.println("Failed to save user category: " + file.getAbsolutePath());
            e.printStackTrace();
            return false;
        }
    }

    public void addUserCategory(UserFormCategory category)
    {
        int index = 0;

        for (FormCategory formCat : this.categories)
        {
            if (formCat instanceof RecentFormCategory || formCat instanceof UserFormCategory)
            {
                index += 1;
            }
            else
            {
                break;
            }
        }

        this.categories.add(index, category);
        this.parent.markDirty();
        this.writeUserCategories();
    }

    /**
     * Moves a category right before or after another one and saves the new order.
     *
     * @return whether the order changed
     */
    public boolean moveUserCategory(UserFormCategory source, UserFormCategory target, boolean after)
    {
        int from = this.categories.indexOf(source);

        if (from < 0 || source == target || !this.categories.contains(target))
        {
            return false;
        }

        this.categories.remove(from);

        int to = this.categories.indexOf(target) + (after ? 1 : 0);

        this.categories.add(to, source);

        if (to == from)
        {
            return false;
        }

        this.writeUserCategories();

        return true;
    }

    public void removeUserCategory(UserFormCategory category)
    {
        /* Keep child categories and their configured forms when removing a parent. */
        for (UserFormCategory child : this.categories)
        {
            if (child.getParentId().equals(category.visible.getId()))
            {
                child.parentId.set(category.getParentId());
            }
        }

        File lastFile = getUserCategoriesFile(this.categories.size() - 1);

        if (lastFile.isFile())
        {
            lastFile.delete();
        }

        this.categories.remove(category);
        this.parent.markDirty();
        this.parent.visibility.remove(category.visible.getId());

        this.writeUserCategories();
    }
}
