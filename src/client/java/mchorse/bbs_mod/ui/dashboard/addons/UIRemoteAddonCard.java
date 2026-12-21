package mchorse.bbs_mod.ui.dashboard.addons;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.news.AddonCompatibility;
import mchorse.bbs_mod.news.AddonDownloadLink;
import mchorse.bbs_mod.news.AddonLoader;
import mchorse.bbs_mod.news.RemoteAddonEntry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.news.NewsService;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.api.textures.FilterMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Card displaying a suggested addon from CML Resources with live compatibility badges
 * (Minecraft version + mod loader), install state, and platform-branded browser links.
 */
final class UIRemoteAddonCard extends UIElement
{
    private static final int PAD = 10;
    private static final int ICON_SIZE = 34;
    private static final int HEADER_H = 38;
    private static final int COMPAT_ROW_H = 20;
    private static final int BUTTON_GAP = 6;
    private static final int CARD_BASE_H = 112;

    private final NewsService service;
    private final RemoteAddonEntry entry;
    private final boolean installed;
    private final String currentMcVersion;
    private final AddonLoader currentLoader;
    private final AddonCompatibility.Result compatibility;
    private final UIText summary;
    private final UIText warning;
    private final List<UIAddonDownloadButton> buttons = new ArrayList<>();

    UIRemoteAddonCard(NewsService service, RemoteAddonEntry entry, boolean installed, String currentMcVersion, AddonLoader currentLoader)
    {
        super();

        this.service = service;
        this.entry = entry;
        this.installed = installed;
        this.currentMcVersion = currentMcVersion;
        this.currentLoader = currentLoader;
        this.compatibility = AddonCompatibility.evaluate(entry, currentMcVersion, currentLoader);

        boolean hasCompatMeta = !this.compatibility.supportedLoaders().isEmpty()
            || !this.compatibility.supportedVersions().isEmpty()
            || !entry.bbsVersion().isEmpty();
        int summaryTop = PAD + HEADER_H + (hasCompatMeta ? COMPAT_ROW_H + 4 : 2);

        this.summary = new UIText(IKey.constant(entry.summary()));
        this.summary.color(Colors.LIGHTEST_GRAY, true);
        this.summary.relative(this).x(PAD + 4).y(summaryTop).w(1F, -(PAD * 2 + 4));
        this.add(this.summary);

        IKey warningKey = this.buildWarningKey();

        if (warningKey != null)
        {
            this.warning = new UIText(warningKey);
            this.warning.color(0xFFFFB74D, true);
            this.warning.relative(this).x(PAD + 4).y(summaryTop + 18).w(1F, -(PAD * 2 + 4));
            this.add(this.warning);
        }
        else
        {
            this.warning = null;
        }

        for (AddonDownloadLink link : entry.downloads())
        {
            UIAddonDownloadButton button = new UIAddonDownloadButton(link);

            this.buttons.add(button);
            this.add(button);
        }

        this.h(CARD_BASE_H);
    }

    private IKey buildWarningKey()
    {
        if (!this.compatibility.isIncompatible())
        {
            return null;
        }

        String loaderName = this.currentLoader != null ? this.currentLoader.displayName() : "?";

        if (this.compatibility.status() == AddonCompatibility.Status.INCOMPATIBLE_LOADER)
        {
            return UIKeys.ADDONS_INCOMPATIBLE_LOADER.format(loaderName, AddonCompatibility.formatLoaders(this.compatibility.supportedLoaders()));
        }

        if (this.compatibility.status() == AddonCompatibility.Status.INCOMPATIBLE_VERSION)
        {
            return UIKeys.ADDONS_INCOMPATIBLE_VERSION.format(this.currentMcVersion);
        }

        return UIKeys.ADDONS_INCOMPATIBLE_INSTANCE.format(loaderName, this.currentMcVersion);
    }

    @Override
    public void resize()
    {
        super.resize();

        if (this.area.w <= 0)
        {
            return;
        }

        boolean hasCompatMeta = !this.compatibility.supportedLoaders().isEmpty()
            || !this.compatibility.supportedVersions().isEmpty()
            || !this.entry.bbsVersion().isEmpty();
        int summaryTop = PAD + HEADER_H + (hasCompatMeta ? COMPAT_ROW_H + 4 : 2);
        int summaryH = Math.max(14, this.summary.area.h);
        int nextY = summaryTop + summaryH + 8;

        if (this.warning != null)
        {
            this.warning.y(nextY);
            this.warning.area.y = this.area.y + nextY;
            this.warning.resize();
            nextY += Math.max(14, this.warning.area.h) + 8;
        }

        int buttonY = nextY;
        int curX = PAD + 4;
        int maxRight = this.area.w - PAD;
        int rows = this.buttons.isEmpty() ? 0 : 1;

        UIContext context = this.getContext();
        FontRenderer font = context != null && context.batcher != null ? context.batcher.getFont() : null;

        for (UIAddonDownloadButton button : this.buttons)
        {
            int btnW = Math.min(136, Math.max(76, button.preferredWidth(font)));

            if (curX > PAD + 4 && curX + btnW > maxRight)
            {
                curX = PAD + 4;
                buttonY += UIAddonDownloadButton.HEIGHT + 4;
                rows += 1;
            }

            button.area.set(this.area.x + curX, this.area.y + buttonY, btnW, UIAddonDownloadButton.HEIGHT);
            curX += btnW + BUTTON_GAP;
        }

        int buttonsH = rows == 0 ? 0 : rows * UIAddonDownloadButton.HEIGHT + (rows - 1) * 4;
        int targetH = nextY + buttonsH + PAD;

        if (this.area.h != targetH)
        {
            this.h(targetH);
            this.area.h = targetH;
        }
    }

    @Override
    public void render(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int ex = this.area.ex();
        int ey = this.area.ey();
        int accent = this.compatibility.isIncompatible() ? 0xFFFF9800 : this.entry.color();

        int bg = BBSSettings.isSurfaceBlur() ? 0x33000000 : BBSSettings.surfaceRecessed();
        int border = Colors.setA(accent, this.compatibility.isIncompatible() ? 0.50F : 0.35F);

        context.batcher.box(x, y, ex, ey, bg);
        context.batcher.box(x, y, x + 3, ey, accent);
        context.batcher.outline(x, y, ex, ey, border);

        this.renderHeader(context, x + PAD + 4, y + PAD, this.area.w - PAD * 2 - 4, this.entry.color());
        this.renderCompatibilityStrip(context, x + PAD + 4, y + PAD + HEADER_H, this.area.w - PAD * 2 - 4);
        super.render(context);
    }

    private void renderHeader(UIContext context, int hx, int hy, int hw, int accent)
    {
        FontRenderer font = context.batcher.getFont();

        /* Icon tile (remote PNG from CML Resources when provided, otherwise clean accented emblem) */
        int iconBg = Colors.setA(accent, 0.22F);
        int iconBorder = Colors.setA(accent, 0.55F);

        context.batcher.box(hx, hy, hx + ICON_SIZE, hy + ICON_SIZE, iconBg);
        context.batcher.outline(hx, hy, hx + ICON_SIZE, hy + ICON_SIZE, iconBorder);

        boolean drewTexture = false;
        String imageUrl = !this.entry.icon().isEmpty() ? this.entry.icon() : this.entry.banner();

        if (!imageUrl.isEmpty() && this.service != null)
        {
            Link imageLink = this.service.addonImage(imageUrl, this.entry.displayName());

            if (imageLink != null)
            {
                Texture texture = BBSModClient.getTextures().getTexture(imageLink, FilterMode.LINEAR, true);

                if (texture != null && texture != BBSModClient.getTextures().getError() && texture.width > 0)
                {
                    context.batcher.texturedBox(texture, Colors.WHITE, hx + 1, hy + 1, ICON_SIZE - 2, ICON_SIZE - 2, 0, 0, texture.width, texture.height);
                    drewTexture = true;
                }
            }
        }

        if (!drewTexture)
        {
            context.batcher.icon(Icons.BLOCK, accent, hx + ICON_SIZE / 2, hy + ICON_SIZE / 2, 0.5F, 0.5F);
        }

        /* Status pill on the right: Installed / Incompatible / Compatible / Available */
        String badgeText;
        int badgeColor;
        Icon badgeIcon;

        if (this.installed)
        {
            badgeText = UIKeys.ADDONS_BADGE_INSTALLED.get();
            badgeColor = 0xFF1BD96A;
            badgeIcon = Icons.CHECKMARK;
        }
        else if (this.compatibility.isIncompatible())
        {
            badgeText = UIKeys.ADDONS_BADGE_INCOMPATIBLE.get();
            badgeColor = 0xFFFF6B4A;
            badgeIcon = Icons.WARNING;
        }
        else if (this.compatibility.isCompatible())
        {
            badgeText = UIKeys.ADDONS_BADGE_COMPATIBLE.get();
            badgeColor = 0xFF00C49A;
            badgeIcon = Icons.CHECKMARK;
        }
        else
        {
            badgeText = UIKeys.ADDONS_BADGE_AVAILABLE.get();
            badgeColor = BBSSettings.primaryColor(Colors.A100);
            badgeIcon = null;
        }

        int badgeW = font.getWidth(badgeText) + (badgeIcon != null ? 24 : 14);
        int badgeH = 16;
        int badgeX = hx + hw - badgeW;
        int badgeY = hy + 2;

        context.batcher.box(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH, Colors.setA(badgeColor, 0.22F));
        context.batcher.outline(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH, Colors.setA(badgeColor, 0.65F));

        if (badgeIcon != null)
        {
            context.batcher.icon(badgeIcon, badgeColor, badgeX + 9, badgeY + badgeH / 2, 0.5F, 0.5F);
            context.batcher.textShadow(badgeText, badgeX + 18, badgeY + (badgeH - font.getHeight()) / 2, Colors.WHITE);
        }
        else
        {
            context.batcher.textShadow(badgeText, badgeX + 7, badgeY + (badgeH - font.getHeight()) / 2, Colors.WHITE);
        }

        /* Title and authors */
        int textX = hx + ICON_SIZE + 10;
        int maxTextW = Math.max(40, badgeX - textX - 8);
        String name = font.limitToWidth(this.entry.displayName(), maxTextW);
        String authors = this.entry.authors().isEmpty()
            ? ""
            : font.limitToWidth(UIKeys.ADDONS_AUTHORS.format(String.join(", ", this.entry.authors())).get(), maxTextW);

        context.batcher.textShadow(name, textX, hy + 4, Colors.WHITE);

        if (!authors.isEmpty())
        {
            context.batcher.textShadow(authors, textX, hy + 20, Colors.LIGHTER_GRAY);
        }
    }

    private void renderCompatibilityStrip(UIContext context, int sx, int sy, int maxW)
    {
        List<AddonLoader> loaders = this.compatibility.supportedLoaders();
        List<String> versions = this.compatibility.supportedVersions();
        String bbs = this.entry.bbsVersion();

        if (loaders.isEmpty() && versions.isEmpty() && bbs.isEmpty())
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        int curX = sx;
        int maxX = sx + maxW;
        int chipH = 15;

        for (AddonLoader loader : loaders)
        {
            boolean match = loader == this.currentLoader;
            int color = match ? loader.color() : Colors.LIGHTER_GRAY;

            curX = this.renderChip(context, font, loader.displayName(), curX, sy, chipH, maxX, color, match);
        }

        if (!versions.isEmpty())
        {
            String label = "MC " + AddonCompatibility.formatVersions(versions, this.currentMcVersion);
            boolean versionOk = this.compatibility.status() == AddonCompatibility.Status.COMPATIBLE
                || this.compatibility.status() == AddonCompatibility.Status.INCOMPATIBLE_LOADER;
            int color = versionOk ? 0xFF7DD3FC : 0xFFFFB74D;

            curX = this.renderChip(context, font, label, curX, sy, chipH, maxX, color, versionOk);
        }

        if (!bbs.isEmpty())
        {
            this.renderChip(context, font, "BBS " + bbs, curX, sy, chipH, maxX, BBSSettings.primaryColor(Colors.A100), false);
        }
    }

    private int renderChip(UIContext context, FontRenderer font, String text, int x, int y, int h, int maxX, int color, boolean emphasized)
    {
        int w = font.getWidth(text) + 10;

        if (x + w > maxX)
        {
            int remaining = maxX - x;

            if (remaining < 36)
            {
                return maxX;
            }

            text = font.limitToWidth(text, remaining - 10);
            w = font.getWidth(text) + 10;
        }

        int bg = Colors.setA(color, emphasized ? 0.22F : 0.12F);
        int border = Colors.setA(color, emphasized ? 0.65F : 0.35F);

        context.batcher.box(x, y, x + w, y + h, bg);
        context.batcher.outline(x, y, x + w, y + h, border);
        context.batcher.textShadow(text, x + 5, y + (h - font.getHeight()) / 2, emphasized ? Colors.WHITE : Colors.LIGHTEST_GRAY);

        return x + w + 5;
    }
}
