package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import mchorse.bbs_mod.camera.clips.hud.HotbarMotion;
import mchorse.bbs_mod.data.types.MapType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiConsumer;

/** Draws a native-sized vanilla HUD into a transparent surface. No player inventory is modified. */
public final class HotbarPainter
{
    private final GuiGraphicsExtractor context;
    private final MapType state;
    private final float tick;
    private final HotbarMotion motion;
    private final BiConsumer<String, Runnable> component;
    private final Boolean heartFlash;
    private final Boolean absorptionFlash;

    public HotbarPainter(GuiGraphicsExtractor context, MapType state, float tick)
    {
        this(context, state, tick, new HotbarMotion(false, tick, state.getDouble("health"), 20, 0));
    }

    public HotbarPainter(GuiGraphicsExtractor context, MapType state, float tick, HotbarMotion motion)
    {
        this(context, state, tick, motion, (name, draw) -> draw.run());
    }

    public HotbarPainter(GuiGraphicsExtractor context, MapType state, float tick, HotbarMotion motion, BiConsumer<String, Runnable> component)
    {
        this(context, state, tick, motion, component, null, null);
    }

    public HotbarPainter(GuiGraphicsExtractor context, MapType state, float tick, HotbarMotion motion,
        BiConsumer<String, Runnable> component, Boolean heartFlash, Boolean absorptionFlash)
    {
        this.motion = motion;
        this.context = context;
        this.state = state;
        this.tick = tick;
        this.component = component;
        this.heartFlash = heartFlash;
        this.absorptionFlash = absorptionFlash;
    }

    public void draw()
    {
        if (this.state.getBool("show_hotbar"))
        {
            this.component.accept("slots", this::items);
        }
        if (this.state.getBool("show_health"))
        {
            this.component.accept("hearts", this::hearts);
        }
        if (this.state.getBool("show_armor") && this.state.getDouble("armor") > 0D)
        {
            int rows = this.state.getBool("show_health") ? this.heartRows() : 1;
            int gap = Math.max(3, 10 - (rows - 2));
            this.icons("armor", 31, 71 - (rows - 1) * gap, false, "armor", this.state.getDouble("armor"));
        }
        if (this.state.getBool("show_hunger") && !(this.state.getBool("show_mount_health") && this.state.getDouble("mount_health") > 0D))
        {
            this.component.accept("food", () -> this.icons("food", 132, 81, true, "food", this.state.getDouble("hunger")));
        }
        if (this.state.getBool("show_air") && this.state.getDouble("air") < 300D)
        {
            this.air();
        }
        if (this.state.getBool("show_mount_health") && this.state.getDouble("mount_health") > 0D)
        {
            this.mount();
        }
        if (this.state.getBool("show_experience") && !this.state.getBool("show_horse_jump"))
        {
            this.component.accept("experience", this::experience);
        }
        if (this.state.getBool("show_horse_jump"))
        {
            this.bar("jump_bar", this.state.getDouble("horse_jump"));
        }
        if (this.state.getBool("show_attack_cooldown"))
        {
            int x = this.state.getBool("right_offhand") ? 9 : 217;
            this.sprite("hotbar_attack_indicator_background", x, 100, 18, 18);
            int progress = (int) (18D * this.unit("attack_cooldown"));
            this.context.blitSprite(BbsRenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/hotbar_attack_indicator_progress"), 18, 18, 0, 18 - progress, x, 118 - progress, 18, progress);
        }
    }

    private void items()
    {
        this.sprite("hotbar", 31, 98, 182, 22);
        int selected = Math.max(0, Math.min(8, (int) this.state.getDouble("selected_slot")));
        this.sprite("hotbar_selection", 30 + selected * 20, 97, 24, 23);
        for (int i = 0; i < 9; i++)
        {
            this.item(this.state.getString("slot_" + i), 34 + i * 20, 101, this.state.getDouble("slot_bob_" + i));
        }
        ItemStack offhand = HotbarClientItems.decode(this.state.getString("offhand"));
        if (!offhand.isEmpty())
        {
            boolean right = this.state.getBool("right_offhand");
            int x = right ? 214 : 2;
            this.sprite(right ? "hotbar_offhand_right" : "hotbar_offhand_left", x, 97, 29, 24);
            this.item(this.state.getString("offhand"), right ? 219 : 5, 101, this.state.getDouble("offhand_bob"));
        }
    }

    private void item(String data, int x, int y, double remaining)
    {
        ItemStack stack = HotbarClientItems.decode(data);
        if (!stack.isEmpty())
        {
            float pulse = this.motion.itemPulse(remaining);
            if (pulse > 0F)
            {
                float scale = 1F + pulse / 5F;
                this.context.pose().pushMatrix();
                this.context.pose().translate(x + 8F, y + 12F);
                this.context.pose().scale(1F / scale, (scale + 1F) / 2F);
                this.context.pose().translate(-x - 8F, -y - 12F);
            }
            this.context.item(stack, x, y);
            if (pulse > 0F)
            {
                this.context.pose().popMatrix();
            }
            this.context.itemDecorations(Minecraft.getInstance().font, stack, x, y);
        }
    }

    private void hearts()
    {
        double maximum = Math.max(1D, Math.min(200D, this.state.getDouble("max_health")));
        double health = Math.ceil(Math.max(0D, Math.min(maximum, this.state.getDouble("health"))));
        double absorption = Math.max(0D, Math.min(200D, this.state.getDouble("absorption")));
        int normal = (int) Math.ceil(maximum / 2D);
        int total = normal + (int) Math.ceil(absorption / 2D);
        int rows = (total + 9) / 10;
        int gap = Math.max(3, 10 - (rows - 2));
        String type = switch ((int) this.state.getDouble("heart_type"))
        {
            case 1 -> "poisoned_";
            case 2 -> "withered_";
            case 3 -> "absorbing_";
            case 4 -> "frozen_";
            default -> "";
        };
        String hardcore = this.state.getBool("hardcore") ? "hardcore_" : "";
        for (int i = total - 1; i >= 0; i--)
        {
            int x = 31 + i % 10 * 8;
            int y = 81 - i / 10 * gap + this.motion.heartOffset(i, health, absorption);
            if (this.motion.enabled() && this.state.getBool("regeneration") && i == (int) this.tick % (int) Math.ceil(maximum + 5D))
            {
                y -= 2;
            }
            Boolean override = i < normal ? this.heartFlash : this.absorptionFlash;
            boolean blink = override == null ? this.motion.blinking() : override;
            this.sprite("heart/container" + (hardcore.isEmpty() ? "" : "_hardcore") + (blink ? "_blinking" : ""), x, y, 9, 9);
            double previous = this.motion.previousHealth() - i * 2D;
            if (blink && i < normal && previous > 0D)
            {
                this.sprite("heart/" + type + hardcore + (previous >= 2D ? "full" : "half") + "_blinking", x, y, 9, 9);
            }
            double amount = i < normal ? health - i * 2D : absorption - (i - normal) * 2D;
            if (amount > 0D)
            {
                this.sprite("heart/" + (i < normal ? type : "absorbing_") + hardcore + (amount >= 2D ? "full" : "half"), x, y, 9, 9);
            }
        }
    }

    private int heartRows()
    {
        int normal = (int) Math.ceil(Math.max(1D, Math.min(200D, this.state.getDouble("max_health"))) / 2D);
        int absorption = (int) Math.ceil(Math.max(0D, Math.min(200D, this.state.getDouble("absorption"))) / 2D);
        return (normal + absorption + 9) / 10;
    }

    private void icons(String prefix, int x, int y, boolean reverse, String property, double amount)
    {
        amount = Math.max(0D, Math.min(20D, amount));
        String effect = property.equals("food") && this.state.getBool("hunger_effect") ? "_hunger" : "";
        for (int i = 0; i < 10; i++)
        {
            int xx = x + (reverse ? 9 - i : i) * 8;
            int yy = y + (prefix.equals("food") ? this.motion.hungerOffset(i, amount, this.state.has("saturation") ? this.state.getDouble("saturation") : 5D) : 0);
            this.sprite(prefix + "_empty" + effect, xx, yy, 9, 9);
            if (amount - i * 2D > 0D)
            {
                this.sprite(prefix + (amount - i * 2D >= 2D ? "_full" : "_half") + effect, xx, yy, 9, 9);
            }
        }
    }

    private void air()
    {
        double amount = Math.max(0D, Math.min(300D, this.state.getDouble("air")));
        int full = Math.max(0, (int) Math.ceil((amount - 2D) / 30D));
        int total = (int) Math.ceil(amount / 30D);
        int y = this.state.getBool("show_mount_health") && this.state.getDouble("mount_health") > 0D
            ? 81 - (int) Math.ceil(this.state.getDouble("mount_max_health") / 20D) * 10 : 71;
        for (int i = 0; i < total; i++)
        {
            this.sprite(i < full ? "air" : "air_bursting", 204 - i * 8, y, 9, 9);
        }
    }

    private void mount()
    {
        double maximum = Math.max(0D, Math.min(200D, this.state.getDouble("mount_max_health")));
        double health = Math.max(0D, Math.min(maximum, this.state.getDouble("mount_health")));
        int count = (int) Math.ceil(maximum / 2D);
        for (int i = 0; i < count; i++)
        {
            int x = 204 - i % 10 * 8;
            int y = 81 - i / 10 * 10;
            this.sprite("heart/vehicle_container", x, y, 9, 9);
            if (health - i * 2D > 0D)
            {
                this.sprite("heart/vehicle_" + (health - i * 2D >= 2D ? "full" : "half"), x, y, 9, 9);
            }
        }
    }

    private void experience()
    {
        this.bar("experience_bar", this.unit("experience"));
        int level = Math.max(0, (int) this.state.getDouble("level"));
        if (level > 0)
        {
            String text = Integer.toString(level);
            int x = 122 - Minecraft.getInstance().font.width(text) / 2;
            this.context.text(Minecraft.getInstance().font, text, x, 85, 0xFF80FF20, false);
        }
    }

    private void bar(String name, double value)
    {
        this.sprite(name + "_background", 31, 91, 182, 5);
        int width = (int) (182D * Math.max(0D, Math.min(1D, value)));
        if (width > 0)
        {
            this.context.blitSprite(BbsRenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/" + name + "_progress"), 182, 5, 0, 0, 31, 91, width, 5);
        }
    }

    private double unit(String key)
    {
        return Math.max(0D, Math.min(1D, this.state.getDouble(key)));
    }

    private void sprite(String name, int x, int y, int width, int height)
    {
        this.context.blitSprite(BbsRenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/" + name), x, y, width, height);
    }
}
