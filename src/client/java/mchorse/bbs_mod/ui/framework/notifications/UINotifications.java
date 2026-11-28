package mchorse.bbs_mod.ui.framework.notifications;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class UINotifications
{
    public List<Notification> notifications = new ArrayList<>();

    public void post(IKey message, int background)
    {
        this.post(message, background, Colors.WHITE);
    }

    public void post(IKey message, int background, int color)
    {
        this.notifications.add(new Notification(message, background, color));
    }

    public void update()
    {
        Iterator<Notification> it = this.notifications.iterator();

        while (it.hasNext())
        {
            Notification notification = it.next();

            notification.update();

            if (notification.isExpired())
            {
                it.remove();
            }
        }
    }

    public void render(UIContext context)
    {
        this.render(context.batcher, context.menu.width, context.getTransition());
    }

    public void render(Batcher2D batcher, int width, float transition)
    {
        FontRenderer font = batcher.getFont();
        int w = Math.min(300, Math.max(40, width - 20));
        int y = 10;
        int padding = 8;
        int lineMargin = 5;
        int outlineMargin = 2;
        int lineHeight = font.getHeight() + lineMargin;
        int color = BBSSettings.surfaceColor();
        float previousOpacity = batcher.getOpacity();

        for (int i = this.notifications.size() - 1; i >= 0; i--)
        {
            Notification notification = this.notifications.get(i);
            List<String> splits = font.wrap(notification.message.get(), w - padding * 2);
            int ly = padding;
            int h = padding * 2 + splits.size() * lineHeight - lineMargin;
            int targetY = y;
            int stackedY = notification.position(targetY);
            int x = width / 2 - w / 2;
            int drawY = Math.round(Lerps.lerp(-h, stackedY, notification.getEnterFactor(transition)));
            float opacity = notification.getOpacity(transition);

            batcher.setOpacity(previousOpacity * opacity);
            batcher.dropShadow(x + 3, drawY + 3, x + w - 3, drawY + h - 3, 10, Colors.A25 | color, color);
            batcher.box(x + 1, drawY, x + w - 1, drawY + h, BBSSettings.surfaceDark());
            batcher.box(x, drawY + 1, x + w, drawY + h - 1, BBSSettings.surfaceDark());
            batcher.outline(x + outlineMargin, drawY + outlineMargin, x + w - outlineMargin, drawY + h - outlineMargin, notification.background);

            for (String line : splits)
            {
                batcher.textShadow(line, x + padding, drawY + ly, notification.color);

                ly += lineHeight;
            }

            batcher.setOpacity(previousOpacity);
            y = targetY + h + 10;
        }
    }
}
