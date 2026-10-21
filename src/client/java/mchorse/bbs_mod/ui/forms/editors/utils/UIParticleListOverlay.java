package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class UIParticleListOverlay extends UIOverlayPanel
{
    private final UISearchList<String> list;

    public UIParticleListOverlay(ParticleSettings selected, Consumer<Identifier> callback)
    {
        super(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EDITOR_TITLE);

        this.resizable(260, 180);

        ParticleList rows = new ParticleList(values -> callback.accept(Identifier.parse(values.get(0))));

        for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet())
        {
            String value = id.toString();
            ParticleSettings settings = new ParticleSettings();

            settings.particle = id;
            settings.arguments = id.equals(selected.particle) ? selected.arguments : "";
            rows.add(value);
            rows.icons.put(value, new VanillaParticleIcon(settings));
        }

        rows.sort();
        rows.setCurrentScroll(selected.particle == null ? "" : selected.particle.toString());
        this.list = new UISearchList<>(rows);
        this.list.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -6);
        this.content.add(this.list);
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.list.search);
    }

    private static final class ParticleList extends UIStringList
    {
        private final Map<String, VanillaParticleIcon> icons = new HashMap<>();

        private ParticleList(Consumer<List<String>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = 28;
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            this.icons.get(element).draw(context, x + 4, y + 4, 20, 20, Colors.WHITE);
            context.batcher.textShadow(element, x + 30, y + (28 - context.batcher.getFont().getHeight()) / 2,
                hover ? Colors.HIGHLIGHT : Colors.WHITE);
        }
    }
}
