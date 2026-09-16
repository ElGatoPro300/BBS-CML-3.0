package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.DataPath;

import java.io.File;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Models and audio: files under the assets folder rather than projects. They are
 * browsed, foldered and rearranged here the same as anything else, but nothing in
 * BBS makes or unmakes one, so those two are left to the file browser.
 */
public class OpenAssetAssetsSource implements OpenAssetSource
{
    private final String prefix;
    private final Icon icon;
    private final Supplier<Collection<String>> names;
    private final Consumer<String> opener;

    public OpenAssetAssetsSource(String prefix, Icon icon, Supplier<Collection<String>> names, Consumer<String> opener)
    {
        this.prefix = prefix;
        this.icon = icon;
        this.names = names;
        this.opener = opener;
    }

    @Override
    public void requestNames(Consumer<Collection<String>> consumer)
    {
        consumer.accept(this.names.get());
    }

    @Override
    public void open(String path)
    {
        this.opener.accept(path);
    }

    @Override
    public Icon getFileIcon()
    {
        return this.icon;
    }

    @Override
    public File getFolder()
    {
        return new File(BBSMod.getAssetsFolder(), this.prefix);
    }

    @Override
    public Runnable getCreator()
    {
        return null;
    }

    @Override
    public void addFolder(String path, Runnable done)
    {
        if (new File(this.getFolder(), path).mkdirs())
        {
            done.run();
        }
    }

    @Override
    public void move(DataPath path, String to, Runnable done)
    {
        File root = this.getFolder();
        File from = new File(root, path.toString());
        File target = new File(root, to);

        if (from.exists() && !target.exists() && from.renameTo(target))
        {
            done.run();
        }
    }

    @Override
    public boolean canManage()
    {
        return false;
    }

    @Override
    public void rename(DataPath path, String to, Runnable done)
    {}

    @Override
    public void duplicate(DataPath path, String to, Runnable done)
    {}

    @Override
    public void remove(DataPath path)
    {}
}
