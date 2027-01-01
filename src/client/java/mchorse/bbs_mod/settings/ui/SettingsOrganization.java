package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;
import java.util.Map;

/** UI-only sidebar groups and option subcategories; preserves existing settings.json keys. */
public final class SettingsOrganization
{
    public record SidebarGroup(String id, IKey title, Icon icon, List<String> categoryIds)
    {}

    public record Subcategory(String id, IKey title, List<String> valueIds)
    {}

    public static final SidebarGroup OTHER_GROUP = new SidebarGroup("other", UIKeys.CONFIG_GROUP_OTHER, Icons.PROPERTIES, List.of());

    public static final List<SidebarGroup> SIDEBAR_GROUPS = List.of(
        new SidebarGroup("ui", UIKeys.CONFIG_GROUP_UI, Icons.GEAR,
            List.of("appearance", "background", "scrollbars", "tutorials")),
        new SidebarGroup("editors", UIKeys.CONFIG_GROUP_EDITORS, Icons.CAMERA,
            List.of("editor", "timeline_toolbar", "gizmos", "replays", "model_blocks", "entity_selectors", "behaviors", "compatibility")),
        new SidebarGroup("capture", UIKeys.CONFIG_GROUP_CAPTURE, Icons.VIDEO_CAMERA,
            List.of("video", "recording", "audio")),
        new SidebarGroup("rendering", UIKeys.CONFIG_GROUP_RENDERING, Icons.LIGHT,
            List.of("chroma_sky", "multiskin", "iris_improvements", "shader_curves", "dynamic_lights", "dc")),
        new SidebarGroup("network", UIKeys.CONFIG_GROUP_NETWORK, Icons.SERVER,
            List.of("coop", "cdn", "server", "mcp", "developer"))
    );

    private static final int[] SUBCATEGORY_ACCENTS = {
        0xFF3A86FF,
        0xFF00C49A,
        0xFF9932CC,
        0xFFFF8C00
    };

    private static final Map<String, List<Subcategory>> SUBCATEGORIES = Map.ofEntries(
        Map.entry("appearance", List.of(
            new Subcategory("theme", UIKeys.CONFIG_SUB_THEME, List.of(
                "language", "primary_color", "secondary_color", "colored_ui", "background_brightness", "surface_blur",
                "ui_animations", "click_sound"
            )),
            new Subcategory("workspace", UIKeys.CONFIG_SUB_WORKSPACE, List.of(
                "ui_scale", "tooltip_style", "task_bar_position", "force_qwerty",
                "ui_font", "ui_font_size", "trackpad_increments", "trackpad_scrolling", "hsv_color_picker",
                "favorite_colors", "recent_colors", "world_gamma_override", "world_gamma_percent", "world_sun_path_rotation"
            )),
            new Subcategory("models", UIKeys.CONFIG_SUB_MODELS, List.of(
                "fov", "model_preview_mode", "preview_equipment", "apply_model_bone_filters",
                "uniform_scale", "auto_spectator_in_editors", "auto_morph", "texture_default_path"
            )),
            new Subcategory("timeline", UIKeys.CONFIG_SUB_TIMELINE, List.of(
                "track_lines", "track_width", "track_opacity", "body_parts_collapsed",
                "clip_auto_name", "clip_type_labels", "keyframe_default_shape",
                "keyframe_preview_color", "keyframe_preview_opacity",
                "keyframe_default_interpolation_enabled", "keyframe_default_interpolation",
                "keyframe_default_model_interpolation", "path_default_interpolation",
                "disabled_sheets"
            ))
        )),
        Map.entry("background", List.of(
            new Subcategory("style", UIKeys.CONFIG_SUB_BACKGROUND_STYLE, List.of(
                "style", "color", "secondary_color", "dim"
            )),
            new Subcategory("image", UIKeys.CONFIG_SUB_BACKGROUND_IMAGE, List.of(
                "image", "image_fit"
            )),
            new Subcategory("effects", UIKeys.CONFIG_SUB_BACKGROUND_EFFECTS, List.of(
                "particles", "parallax", "cursor_glow", "speed", "intensity"
            ))
        )),
        Map.entry("gizmos", List.of(
            new Subcategory("general", UIKeys.CONFIG_SUB_GIZMO_GENERAL, List.of(
                "gizmos", "gizmos_world_rendering", "gizmo_toolbar", "gizmo_toolbar_horizontal", "form_gizmo_toolbar",
                "gizmo_default_mode", "gizmo_style", "gizmo_hide_inactive_handles",
                "screen_clip_gizmo", "pose_pre_keyframes"
            )),
            new Subcategory("axes", UIKeys.CONFIG_SUB_GIZMO_AXES, List.of(
                "axes_scale", "axes_thickness", "gizmo_opacity", "gizmo_hitbox",
                "gizmo_plane_size", "gizmo_hover_tolerance", "gizmo_keep_screen_size",
                "gizmo_keep_screen_size_min", "gizmo_flip_axes", "disable_pivot_transform", "gizmo_y_axis_horizontal",
                "gizmo_guide_length", "gizmo_guide_thickness", "gizmo_guide_opacity",
                "stencil_highlight_color", "model_picking_color", "model_alt_picking_color",
                "model_alt_picking_multiple_colors"
            )),
            new Subcategory("handles", UIKeys.CONFIG_SUB_GIZMO_HANDLES, List.of(
                "gizmo_show_translate", "gizmo_show_scale", "gizmo_show_rotate",
                "gizmo_show_view_rotate", "gizmo_show_sphere", "gizmo_full_rotation_rings",
                "gizmo_trackball_scale", "rotate_3d_sphere_mode", "trackball_sensitivity",
                "gizmo_direct_drag", "gizmo_translate_speed", "snap_translate", "snap_rotate", "snap_scale"
            )),
            new Subcategory("debug", UIKeys.CONFIG_SUB_GIZMO_DEBUG, List.of(
                "ik_debug", "physics_debug"
            ))
        )),
        Map.entry("editor", List.of(
            new Subcategory("camera", UIKeys.CONFIG_SUB_EDITOR_CAMERA, List.of(
                "speed", "angle_speed", "horizontal_flight", "flight_free_look",
                "rotation_2", "orbit_movement_requires_flight", "orbit_restrict_to_viewport",
                "orbit_smooth_transition", "orbit_transition_duration", "player_follows_camera"
            )),
            new Subcategory("playback", UIKeys.CONFIG_SUB_EDITOR_PLAYBACK, List.of(
                "duration", "jump", "loop", "realtime_keyframes", "mute_render_audio_clips", "display_time", "snap_to_markers",
                "clip_preview", "rewind",
                "merge_replay_properties", "onion_skin"
            )),
            new Subcategory("preview", UIKeys.CONFIG_SUB_EDITOR_PREVIEW, List.of(
                "preview_size_mode", "preview_custom_width", "preview_custom_height",
                "preview_resolution_scale", "guides_color", "rule_of_thirds",
                "center_lines", "crosshair", "safe_margins", "safe_margins_color", "sensor_width", "passepartout_opacity", "viewport_toolbar"
            )),
            new Subcategory("layout", UIKeys.CONFIG_SUB_EDITOR_LAYOUT, List.of(
                "layout", "periodic_save", "minutes_backup", "max_backups", "film_status_icons", "import_mode", "using_in_memory_clipboard"
            ))
        )),
        Map.entry("video", List.of(
            new Subcategory("encoder", UIKeys.CONFIG_SUB_VIDEO_ENCODER, List.of(
                "encoder_path", "log", "world_export_resize_window"
            )),
            new Subcategory("export", UIKeys.CONFIG_SUB_VIDEO_EXPORT, List.of(
                "settings"
            ))
        )),
        Map.entry("recording", List.of(
            new Subcategory("session", UIKeys.CONFIG_SUB_RECORDING_SESSION, List.of(
                "countdown", "camera_preview", "camera_preview_playing", "camera_preview_future_count", "swipe_damage", "eating_arm_animation"
            )),
            new Subcategory("overlays", UIKeys.CONFIG_SUB_RECORDING_OVERLAYS, List.of(
                "overlays", "transform_overlays", "pose_overlays"
            )),
            new Subcategory("capture", UIKeys.CONFIG_SUB_RECORDING_CAPTURE, List.of(
                "auto_capture_mobs", "auto_capture_projectiles", "auto_capture_mob_actions", "vanilla_mob_playback_default",
                "mob_nbt_texture_mods", "hide_captured_entities",
                "mob_capture_on_alt"
            ))
        )),
        Map.entry("replays", List.of(
            new Subcategory("actors", UIKeys.CONFIG_SUB_REPLAYS_ACTORS, List.of(
                "actor_pause_animations", "actor_paused_run_in_place", "actor_paused_swipe_loop",
                "actor_damage_flash", "actor_damage_animation", "sync_death_timeline",
                "replay_marked_bones_only",
                "replay_hud", "replay_hud_position", "replay_hud_display_name", "compacted_options"
            )),
            new Subcategory("effects", UIKeys.CONFIG_SUB_REPLAYS_EFFECTS, List.of(
                "replay_sprint_particles", "replay_step_sound", "mob_step_sounds",
                "replay_fp_bobbing_intensity", "replay_fp_bobbing_frequency", "fluid_realistic_model_interaction"
            ))
        )),
        Map.entry("audio", List.of(
            new Subcategory("waveform", UIKeys.CONFIG_SUB_AUDIO_WAVEFORM, List.of(
                "waveform_density", "waveform_width", "waveform_height"
            )),
            new Subcategory("visibility", UIKeys.CONFIG_SUB_AUDIO_VISIBILITY, List.of(
                "waveform_visible_preview", "waveform_visible_keyframes",
                "waveform_filename", "waveform_time", "waveform_preview_combined"
            ))
        )),
        Map.entry("cdn", List.of(
            new Subcategory("connection", UIKeys.CONFIG_SUB_CDN_CONNECTION, List.of(
                "url", "token"
            )),
            new Subcategory("sync", UIKeys.CONFIG_SUB_CDN_SYNC, List.of(
                "download", "upload", "receive", "progress_bar", "progress_bar_always"
            ))
        )),
        Map.entry("server", List.of(
            new Subcategory("auto", UIKeys.CONFIG_SUB_SERVER_AUTO, List.of(
                "auto_sync", "auto_sync_cooldown_sec", "asset_sync_max_mb"
            )),
            new Subcategory("bandwidth", UIKeys.CONFIG_SUB_SERVER_BANDWIDTH, List.of(
                "asset_send_interval_ms", "asset_send_batch_kb", "asset_egress_kbps",
                "asset_upload_interval_ms", "asset_upload_batch_kb", "asset_upload_kbps"
            ))
        ))
    );

    public static String groupIdForCategory(String categoryId)
    {
        if (categoryId == null)
        {
            return OTHER_GROUP.id();
        }

        for (SidebarGroup group : SIDEBAR_GROUPS)
        {
            if (group.categoryIds().contains(categoryId))
            {
                return group.id();
            }
        }

        return OTHER_GROUP.id();
    }

    public static List<Subcategory> getSubcategories(String categoryId)
    {
        return SUBCATEGORIES.getOrDefault(categoryId, List.of());
    }

    public static int accentColor(int index, int primaryColor)
    {
        if (index <= 0)
        {
            return primaryColor;
        }

        return SUBCATEGORY_ACCENTS[index % SUBCATEGORY_ACCENTS.length];
    }

    private SettingsOrganization()
    {}
}
