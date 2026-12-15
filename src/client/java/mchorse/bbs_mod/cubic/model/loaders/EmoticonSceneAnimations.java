package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.animation.EmoticonRetargeter;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.resources.Link;

import java.io.InputStream;

/** Reuses the native stock action reader for imported Emoticons SNB rigs. */
final class EmoticonSceneAnimations
{
    private final BOBJModelLoader actions = new BOBJModelLoader();
    private BOBJArmature source;

    synchronized void inject(ModelManager manager, String id, Animations animations, BOBJArmature target)
    {
        if (!id.startsWith("emoticons/")) return;
        Link source = Link.assets("models/emoticons/steve/default.bobj");
        manager.registerDependency(id, source);
        manager.registerDependency(id, Link.assets("actions.bobj"));
        for (Link emote : manager.provider.getLinksFromPath(Link.assets("emotes"))) manager.registerDependency(id, emote);
        if (this.source == null)
        {
            try (InputStream stream = manager.provider.getAsset(source))
            {
                BOBJLoader.BOBJData data = BOBJLoader.readData(stream);
                data.initiateArmatures();
                this.source = data.armatures.values().iterator().next();
            }
            catch (Exception error)
            {
                System.err.println("Stock Emoticons bind rig unavailable: " + error.getMessage());
            }
        }
        for (Animation action : this.actions.getDefaultAnimations(manager.provider, manager.parser).getAll())
        {
            animations.add(EmoticonRetargeter.convert(action, this.source, target));
        }
    }
}
