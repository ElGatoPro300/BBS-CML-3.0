package mchorse.bbs_mod.discord;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;

import net.minecraft.client.MinecraftClient;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Shows on Discord what the player is doing while Minecraft with BBS CML is running. It is off by default and does nothing until the
 * player turns it on and gives the ID of a Discord application.
 *
 * <p>The Discord application registered with the configured application ID must be named "BBS CML" in the Discord Developer Portal
 * for the status to read "Playing BBS CML".</p>
 */
public class DiscordPresenceManager
{
    public static final DiscordPresenceManager INSTANCE = new DiscordPresenceManager();

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final String STATE = "BBS CML";
    private static final int IDLE_REFRESH_INTERVAL = 600;
    private static final int MIN_ID_LENGTH = 17;
    private static final int MAX_ID_LENGTH = 20;

    private final BlockingQueue<PresenceTask> tasks = new LinkedBlockingQueue<>();
    private Thread workerThread;
    private DiscordIpcClient client;
    private String connectedApplicationId = "";
    private boolean gameRunning;
    private boolean bbsUiOpen;
    private String details = "";
    private long gameSessionStart;
    private long sessionStart;
    private int idleRefreshTicks;
    private boolean loggedInvalidAppId;

    private DiscordPresenceManager()
    {}

    public void init()
    {
        if (this.workerThread != null)
        {
            return;
        }

        this.workerThread = new Thread(this::workerLoop, "BBS-Discord-Presence");
        this.workerThread.setDaemon(true);
        this.workerThread.start();
    }

    public void onClientStarted()
    {
        this.gameRunning = true;
        this.gameSessionStart = System.currentTimeMillis() / 1000L;
        this.idleRefreshTicks = 0;

        if (this.isEnabled())
        {
            this.enqueue(PresenceTask.set(this.getIdleDetails(), this.gameSessionStart));
        }
    }

    public void shutdown()
    {
        this.gameRunning = false;
        this.bbsUiOpen = false;
        this.enqueue(PresenceTask.clear());

        if (this.workerThread != null)
        {
            this.workerThread.interrupt();
            this.workerThread = null;
        }
    }

    public void onSettingsChanged()
    {
        if (!this.isEnabled())
        {
            this.enqueue(PresenceTask.clear());

            return;
        }

        this.enqueue(PresenceTask.reconnect());

        if (this.gameRunning)
        {
            this.enqueue(this.bbsUiOpen ? PresenceTask.set(this.details, this.sessionStart) : PresenceTask.set(this.getIdleDetails(), this.gameSessionStart));
        }
    }

    public void onBbsUiOpened(UIBaseMenu menu)
    {
        if (!this.isEnabled())
        {
            return;
        }

        this.bbsUiOpen = true;
        this.sessionStart = System.currentTimeMillis() / 1000L;
        this.details = this.resolveDetails(menu);
        this.enqueue(PresenceTask.set(this.details, this.sessionStart));
    }

    public void onBbsUiClosed()
    {
        this.bbsUiOpen = false;
        this.details = "";

        if (this.isEnabled() && this.gameRunning)
        {
            this.enqueue(PresenceTask.set(this.getIdleDetails(), this.gameSessionStart));
        }
    }

    public void tick()
    {
        if (!this.isEnabled() || !this.gameRunning)
        {
            return;
        }

        if (this.bbsUiOpen)
        {
            UIBaseMenu menu = UIScreen.getCurrentMenu();

            if (menu != null)
            {
                this.updateFromMenu(menu);
            }

            return;
        }

        this.idleRefreshTicks++;

        if (this.idleRefreshTicks >= IDLE_REFRESH_INTERVAL)
        {
            this.idleRefreshTicks = 0;
            this.enqueue(PresenceTask.set(this.getIdleDetails(), this.gameSessionStart));
        }
    }

    private void updateFromMenu(UIBaseMenu menu)
    {
        String next = this.resolveDetails(menu);

        if (!next.equals(this.details))
        {
            this.details = next;
            this.enqueue(PresenceTask.set(this.details, this.sessionStart));
        }
    }

    private boolean isEnabled()
    {
        return BBSSettings.discordPresence.get();
    }

    private String getApplicationId()
    {
        String id = BBSSettings.discordApplicationId.get();

        return id == null ? "" : id.trim();
    }

    /** A Discord application ID is a number of 17 to 20 digits. */
    private boolean isValidApplicationId(String applicationId)
    {
        if (applicationId.length() < MIN_ID_LENGTH || applicationId.length() > MAX_ID_LENGTH)
        {
            return false;
        }

        for (int i = 0; i < applicationId.length(); i++)
        {
            if (!Character.isDigit(applicationId.charAt(i)))
            {
                return false;
            }
        }

        return true;
    }

    private String getIdleDetails()
    {
        return UIKeys.DISCORD_IDLE.get();
    }

    /** What the panel that is open is called, in the language of the game, with the name of the film when the setting for it is on. */
    private String resolveDetails(UIBaseMenu menu)
    {
        if (!(menu instanceof UIDashboard dashboard))
        {
            return STATE;
        }

        UIDashboardPanel panel = dashboard.getPanels().panel;

        if (panel instanceof UIFilmPanel filmPanel)
        {
            Film film = filmPanel.getData();

            if (BBSSettings.discordShowFilmName.get() && film != null && !film.getId().isEmpty())
            {
                return UIKeys.DISCORD_FILM_NAMED.format(film.getId()).get();
            }

            return UIKeys.FILM_TITLE.get();
        }
        else if (panel instanceof UIMorphingPanel)
        {
            return UIKeys.MORPHING_TITLE.get();
        }
        else if (panel instanceof UIModelSettingsPanel)
        {
            return UIKeys.SELECTION_MODEL_EDITOR.get();
        }
        else if (panel instanceof UIParticleSchemePanel)
        {
            return UIKeys.PANELS_PARTICLES.get();
        }
        else if (panel instanceof UIAudioEditorPanel)
        {
            return UIKeys.AUDIO_TITLE.get();
        }

        return UIKeys.DASHBOARD_CATEGORY.get();
    }

    private void enqueue(PresenceTask task)
    {
        this.tasks.offer(task);
    }

    private void workerLoop()
    {
        while (!Thread.currentThread().isInterrupted())
        {
            try
            {
                PresenceTask task = this.tasks.poll(1L, TimeUnit.SECONDS);

                if (task != null)
                {
                    this.applyTask(task);
                }
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
        }

        this.disconnectClient();
    }

    private void applyTask(PresenceTask task)
    {
        if (task.clear)
        {
            this.clearPresence();

            return;
        }

        if (task.reconnect)
        {
            this.disconnectClient();

            return;
        }

        if (!MinecraftClient.getInstance().isRunning() || !this.isEnabled())
        {
            return;
        }

        String applicationId = this.getApplicationId();

        if (!this.isValidApplicationId(applicationId))
        {
            if (!this.loggedInvalidAppId)
            {
                this.loggedInvalidAppId = true;
                LOGGER.debug("Discord Rich Presence: invalid or missing application ID \"{}\"", applicationId);
            }

            return;
        }

        if (this.client == null || !this.client.isConnected() || !applicationId.equals(this.connectedApplicationId))
        {
            this.disconnectClient();
            this.client = new DiscordIpcClient(applicationId);

            if (!this.client.connect())
            {
                this.client = null;

                return;
            }

            this.connectedApplicationId = applicationId;
        }

        this.client.setActivity(task.details, STATE, task.startTimestamp);
    }

    private void clearPresence()
    {
        if (this.client != null)
        {
            this.client.clearActivity();
        }

        this.disconnectClient();
    }

    private void disconnectClient()
    {
        if (this.client != null)
        {
            this.client.disconnect();
            this.client = null;
            this.connectedApplicationId = "";
        }
    }

    private static final class PresenceTask
    {
        private final boolean clear;
        private final boolean reconnect;
        private final String details;
        private final long startTimestamp;

        private PresenceTask(boolean clear, boolean reconnect, String details, long startTimestamp)
        {
            this.clear = clear;
            this.reconnect = reconnect;
            this.details = details;
            this.startTimestamp = startTimestamp;
        }

        private static PresenceTask set(String details, long startTimestamp)
        {
            return new PresenceTask(false, false, details, startTimestamp);
        }

        private static PresenceTask clear()
        {
            return new PresenceTask(true, false, "", 0L);
        }

        private static PresenceTask reconnect()
        {
            return new PresenceTask(false, true, "", 0L);
        }
    }
}
