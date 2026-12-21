package mchorse.bbs_mod.ui.dashboard.addons;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.AddonCatalog;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.api.textures.FilterMode;

import java.util.List;
import java.util.function.Consumer;

public final class UIAddonList extends UIList<AddonCatalog.Entry>
{
    public static IKey stateLabel(AddonCatalog.State state)
    {
        return switch (state)
        {
            case LOADING -> UIKeys.ADDONS_LOADING;
            case LOADED -> UIKeys.ADDONS_LOADED;
            case FAILED -> UIKeys.ADDONS_FAILED;
            case STOPPED -> UIKeys.ADDONS_STOPPED;
        };
    }

    public UIAddonList(Consumer<List<AddonCatalog.Entry>> callback)
    {
        super(callback);
        this.scroll.scrollItemSize = 36;
    }

    @Override
    protected String elementToString(UIContext context, int i, AddonCatalog.Entry entry)
    {
        AddonCatalog.Metadata metadata = entry.metadata();

        return metadata.name() + " " + metadata.id() + " " + metadata.version() + " " + String.join(" ", metadata.authors());
    }

    @Override
    protected void renderElementPart(UIContext context, AddonCatalog.Entry entry, int i, int x, int y, boolean hover, boolean selected)
    {
        Texture texture = BBSModClient.getTextures().getTexture(new Link(AddonIconSourcePack.PREFIX, entry.metadata().id()), FilterMode.NEAREST, true);

        if (texture != BBSModClient.getTextures().getError())
        {
            context.batcher.texturedBox(texture, Colors.WHITE, x + 4, y + 4, 28, 28, 0, 0, texture.width, texture.height);
        }
        else
        {
            context.batcher.icon(Icons.BLOCK, Colors.WHITE, x + 8, y + 8);
        }

        boolean failed = entry.entrypoints().stream().anyMatch(point -> point.state() == AddonCatalog.State.FAILED);
        String name = context.batcher.getFont().limitToWidth(entry.metadata().name(), this.area.w - 44);
        AddonCatalog.State state = failed ? AddonCatalog.State.FAILED : entry.entrypoints().getFirst().state();
        String version = context.batcher.getFont().limitToWidth(
            UIKeys.ADDONS_ENTRY.format(entry.metadata().version(), stateLabel(state).get()).get(), this.area.w - 44);
        context.batcher.textShadow(name, x + 38, y + 5, hover ? Colors.HIGHLIGHT : Colors.WHITE);
        context.batcher.textShadow(version, x + 38, y + 20, failed ? 0xFFFF7777 : Colors.LIGHTER_GRAY);
    }
}
