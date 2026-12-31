package mchorse.bbs_mod.forms.entities;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.ControllerBoneTransforms;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerHeldItems;
import mchorse.bbs_mod.cubic.animation.controller.ControllerView;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/** Maps controller queries to live entities or the same recorded player state used by BBS. */
public final class PlayerControllerQueries implements BiFunction<String, List<Object>, Object>
{
    private static final Map<String, String> BONES = Map.of("root", "anchor_low", "waist", "low_body", "rightarm", "right_arm",
        "leftarm", "left_arm", "rightleg", "right_leg", "leftleg", "left_leg", "rightitem", "right_arm_item", "leftitem", "left_arm_item");
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private final MapType settings;
    private final ControllerView view;
    private boolean attached;
    private String attachmentHand = "main_hand";
    private Map<String, float[]> pose = Map.of();
    private final Set<String> unsupported = new LinkedHashSet<>();
    private IEntity entity;
    private IModel model;
    private float partial;
    private double distance;
    private double previousX;
    private double previousZ;
    private boolean initialized;
    private PlayerAnimationState state = PlayerAnimationState.DEFAULT;
    private Entity nativeEntity;
    private LivingEntity living;
    private double horizontal;
    private double bodyYaw;
    private double headYaw;
    private double pitch;

    private static double bool(boolean value)
    {
        return value ? 1D : 0D;
    }

    private static String text(List<Object> values, int index)
    {
        return index < values.size() && values.get(index) instanceof String ? (String) values.get(index) : "";
    }

    private static double component(double x, double y, double z, List<Object> arguments)
    {
        int index = arguments.isEmpty() ? 0 : (int) ControllerContext.number(arguments.get(0));
        return index == 0 ? x : index == 1 ? y : z;
    }

    public PlayerControllerQueries(MapType settings)
    {
        this(settings, ControllerView.WORLD);
    }

    public PlayerControllerQueries(MapType settings, ControllerView view)
    {
        this.settings = settings;
        this.view = view;
    }

    public void attached(String hand)
    {
        this.attached = true;
        this.attachmentHand = hand;
    }

    public void pose(Map<String, float[]> pose)
    {
        this.pose = pose;
    }

    public Set<String> unsupported()
    {
        return Set.copyOf(this.unsupported);
    }

    public void bind(IEntity entity, IModel model, float partial)
    {
        this.entity = entity;
        this.model = model;
        this.partial = partial;
        if (entity != null)
        {
            this.state = entity.getPlayerAnimationState();
            this.nativeEntity = entity instanceof MCEntity ? ((MCEntity) entity).getMcEntity() : null;
            this.living = this.nativeEntity instanceof LivingEntity ? (LivingEntity) this.nativeEntity : null;
            this.horizontal = Math.hypot(entity.getVelocity().x, entity.getVelocity().z) * 20D;
            /* As the renderers turn the form: packs undo it to turn the body on their own. */
            this.bodyYaw = Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), partial);
            this.headYaw = Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), partial);
            this.pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), partial);
        }
    }

    public void tick(ControllerContext context)
    {
        if (this.entity == null) return;
        this.bodyYaw = this.entity.getBodyYaw();
        this.headYaw = this.entity.getHeadYaw();
        this.pitch = this.entity.getPitch();
        if (this.initialized) this.distance += Math.hypot(this.entity.getX() - this.previousX, this.entity.getZ() - this.previousZ);
        this.previousX = this.entity.getX();
        this.previousZ = this.entity.getZ();
        this.initialized = true;
        context.set("v.attack_time", (double) this.entity.getHandSwingProgress(0F));
        context.set("v.player_x_rotation", (double) this.entity.getPitch());
        context.set("v.player_y_rotation", Lerps.normalizeYaw(this.entity.getBodyYaw(), this.entity.getHeadYaw()) - this.entity.getBodyYaw());
        context.set("v.is_first_person", bool(this.view == ControllerView.FIRST_PERSON));
        context.set("v.is_paperdoll", bool(this.view == ControllerView.UI));
        context.set("v.is_holding_right", this.entity.getEquipmentStack(EquipmentSlot.MAINHAND).isEmpty() ? 0D : 1D);
        context.set("v.is_holding_left", this.entity.getEquipmentStack(EquipmentSlot.OFFHAND).isEmpty() ? 0D : 1D);
        boolean using = this.state.has(PlayerAnimationState.USING_ITEM);
        String action = using ? PlayerAnimationAdapter.getUseAction(this.entity).name() : "";
        context.set("v.is_holding_spyglass", action.equals("SPYGLASS") ? 1D : 0D);
        context.set("v.is_tooting_goat_horn", action.equals("TOOT_HORN") ? 1D : 0D);
        context.set("v.is_using_brush", action.equals("BRUSH") ? 1D : 0D);
        context.set("v.short_arm_offset_left", 0D);
        context.set("v.short_arm_offset_right", 0D);
        context.set("v.map_face_icon", 0D);
        context.set("v.gliding_speed_value", Math.pow(this.entity.getVelocity().lengthSqr() / 0.2D, 3D));
    }

    /** Runs what the held items say about the way they are held. */
    public void holdItems(ControllerHeldItems items, ControllerContext context)
    {
        if (this.entity == null || this.attached) return;
        for (EquipmentSlot slot : HANDS)
        {
            ItemStack stack = this.entity.getEquipmentStack(slot);
            if (!stack.isEmpty()) items.setup(context, this.itemName(stack), stack.getItem() instanceof BlockItem, slot == EquipmentSlot.MAINHAND ? "main_hand" : "off_hand");
        }
    }

    @Override
    public Object apply(String name, List<Object> arguments)
    {
        IEntity entity = this.entity;
        if (name.equals("bone_origin") || name.equals("bone_orientation_trs")) return this.bone(text(arguments, 0), name.endsWith("trs"));
        if (name.equals("is_in_ui")) return bool(this.view == ControllerView.UI);
        if (entity == null) return switch (name)
        {
            case "is_alive", "is_on_ground" -> 1D;
            case "health", "max_health" -> 20D;
            default -> 0D;
        };
        PlayerAnimationState state = this.state;
        Entity nativeEntity = this.nativeEntity;
        LivingEntity living = this.living;
        double horizontal = this.horizontal;
        boolean using = state.has(PlayerAnimationState.USING_ITEM);
        return switch (name)
        {
            case "is_on_ground" -> bool(entity.isOnGround());
            case "is_sneaking" -> bool(entity.isSneaking());
            case "is_sprinting" -> bool(entity.isSprinting());
            case "is_alive" -> bool(!state.isDead());
            case "is_sleeping" -> bool(state.isSleeping());
            case "is_swimming" -> bool(state.isSwimming());
            case "is_crawling" -> bool(state.isSwimming() && !state.has(PlayerAnimationState.TOUCHING_WATER));
            case "is_gliding" -> bool(state.isFlying());
            case "is_creative_flying" -> bool(state.has(PlayerAnimationState.CREATIVE_FLYING));
            case "is_using_riptide" -> bool(state.has(PlayerAnimationState.RIPTIDE));
            case "is_riding" -> bool(state.has(PlayerAnimationState.RIDING));
            case "is_in_water" -> bool(state.has(PlayerAnimationState.TOUCHING_WATER));
            case "is_jumping" -> bool(!entity.isOnGround() && entity.getVelocity().y > 0D);
            case "is_on_fire" -> bool(nativeEntity != null && nativeEntity.isOnFire());
            case "is_spectator" -> bool(nativeEntity != null && nativeEntity.isSpectator());
            case "is_local_player", "get_animation_frame" -> name.equals("is_local_player") ? 1D : 0D;
            case "is_in_ui" -> bool(this.view == ControllerView.UI);
            case "is_attached" -> this.attached ? 1D : 0D;
            case "is_persona_or_premium_skin", "is_emoting", "has_cape" -> 0D;
            case "life_time" -> entity.getAnimationAge(this.partial) / 20D;
            case "delta_time" -> 0.05D;
            case "time_stamp" -> (double) entity.getAge();
            case "frame_alpha" -> (double) this.partial;
            case "ground_speed", "ground_speed_mps" -> horizontal;
            case "modified_move_speed" -> horizontal / 4.316406D;
            case "modified_distance_moved" -> this.distance;
            case "walk_distance" -> this.distance;
            /* Packs use it to undo the roll that Bedrock gives to the dead. Rigs with a controller are drawn without it. */
            case "death_ticks" -> 0D;
            case "is_hurt_color" -> bool(state.isDead() || entity.getHurtTimer() > 0 && !entity.isLiveHurtAnimationSuppressed());
            /* The game keeps pulling down who stands on the ground; Bedrock does not, and packs wait for it to see a landing. */
            case "vertical_speed" -> entity.isOnGround() ? Math.max(0D, entity.getVelocity().y * 20D) : entity.getVelocity().y * 20D;
            case "body_y_rotation" -> this.bodyYaw;
            case "target_x_rotation", "head_x_rotation", "head_pitch" -> this.pitch;
            case "head_y_rotation" -> this.headYaw;
            case "head_yaw", "target_y_rotation" -> Lerps.normalizeYaw(this.bodyYaw, this.headYaw) - this.bodyYaw;
            case "yaw_speed" -> (Lerps.normalizeYaw(entity.getPrevBodyYaw(), entity.getBodyYaw()) - entity.getPrevBodyYaw()) * 20D;
            case "ride_body_y_rotation" -> nativeEntity != null && nativeEntity.getVehicle() != null ? (double) nativeEntity.getVehicle().getYRot() : (double) entity.getBodyYaw();
            case "position" -> component(entity.getX(), entity.getY(), entity.getZ(), arguments);
            case "position_x" -> entity.getX();
            case "position_y" -> entity.getY();
            case "position_z" -> entity.getZ();
            case "position_delta" -> component(entity.getX() - entity.getPrevX(), entity.getY() - entity.getPrevY(), entity.getZ() - entity.getPrevZ(), arguments);
            case "movement_direction" -> component(entity.getVelocity().x, entity.getVelocity().y, entity.getVelocity().z, arguments);
            case "health" -> living == null ? (state.isDead() ? 0D : 20D) : (double) living.getHealth();
            case "max_health" -> living == null ? 20D : (double) living.getMaxHealth();
            case "main_hand_item_use_duration" -> using && !state.has(PlayerAnimationState.USING_OFFHAND) ? (double) state.useTicks() : 0D;
            case "item_in_use_duration" -> using ? state.useTicks() / 20D : 0D;
            case "main_hand_item_max_duration" -> this.itemUseDuration();
            case "blocking" -> bool(using && PlayerAnimationAdapter.getUseAction(entity).name().equals("BLOCK"));
            case "item_is_charged" -> bool(CrossbowItem.isCharged(this.item(arguments)));
            case "get_equipped_item_name" -> this.itemName(this.item(arguments)).replace("minecraft:", "");
            case "is_item_name_any" -> this.itemNameAny(arguments);
            case "equipped_item_any_tag" -> this.itemTagAny(arguments);
            case "is_item_equipped" -> bool(!this.item(arguments).isEmpty());
            case "has_armor_slot" -> bool(!this.armorItem(arguments).isEmpty());
            case "equipment_count" -> (double) Arrays.stream(EquipmentSlot.values()).filter(slot -> !entity.getEquipmentStack(slot).isEmpty()).count();
            case "armor_texture_slot" -> this.armorType(arguments);
            case "is_riding_any_entity_of_type" -> bool(nativeEntity != null && nativeEntity.getVehicle() != null && arguments.contains(BuiltInRegistries.ENTITY_TYPE.getKey(nativeEntity.getVehicle().getType()).toString()));
            case "is_owner_identifier_any" -> bool(arguments.contains("minecraft:player"));
            case "is_name_any" -> bool(nativeEntity != null && arguments.contains(nativeEntity.getName().getString()));
            case "graphics_mode_is_any" -> bool(arguments.contains("fancy") || arguments.contains("simple"));
            case "is_pack_setting_selected" -> bool(arguments.size() > 1 && this.settings.getString(text(arguments, 0)).equals(text(arguments, 1)));
            case "is_pack_setting_enabled" -> this.settings.getBool(text(arguments, 0), true) ? 1D : 0D;
            case "relative_block_has_any_tag", "relative_block_has_all_tags" -> this.blockTags(arguments, name.endsWith("all_tags"));
            case "entity_biome_has_any_identifier" -> bool(entity.getWorld() != null && entity.getWorld().getBiome(BlockPos.containing(entity.getX(), entity.getY(), entity.getZ())).unwrapKey().map(key -> arguments.contains(key.identifier().toString())).orElse(false));
            case "entity_biome_has_any_tags" -> 0D;
            case "bone_origin", "bone_orientation_trs" -> this.bone(text(arguments, 0), name.endsWith("trs"));
            case "time_of_day" -> entity.getWorld() == null ? 0D : (entity.getWorld().getOverworldClockTime() % 24000L) / 24000D;
            case "distance_from_camera", "rotation_to_camera" -> 0D;
            case "cooldown_time" -> this.itemCooldown(arguments);
            case "cooldown_time_remaining" -> this.itemCooldownRemaining(arguments);
            case "sleep_rotation" -> (double) state.sleepYaw();
            case "ticks_since_last_kinetic_weapon_hit" -> -1D;
            default -> this.unsupported(name);
        };
    }

    private Object unsupported(String name)
    {
        this.unsupported.add(name);
        return 0D;
    }

    private ItemStack item(List<Object> arguments)
    {
        Object first = arguments.isEmpty() ? (this.attached && this.attachmentHand.equals("off_hand") ? 1D : 0D) : arguments.get(0);
        EquipmentSlot slot;
        if (first instanceof Number) slot = ControllerContext.number(first) == 1D ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        else slot = switch (first.toString())
        {
            case "slot.weapon.offhand", "off_hand" -> EquipmentSlot.OFFHAND;
            case "slot.armor.head" -> EquipmentSlot.HEAD;
            case "slot.armor.chest" -> EquipmentSlot.CHEST;
            case "slot.armor.legs" -> EquipmentSlot.LEGS;
            case "slot.armor.feet" -> EquipmentSlot.FEET;
            default -> EquipmentSlot.MAINHAND;
        };
        return this.entity.getEquipmentStack(slot);
    }

    private double itemUseDuration()
    {
        ItemStack main = this.entity.getEquipmentStack(EquipmentSlot.MAINHAND);
        if (main.isEmpty()) return 0D;
        /* Legacy main-hand queries use ticks; item_in_use_duration uses seconds. */
        if (main.getItem() instanceof CrossbowItem) return this.living == null ? 25D : CrossbowItem.getChargeDuration(main, this.living);
        return this.living == null ? 32D : Math.max(1D, main.getUseDuration(this.living));
    }

    /** Seconds the held item always takes to be ready again, as Bedrock's cooldown component. */
    private double itemCooldown(List<Object> arguments)
    {
        return switch (this.itemName(this.item(arguments)))
        {
            case "minecraft:ender_pearl", "minecraft:chorus_fruit" -> 1D;
            case "minecraft:wind_charge" -> 0.5D;
            case "minecraft:goat_horn" -> 7D;
            default -> 0D;
        };
    }

    private double itemCooldownRemaining(List<Object> arguments)
    {
        if (!(this.nativeEntity instanceof Player player)) return 0D;
        ItemStack item = this.item(arguments);
        ItemCooldowns cooldowns = player.getCooldowns();
        float now = cooldowns.getCooldownPercent(item, 0F);
        if (now <= 0F) return 0D;
        /* The game only tells the fraction left; how much a tick takes from it gives the time. */
        float next = cooldowns.getCooldownPercent(item, 1F);
        float tick = next > 0F ? now - next : cooldowns.getCooldownPercent(item, -1F) - now;
        return tick <= 0F ? 0.05D : now / tick / 20D;
    }

    private String itemName(ItemStack item)
    {
        return item.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
    }

    private double itemNameAny(List<Object> arguments)
    {
        String name = this.itemName(this.item(arguments));
        for (int i = 1; i < arguments.size(); i++)
        {
            if (arguments.get(i) instanceof String && (name.equals(arguments.get(i)) || name.equals("minecraft:" + arguments.get(i)))) return 1D;
        }
        return 0D;
    }

    private double itemTagAny(List<Object> arguments)
    {
        ItemStack item = this.item(arguments);
        if (item.isEmpty()) return 0D;
        String path = BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
        for (int i = 1; i < arguments.size(); i++)
        {
            String tag = text(arguments, i);
            Identifier id = Identifier.tryParse(tag);
            if (id != null && item.is(TagKey.create(Registries.ITEM, id))) return 1D;
            String kind = tag.substring(tag.indexOf(':') + 1).replaceFirst("^is_", "");
            if (path.equals(kind) || path.endsWith("_" + kind)) return 1D;
            if (kind.equals("food") && item.has(DataComponents.FOOD)) return 1D;
            if (kind.equals("armor") && (item.is(ItemTags.HEAD_ARMOR) || item.is(ItemTags.CHEST_ARMOR) || item.is(ItemTags.LEG_ARMOR) || item.is(ItemTags.FOOT_ARMOR))) return 1D;
            if (kind.equals("music_disc") && path.startsWith("music_disc_")) return 1D;
            if (kind.endsWith("_tier") && path.startsWith(kind.substring(0, kind.length() - 4)) && item.isDamageableItem()) return 1D;
            if (kind.equals("tool") && (path.endsWith("axe") || path.endsWith("shovel") || path.endsWith("hoe"))) return 1D;
        }
        return 0D;
    }

    private double armorType(List<Object> arguments)
    {
        String name = this.itemName(this.armorItem(arguments));
        String[] materials = {"leather", "chainmail", "iron", "golden", "diamond", "netherite"};
        for (int i = 0; i < materials.length; i++) if (name.contains(materials[i])) return i;
        return -1D;
    }

    private ItemStack armorItem(List<Object> arguments)
    {
        int index = arguments.isEmpty() ? 0 : (int) ControllerContext.number(arguments.get(0));
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        return this.entity.getEquipmentStack(slots[Math.max(0, Math.min(3, index))]);
    }

    private double blockTags(List<Object> arguments, boolean all)
    {
        if (this.entity.getWorld() == null || arguments.size() < 4) return 0D;
        BlockPos pos = BlockPos.containing(this.entity.getX() + ControllerContext.number(arguments.get(0)),
            this.entity.getY() + ControllerContext.number(arguments.get(1)), this.entity.getZ() + ControllerContext.number(arguments.get(2)));
        BlockState state = this.entity.getWorld().getBlockState(pos);
        boolean result = all;
        for (int i = 3; i < arguments.size(); i++)
        {
            String tag = text(arguments, i);
            Identifier id = Identifier.tryParse(tag);
            boolean matches = tag.equals("water") ? state.getFluidState().is(FluidTags.WATER)
                : id != null && (state.is(TagKey.create(Registries.BLOCK, id)) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().equals(tag));
            result = all ? result && matches : result || matches;
        }
        return bool(result);
    }

    private Object bone(String name, boolean transform)
    {
        if (name.startsWith("egjh9")) name = name.substring(5);
        RigBone bone = this.model == null ? null : this.model.getBone(BONES.getOrDefault(name, name));
        Map<String, Object> result = new LinkedHashMap<>();
        if (bone == null)
        {
            Map<String, Object> zero = Map.of("x", 0D, "y", 0D, "z", 0D);
            return transform ? Map.of("t", zero, "r", zero, "s", Map.of("x", 1D, "y", 1D, "z", 1D)) : zero;
        }
        Vector3f origin = ControllerBoneTransforms.origin(bone);
        /* Bedrock measures it down from the neck, and X is mirrored in BBS. */
        if (!transform) return Map.of("x", (double) -origin.x, "y", 24D - origin.y, "z", (double) origin.z);
        Matrix4f matrix = ControllerBoneTransforms.matrix(bone, this.pose);
        Vector3f position = matrix.getTranslation(new Vector3f());
        Vector3f rotation = ControllerBoneTransforms.eulerZYX(matrix.getUnnormalizedRotation(new Quaternionf())).mul((float) (180D / Math.PI));
        Vector3f scale = matrix.getScale(new Vector3f());
        result.put("t", Map.of("x", (double) position.x, "y", (double) position.y, "z", (double) position.z));
        result.put("r", Map.of("x", (double) -rotation.x, "y", (double) -rotation.y, "z", (double) rotation.z));
        result.put("s", Map.of("x", (double) scale.x, "y", (double) scale.y, "z", (double) scale.z));
        return result;
    }
}
