package com.shnyak.viewpie.data

data class StatusDto(
    val paused: Boolean? = null,
    val pause_off_screen: Boolean? = null,
    val screen_off: Boolean? = null,
    val debug_overlay: Boolean? = null,
    val active_panel: String? = null,
    val active_panel_name: String? = null,
    val startup_panel: String? = null,
    val screen_boot_mode: String? = null,
    val fullscreen_camera: String? = null,
    val cameras: List<String> = emptyList(),
    val layout: String? = null,
    val spacing: Int? = null,
    val uptime_seconds: Long? = null,
    val cpu_temp_c: Double? = null,
    val cpu_load_percent: Double? = null,
    val load_average_1m: Double? = null,
    val active_streams: Int? = null,
    val panels_count: Int? = null,
    val software_version: String? = null,
    val software_build_date: String? = null,
    val restart_available: Boolean = false,
    val decoder_status: List<DecoderStatusDto> = emptyList(),
    val hardware_decoder_limit: Int? = null,
    val hardware_decoder_count: Int? = null,
    val software_decoder_count: Int? = null,
    val unknown_decoder_count: Int? = null
)

data class DecoderStatusDto(
    val camera: String,
    val decoder: String? = null,
    val mode: String? = null,
    val state: String? = null,
    val fallback_reason: String? = null
)

data class PanelsResponse(val panels: List<PanelSummaryDto> = emptyList(), val active: String? = null)
data class PanelSummaryDto(val id: String, val name: String? = null, val camera_count: Int? = null)
data class PanelDetailDto(
    val id: String? = null,
    val name: String? = null,
    val layout: String? = null,
    val viewports: List<ViewportDto> = emptyList()
)
data class ViewportDto(val slot: String, val feeds: List<String> = emptyList())
data class CameraDto(
    val name: String,
    val url: String? = null,
    val fullscreen_url: String? = null,
    val decoder: String? = null,
    val ref_count: Int? = null,
    val running: Boolean? = null
)
data class CameraMutation(
    val name: String,
    val url: String,
    val fullscreen_url: String = "",
    val decoder: String = "auto"
)
data class PanelMutation(
    val name: String,
    val layout: String,
    val viewports: List<ViewportDto>
)
data class PanelCreateMutation(
    val id: String,
    val name: String,
    val layout: String,
    val viewports: List<ViewportDto>
)
data class PanelOrderMutation(val order: List<String>)
data class SettingsDto(
    val spacing: Int = 0,
    val pause_off_screen: Boolean = false,
    val debug_overlay: Boolean = false,
    val background: String = "#000000",
    val rotation_interval: Long = 20,
    val fullscreen_timeout: Long = 600,
    val hardware_decoder_limit: Int = 6,
    val startup_panel: String? = null,
    val screen_boot_mode: String = "restore"
)
data class CameraTestDto(val ok: Boolean = false, val latency_ms: Long? = null, val error: String? = null)
data class UpdateCheckDto(
    val installed_version: String? = null,
    val latest_version: String? = null,
    val update_available: Boolean = false,
    val can_install: Boolean = false,
    val manual_check_required: Boolean = false,
    val message: String? = null,
    val update_check_status: String? = null,
    val update_check_message: String? = null
)
data class UpdateStatusDto(
    val status: String? = null,
    val phase: String? = null,
    val message: String? = null,
    val error: String? = null,
    val log: String? = null,
    val started_at: String? = null,
    val updated_at: String? = null,
    val finished_at: String? = null,
    val exit_code: Int? = null,
    val version: String? = null,
    val architecture: String? = null,
    val progress_percent: Int? = null,
    val downloaded_bytes: Long? = null,
    val total_bytes: Long? = null
)
