import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.film.replays.UIReplayPropertiesPanel;
import mchorse.bbs_mod.ui.forms.IUIFormList;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.forms.categories.UIFormSection;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Isolated fixtures: no user categories, films, layouts or worlds are saved. */
public final class FilmPanelsCheck implements BBSAddonMod
{
    private boolean tested;

    private static final class DashboardHost extends UIDashboard
    {
        @Override
        protected void registerPanels()
        {}

        @Override
        public void openWelcomeWizard()
        {}
    }

    private static final class FilmHost extends UIFilmPanel
    {
        private FilmHost()
        {
            super(new DashboardHost());
        }

        @Override
        public void fill(Film film)
        {
            /* Keep fixture data detached from playback, networking and user films. */
            this.data = film;
        }
    }

    private static final class Palette implements IUIFormList
    {
        private Form selected;

        @Override
        public void exit()
        {}

        @Override
        public void toggleEditor()
        {}

        @Override
        public void accept(Form form)
        {
            this.selected = form;
        }
    }

    private static final class Categories extends FormSection
    {
        private final List<FormCategory> categories = new ArrayList<>();

        private Categories(FormCategories owner, int count)
        {
            super(owner);
            for (int i = 0; i < count; i++)
            {
                FormCategory category = new FormCategory(IKey.constant("Category " + i), new ValueBoolean("fixture_" + i, true));
                for (int f = 0; f < 7; f++)
                {
                    AnchorForm form = new AnchorForm();
                    form.name.set("Fixture " + i + "-" + f);
                    category.addForm(form);
                }
                this.categories.add(category);
            }
        }

        @Override
        public IKey getTitle()
        {
            return UIKeys.FILM_REPLAY_REPLAY;
        }

        @Override
        public void initiate()
        {}

        @Override
        public List<FormCategory> getCategories()
        {
            return this.categories;
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static UIBaseMenu menu(DrawContext draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(1000, 600);
        return menu;
    }

    private static void geometry(UIFormList list, String stage)
    {
        int y = list.forms.area.y + 8;
        for (UIFormSection section : list.sections)
        {
            require(section.area.y == y, stage + ": section position " + section.area.y + " != " + y);
            require(section.area.h == section.getFlex().h.offset, stage + ": stale section height");
            y += section.area.h + section.margin.vertical();
        }
        int expected = y - list.forms.area.y + 8;
        require(list.forms.scroll.scrollSize == expected,
            stage + ": scroll extent " + list.forms.scroll.scrollSize + " != actual content " + expected);
    }

    private static void palette(DrawContext draw)
    {
        UIBaseMenu menu = menu(draw);
        Palette owner = new Palette();
        UIFormList list = new UIFormList(owner);
        FormCategories categories = new FormCategories();
        for (int count : new int[] {1, 17, 7})
        {
            categories.getSections().add(new Categories(categories, count));
        }
        list.setupForms(categories);
        list.full(menu.main);
        menu.main.add(list);
        menu.resize(1000, 600);
        geometry(list, "initial open");
        int initialExtent = list.forms.scroll.scrollSize;
        list.forms.scroll.scrollToEnd();
        require(list.forms.scroll.getMax() == Math.max(0, initialExtent - list.forms.area.h), "Scroll allows empty space after last section");
        for (int width : new int[] {420, 1920, 800, 1000})
        {
            menu.resize(width, 600);
            geometry(list, "resize " + width);
        }
        require(list.forms.scroll.scrollSize == initialExtent, "Returning to original width changed the content extent");
        list.search.callback.accept("no-matching-form");
        geometry(list, "empty search");
        require(list.forms.scroll.getMax() == 0, "Empty search retained a phantom scroll range");
        list.search.callback.accept("Fixture 3");
        geometry(list, "filtered search");
        list.search.callback.accept("");
        geometry(list, "search reset");
        require(list.forms.scroll.scrollSize == initialExtent, "Clearing search changed category layout");

        menu.context.pushViewport(menu.viewport);
        list.forms.scroll.setScroll(0D);
        Matrix4f matrix = new Matrix4f(draw.getMatrices().peek().getPositionMatrix());
        UIFormSection section = list.sections.getFirst();
        UIFormCategory card = section.cards.getFirst();
        section.toggleCategory(card);
        for (int frame = 1; frame <= 20; frame++)
        {
            section.drawer.animation.set(frame / 20F);
            list.forms.render(menu.context);
            geometry(list, "drawer opening " + frame);
            require(matrix.equals(draw.getMatrices().peek().getPositionMatrix(), 0.00001F), "Drawer animation shifted the UI matrix");
        }
        Form selected = card.getForms().getFirst();
        list.selectCategory(card, selected, true);
        require(owner.selected == selected, "Palette selection callback lost the selected form");
        section.closeDrawer();
        for (int frame = 19; frame >= 0; frame--)
        {
            section.drawer.animation.set(frame / 20F);
            section.drawer.animation.backward();
            list.forms.render(menu.context);
            geometry(list, "drawer closing " + frame);
        }
        menu.context.popViewport();
        require(list.forms.scroll.scrollSize == initialExtent, "Closing a category left empty scroll space");
        System.out.println("PASS: first palette layout, width changes, filtering, drawer animations and model selection");
    }

    private static void check(DrawContext draw)
    {
        ValueEditorLayout original = BBSSettings.editorLayoutSettings;
        Boolean blur = BBSSettings.surfaceBlur.getRuntimeValue();
        try
        {
            BBSSettings.editorLayoutSettings = new ValueEditorLayout("film_panels_check");
            BBSSettings.surfaceBlur.setRuntimeValue(false);
            palette(draw);
            properties(draw);
        }
        finally
        {
            BBSSettings.editorLayoutSettings = original;
            BBSSettings.surfaceBlur.setRuntimeValue(blur);
        }
    }

    private static void properties(DrawContext draw)
    {
        UIBaseMenu menu = menu(draw);
        FilmHost host = new FilmHost();
        Film film = new Film();
        Replay first = film.replays.addReplay();
        Replay second = film.replays.addReplay();
        first.form.set(new AnchorForm());
        second.form.set(new AnchorForm());
        first.label.set("First fixture");
        second.label.set("Second fixture");
        host.fill(film);
        boolean[] editorMode = {false};
        int[] formOpens = {0};
        UIReplayList selection = new UIReplayList(selected -> {}, form -> {}, host)
        {
            @Override
            public List<Replay> getSelectedReplays()
            {
                return List.of(first, second);
            }

            @Override
            public Replay getSelectedReplayFirst()
            {
                return first;
            }

            @Override
            public void openFormEditor(ValueForm form, boolean editing, Consumer<Form> consumer)
            {
                require(form == first.form, "Form picker targeted the wrong replay");
                editorMode[0] = editing;
                formOpens[0]++;
                consumer.accept(form.get());
            }
        };
        UIReplayPropertiesPanel properties = new UIReplayPropertiesPanel(host);
        properties.attachReplayList(selection);
        properties.relative(menu.main).xy(12, 12).wh(310, 1200);
        menu.main.add(properties);
        properties.setReplay(first);
        menu.resize(1000, 1400);
        require(properties.properties.getChildren().size() == 5, "Replay properties do not contain five sections");
        List<UISection> sections = new ArrayList<>();
        for (IUIElement child : properties.properties.getChildren())
        {
            require(child instanceof UISection, "A property was left outside UISection");
            sections.add((UISection) child);
        }
        for (UIElement control : new UIElement[] {properties.pickEdit, properties.enabled, properties.label, properties.nameTag,
            properties.shadow, properties.shadowSize, properties.looping, properties.actor, properties.fp, properties.faithfulInventory,
            properties.faithfulItems, properties.relative, properties.relativeOffsetX, properties.relativeOffsetY,
            properties.relativeOffsetZ, properties.axesPreview, properties.pickAxesPreviewBone})
        {
            UIElement parent = control.getParent();
            while (parent != null && !(parent instanceof UISection))
            {
                parent = parent.getParent();
            }
            require(parent != null && sections.contains(parent), "Replay control is missing from the migrated sections");
        }
        menu.context.pushViewport(menu.viewport);
        properties.render(menu.context);
        require(sections.stream().allMatch(UISection::isExpanded), "A new properties section started collapsed");
        properties.pickEdit.pick.callback.accept(properties.pickEdit.pick);
        require(!editorMode[0], "Pick opened the editor");
        properties.pickEdit.edit.callback.accept(properties.pickEdit.edit);
        require(editorMode[0] && formOpens[0] == 2, "Pick/Edit callbacks changed during migration");
        properties.label.callback.accept("Batch fixture");
        properties.nameTag.callback.accept("Fixture name tag");
        properties.shadowSize.callback.accept(0.25D);
        properties.relativeOffsetY.callback.accept(2.5D);
        properties.actor.setValue(true);
        properties.actor.callback.accept(properties.actor);
        for (Replay replay : List.of(first, second))
        {
            require(replay.label.get().equals("Batch fixture") && replay.nameTag.get().equals("Fixture name tag")
                && replay.shadowSize.get() == 0.25F && replay.relativeOffset.get().y == 2.5D && replay.actor.get(),
                "Multi-selection property edits changed after migration");
        }
        second.fp.set(true);
        properties.fp.setValue(true);
        properties.fp.callback.accept(properties.fp);
        require(first.fp.get() && !second.fp.get(), "First-person selection lost its exclusive replay behavior");
        UISection relative = sections.get(3);
        relative.setExpanded(false);
        relative.animation.set(0F);
        properties.render(menu.context);
        properties.setReplay(second);
        require(!relative.isExpanded(), "Changing replay selection reset section state");
        properties.removeFromParent();
        ValueEditorLayout restored = new ValueEditorLayout("film_panels_check");
        restored.fromData(BBSSettings.editorLayoutSettings.toData());
        BBSSettings.editorLayoutSettings = restored;
        properties = new UIReplayPropertiesPanel(host);
        properties.relative(menu.main).xy(12, 12).wh(310, 1200);
        menu.main.add(properties);
        properties.setReplay(second);
        menu.resize(1000, 1400);
        properties.render(menu.context);
        relative = (UISection) properties.properties.getChildren().get(3);
        require(!relative.isExpanded(), "Reopening or reloading layout settings forgot the section state");
        properties.setReplay(null);
        require(!properties.properties.isVisible(), "Properties stayed active without replay selection");
        menu.context.popViewport();
        System.out.println("PASS: all replay controls grouped, Pick/Edit, batch edits, exclusive first-person and persisted section state");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.getOverlay() == null)
                {
                    this.tested = true;
                    boolean shaders = Iris.getIrisConfig().areShadersEnabled();
                    String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    try
                    {
                        check(draw);
                        if (Boolean.getBoolean("bbs.filmPanelsCheck.shaders"))
                        {
                            Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                            Iris.getIrisConfig().setShadersEnabled(true);
                            Iris.getPipelineManager().destroyPipeline();
                            Iris.loadShaderpack();
                            Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                            require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pack did not load");
                            check(draw);
                            System.out.println("PASS: film panels with Complementary pipeline loaded");
                        }
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: film panels regression");
                        error.printStackTrace();
                    }
                    finally
                    {
                        Iris.getIrisConfig().setShaderPackName(pack);
                        Iris.getIrisConfig().setShadersEnabled(shaders);
                        client.scheduleStop();
                    }
                }
            }));
    }
}
