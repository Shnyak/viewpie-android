package com.shnyak.viewpie

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shnyak.viewpie.data.ApiFactory
import com.shnyak.viewpie.data.CameraDto
import com.shnyak.viewpie.data.PanelDetailDto
import com.shnyak.viewpie.data.PanelSummaryDto
import com.shnyak.viewpie.data.SettingsDto
import com.shnyak.viewpie.data.StatusDto
import com.shnyak.viewpie.data.ViewpieApi
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ViewpieApp() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewpieApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("viewpie_connection", Context.MODE_PRIVATE)
    }
    val securePreferences = remember(context) {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        EncryptedSharedPreferences.create(
            "viewpie_secure", masterKeyAlias, context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
    var host by remember { mutableStateOf(preferences.getString("host", "192.168.1.87") ?: "192.168.1.87") }
    var port by remember { mutableStateOf(preferences.getString("port", "8080") ?: "8080") }
    var profileName by remember { mutableStateOf(preferences.getString("profile_name", "RegMon01") ?: "RegMon01") }
    var apiToken by remember { mutableStateOf(securePreferences.getString("api_token", "") ?: "") }
    val profileType = remember { object : TypeToken<List<DeviceProfile>>() {}.type }
    var profiles by remember {
        mutableStateOf(runCatching {
            Gson().fromJson<List<DeviceProfile>>(securePreferences.getString("profiles", "[]"), profileType) ?: emptyList()
        }.getOrDefault(emptyList()))
    }
    var profilesExpanded by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Введите адрес Raspberry Pi") }
    var status by remember { mutableStateOf<StatusDto?>(null) }
    var panels by remember { mutableStateOf<List<PanelSummaryDto>>(emptyList()) }
    var cameras by remember { mutableStateOf<List<CameraDto>>(emptyList()) }
    var settings by remember { mutableStateOf<SettingsDto?>(null) }
    var selected by remember { mutableStateOf("Обзор") }
    var selectedPanel by remember { mutableStateOf<PanelDetailDto?>(null) }
    var activePanelId by remember { mutableStateOf<String?>(null) }
    var mirrorMode by remember { mutableStateOf(false) }
    var mirrorPanel by remember { mutableStateOf<PanelDetailDto?>(null) }
    var mirrorCameraName by remember { mutableStateOf<String?>(null) }
    var selectedCamera by remember { mutableStateOf<CameraDto?>(null) }
    var phoneFullscreen by remember { mutableStateOf(false) }
    var fullscreenDuration by remember { mutableStateOf("60") }
    var cameraTests by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var savingSettings by remember { mutableStateOf(false) }
    var restartToken by remember { mutableStateOf("") }
    var showRestartConfirmation by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var api by remember { mutableStateOf<ViewpieApi?>(null) }

    suspend fun refresh(client: ViewpieApi) {
        status = client.status()
        activePanelId = status?.active_panel
        panels = client.panels().panels
        cameras = client.cameras()
    }

    fun connect() {
        scope.launch {
            try {
                val client = ApiFactory.create(host, port.toInt(), apiToken)
                refresh(client)
                settings = client.settings()
                api = client
                connected = true
                preferences.edit().putString("host", host).putString("port", port)
                    .putString("profile_name", profileName).apply()
                securePreferences.edit().putString("api_token", apiToken).apply()
                val saved = DeviceProfile(profileName.ifBlank { host }, host, port, apiToken)
                profiles = (profiles.filterNot { it.name == saved.name } + saved)
                securePreferences.edit().putString("profiles", Gson().toJson(profiles)).apply()
                restartToken = apiToken
                message = "Подключено к Viewpie: ${saved.name}"
            } catch (e: Exception) {
                connected = false
                api = null
                message = "Ошибка подключения: ${e.message ?: "проверьте адрес и порт"}"
            }
        }
    }

    LaunchedEffect(Unit) {
        if (preferences.contains("host")) connect()
    }

    LaunchedEffect(api, connected) {
        val client = api
        if (connected && client != null) {
            while (true) {
                delay(5000)
                runCatching { refresh(client) }
                    .onFailure { message = "Потеряна связь: ${it.message ?: "ошибка API"}" }
            }
        }
    }

    if (showRestartConfirmation) {
        AlertDialog(
            onDismissRequest = { showRestartConfirmation = false },
            title = { Text("Перезагрузить Raspberry Pi?") },
            text = { Text("Вывод Viewpie прервётся. Дождитесь перезапуска Raspberry Pi и сервиса.") },
            confirmButton = {
                TextButton(onClick = {
                    showRestartConfirmation = false
                    scope.launch {
                        runCatching { api?.restart("Bearer $restartToken") }
                            .onSuccess { message = "Команда перезагрузки принята" }
                            .onFailure { message = "Перезагрузка не выполнена: ${it.message}" }
                        restartToken = ""
                    }
                }) { Text("Перезагрузить") }
            },
            dismissButton = {
                TextButton(onClick = { showRestartConfirmation = false }) { Text("Отмена") }
            }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Viewpie") }) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 2.dp)
                ) {
                    listOf(
                        listOf("Обзор", "Панели", "Камеры"),
                        listOf("Монитор", "Управление", "Настройки")
                    ).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth()) {
                            rowItems.forEach { item ->
                                NavigationBarItem(
                                    modifier = Modifier.weight(1f).height(52.dp),
                                    selected = selected == item,
                                    onClick = { selected = item },
                                    icon = {},
                                    alwaysShowLabel = true,
                                    label = {
                                        Text(
                                            item,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Устройство: $profileName", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { profilesExpanded = true }) { Text("Выбрать") }
                DropdownMenu(expanded = profilesExpanded, onDismissRequest = { profilesExpanded = false }) {
                    profiles.forEach { profile ->
                        DropdownMenuItem(text = { Text(profile.name) }, onClick = {
                            profileName = profile.name; host = profile.host; port = profile.port; apiToken = profile.token
                            profilesExpanded = false; connected = false; api = null
                            status = null; panels = emptyList(); cameras = emptyList(); settings = null
                            preferences.edit().putString("host", host).putString("port", port)
                                .putString("profile_name", profileName).apply()
                            securePreferences.edit().putString("api_token", apiToken).apply()
                            message = "Подключаюсь к ${profile.name}…"
                            scope.launch { delay(100); connect() }
                        })
                    }
                }
            }
            Button(onClick = { connect() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (connected) "Переподключиться" else "Подключиться")
            }
            Text(message, style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()

            when (selected) {
                "Обзор" -> {
                    Text("Состояние Viewpie", style = MaterialTheme.typography.titleLarge)
                    if (!mirrorMode) {
                        Button(
                            enabled = connected,
                            onClick = {
                                scope.launch {
                                    val fullscreen = status?.fullscreen_camera
                                    if (!fullscreen.isNullOrBlank()) {
                                        mirrorCameraName = fullscreen
                                        mirrorPanel = null
                                        mirrorMode = true
                                    } else {
                                        val panelId = activePanelId
                                        if (panelId == null) message = "Сервер не сообщил активную панель"
                                        else runCatching { api?.panel(panelId) }
                                            .onSuccess { detail ->
                                                if (detail != null) { mirrorPanel = detail; mirrorCameraName = null; mirrorMode = true }
                                                else message = "Не удалось загрузить активную панель"
                                            }
                                            .onFailure { message = "Ошибка просмотра: ${it.message}" }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Как на HDMI-мониторе") }
                    } else {
                        Text("Предпросмотр активного вывода", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { mirrorMode = false; mirrorPanel = null; mirrorCameraName = null }) { Text("Закрыть предпросмотр") }
                        if (mirrorCameraName != null) {
                            val cam = cameras.firstOrNull { it.name == mirrorCameraName }
                            val url = cam?.fullscreen_url ?: cam?.url
                            if (!url.isNullOrBlank()) RtspCameraPlayer(url, Modifier.fillMaxWidth().height(240.dp))
                            else Text("Не удалось найти RTSP-поток полноэкранной камеры: ${mirrorCameraName}")
                        } else if (mirrorPanel != null) {
                            Text(mirrorPanel?.name ?: "Активная панель")
                            PanelGridPreview(mirrorPanel!!, cameras, settings?.rotation_interval ?: 0L)
                        }
                    }
                    InfoLine("Подключение", if (connected) "Активно" else "Нет")
                    InfoLine("Активная панель", status?.active_panel_name ?: status?.active_panel ?: "—")
                    InfoLine("Полноэкранная камера", status?.fullscreen_camera ?: "—")
                    InfoLine("Камер в конфигурации", status?.cameras?.size?.toString() ?: "—")
                    InfoLine("Активных потоков", status?.active_streams?.toString() ?: "—")
                    InfoLine("Панелей", status?.panels_count?.toString() ?: "—")
                    InfoLine("Версия Viewpie", status?.software_version ?: "—")
                    InfoLine("Дата сборки", status?.software_build_date ?: "—")
                    val decoderRows = status?.decoder_status.orEmpty()
                    val hardwareCount = decoderRows.count { it.state == "active" && it.mode == "hardware" }
                    val softwareCount = decoderRows.count { it.state == "active" && it.mode == "software" }
                    val unknownCount = decoderRows.count { it.state != "paused" && (it.state != "active" || it.mode !in listOf("hardware", "software")) }
                    InfoLine("Аппаратные декодеры", hardwareCount.toString())
                    InfoLine("Программные декодеры", softwareCount.toString())
                    InfoLine("Неопределённые декодеры", unknownCount.toString())
                    if (cameras.isNotEmpty()) {
                        Text("Состояние декодеров по камерам", style = MaterialTheme.typography.titleMedium)
                        cameras.forEach { camera ->
                            val decoder = decoderRows.firstOrNull { it.camera == camera.name }
                            InfoLine(
                                camera.name,
                                if (decoder == null) "unknown" else "${decoder.mode ?: "?"} · ${decoder.state ?: "?"}" +
                                    (decoder.fallback_reason?.let { " · $it" } ?: "")
                            )
                        }
                    }
                    InfoLine("Температура CPU", status?.cpu_temp_c?.let { "${it} °C" } ?: "Нет данных")
                    InfoLine("Загрузка CPU", status?.cpu_load_percent?.let { "%.1f%%".format(it) } ?: "Нет данных")
                    InfoLine("Load Average (1 мин)", status?.load_average_1m?.let { "%.2f".format(it) } ?: "Нет данных")
                    InfoLine("Время работы", status?.uptime_seconds?.let { formatUptime(it) } ?: "—")
                    InfoLine("Пауза Viewpie", if (status?.paused == true) "Включена" else "Выключена")
                    InfoLine("Физический экран", when (status?.screen_off) {
                        true -> "Выключен"
                        false -> "Включён"
                        null -> "Нет данных"
                    })
                    Text("Состояние обновляется автоматически каждые 5 секунд.")
                    if (status?.cpu_load_percent == null || status?.load_average_1m == null) {
                        Text("Метрики CPU и Load Average требуют обновлённой версии сервера Viewpie.")
                    }
                }
                "Панели" -> {
                    if (selectedPanel != null) {
                        Text(selectedPanel?.name ?: selectedPanel?.id ?: "Просмотр панели", style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = { selectedPanel = null }) { Text("К списку панелей") }
                        Text("Независимый просмотр на телефоне. HDMI-монитор не переключается.")
                        PanelGridPreview(panel = selectedPanel!!, cameras = cameras, rotationInterval = settings?.rotation_interval ?: 0L)
                    } else {
                        Text("Существующие панели", style = MaterialTheme.typography.titleLarge)
                        if (panels.isEmpty()) Text("Панели не найдены")
                        panels.forEach { panel ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(panel.name ?: panel.id, style = MaterialTheme.typography.titleMedium)
                                    Text("ID: ${panel.id} · камер: ${panel.camera_count ?: "—"}")
                                    Button(
                                        enabled = connected,
                                        onClick = {
                                            scope.launch {
                                                runCatching { api?.panel(panel.id) }
                                                    .onSuccess { detail ->
                                                        if (detail != null) selectedPanel = detail
                                                        else message = "Не удалось получить конфигурацию панели"
                                                    }
                                                    .onFailure { message = "Ошибка загрузки панели: ${it.message}" }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Независимый просмотр на телефоне") }
                                    OutlinedButton(
                                        enabled = connected,
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    if (status?.paused == true) api?.resume()
                                                    api?.grid()
                                                    api?.activatePanel(panel.id)
                                                }
                                                    .onSuccess { message = "Команда переключения HDMI отправлена" }
                                                    .onFailure { message = "Ошибка: ${it.message}" }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Показать эту панель на HDMI") }
                                }
                            }
                        }
                    }
                }
                "Камеры" -> {
                    if (selectedCamera != null) {
                        Text(selectedCamera?.name ?: "Камера", style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = { selectedCamera = null }) { Text("К списку камер") }
                        val streamUrl = selectedCamera?.url
                        var useMainStream by remember(selectedCamera?.name) { mutableStateOf(false) }
                        val phoneStreamUrl = if (useMainStream) selectedCamera?.fullscreen_url ?: streamUrl else streamUrl
                        if (!streamUrl.isNullOrBlank()) {
                            if (!selectedCamera?.fullscreen_url.isNullOrBlank()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Поток высокого разрешения")
                                    Switch(checked = useMainStream, onCheckedChange = { useMainStream = it })
                                }
                            }
                            RtspCameraPlayer(phoneStreamUrl ?: streamUrl, Modifier.fillMaxWidth().height(240.dp))
                            OutlinedButton(onClick = { phoneFullscreen = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("Во весь экран телефона")
                            }
                            if (phoneFullscreen) {
                                FullscreenRtspDialog(phoneStreamUrl ?: streamUrl) { phoneFullscreen = false }
                            }
                        } else Text("Для этой камеры не задан RTSP URL.")
                        Text("Независимый просмотр: HDMI-вывод Viewpie не меняется.")
                    } else {
                        Text("Камеры", style = MaterialTheme.typography.titleLarge)
                        if (cameras.isEmpty()) Text("Камеры не найдены")
                        cameras.forEach { camera ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text(camera.name, style = MaterialTheme.typography.titleMedium)
                                    Text(if (camera.running == true) "Декодер используется Viewpie" else "Декодер Viewpie не запущен")
                                    Text("Использований панелями: ${camera.ref_count ?: 0}")
                                    Button(
                                        enabled = !camera.url.isNullOrBlank(),
                                        onClick = { selectedCamera = camera },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Смотреть на телефоне") }
                                    OutlinedButton(
                                        enabled = connected,
                                        onClick = {
                                            scope.launch {
                                                cameraTests = cameraTests + (camera.name to "Проверка…")
                                                runCatching { api?.testCamera(camera.name) }
                                                    .onSuccess { result ->
                                                        cameraTests = cameraTests + (camera.name to when {
                                                            result == null -> "Нет ответа API"
                                                            result.ok -> "Доступна · ${result.latency_ms ?: "?"} мс"
                                                            else -> "Ошибка: ${result.error ?: "поток недоступен"}"
                                                        })
                                                    }
                                                    .onFailure {
                                                        cameraTests = cameraTests + (camera.name to "Ошибка: ${it.message}")
                                                    }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Проверить подключение камеры") }
                                    cameraTests[camera.name]?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    OutlinedButton(
                                        enabled = connected,
                                        onClick = {
                                            scope.launch {
                                                val seconds = fullscreenDuration.toLongOrNull()
                                                if (seconds == null || (seconds != 0L && seconds !in 10L..3600L)) {
                                                    message = "Укажите 0 (таймаут из настроек) или от 10 до 3600 секунд"
                                                } else {
                                                    val body = if (seconds == 0L) mapOf("camera" to camera.name)
                                                        else mapOf("camera" to camera.name, "duration_seconds" to seconds)
                                                    runCatching {
                                                        if (status?.paused == true) api?.resume()
                                                        api?.fullscreen(body)
                                                    }
                                                        .onSuccess { message = "Камера отправлена на HDMI" }
                                                        .onFailure { message = "Не удалось включить fullscreen: ${it.message}" }
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Показать на HDMI во весь экран") }
                                }
                            }
                        }
                    }
                }
                "Монитор" -> {
                    Text("Управление HDMI-монитором", style = MaterialTheme.typography.titleLarge)
                    InfoLine("Состояние", if (status?.paused == true) "Пауза" else "Активен")
                    Button(
                        enabled = connected && status?.paused == true,
                        onClick = {
                            scope.launch {
                                runCatching { api?.resume() }
                                    .onSuccess { message = "Вывод возобновлён"; runCatching { api?.let { refresh(it) } } }
                                    .onFailure { message = "Ошибка: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Возобновить вывод") }
                    OutlinedButton(
                        enabled = connected && status?.paused != true,
                        onClick = {
                            scope.launch {
                                runCatching { api?.pause() }
                                    .onSuccess { message = "Пауза Viewpie включена"; runCatching { api?.let { refresh(it) } } }
                                    .onFailure { message = "Ошибка: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Пауза / чёрный кадр Viewpie") }
                    OutlinedButton(
                        enabled = connected && status?.paused != true,
                        onClick = {
                            scope.launch {
                                runCatching { api?.grid() }
                                    .onSuccess { message = "Возврат к сетке выполнен"; runCatching { api?.let { refresh(it) } } }
                                    .onFailure { message = "Ошибка: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Вернуться из fullscreen к сетке") }
                    OutlinedButton(
                        enabled = connected,
                        onClick = {
                            scope.launch {
                                runCatching { api?.let { refresh(it) } }
                                    .onSuccess { message = "Состояние обновлено" }
                                    .onFailure { message = "Ошибка: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Обновить состояние") }
                    Text("Для запуска камеры на HDMI выберите её в разделе «Камеры».")
                    Text("Пауза Viewpie выводит чёрный кадр и останавливает декодеры; это не отключение питания дисплея.")
                    HorizontalDivider()
                    Text("Перезагрузка Raspberry Pi", style = MaterialTheme.typography.titleMedium)
                    if (status?.restart_available == true) {
                        OutlinedTextField(
                            value = restartToken, onValueChange = { restartToken = it },
                            label = { Text("Токен перезагрузки") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = connected && restartToken.isNotBlank(),
                            onClick = { showRestartConfirmation = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Перезагрузить Raspberry Pi") }
                    } else {
                        Text("Сервер не сообщил о доступности защищённого API перезагрузки. Нужна серверная версия с VIEWPIE_RESTART_TOKEN.")
                    }
                }
                "Управление" -> {
                    ManagementScreen(
                        api = api,
                        cameras = cameras,
                        panels = panels,
                        apiToken = apiToken,
                        onRefresh = { scope.launch { runCatching { api?.let { refresh(it) } } } },
                        onMessage = { message = it }
                    )
                }
                "Настройки" -> {
                    Text("Профиль устройства", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(host, { host = it }, label = { Text("IP / адрес Raspberry Pi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Порт API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(profileName, { profileName = it }, label = { Text("Название Raspberry Pi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(apiToken, { apiToken = it }, label = { Text("API-токен / токен перезагрузки") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        val saved = DeviceProfile(profileName.ifBlank { host }, host, port, apiToken)
                        profiles = profiles.filterNot { it.name == saved.name } + saved
                        preferences.edit().putString("host", host).putString("port", port)
                            .putString("profile_name", profileName).apply()
                        securePreferences.edit().putString("api_token", apiToken)
                            .putString("profiles", Gson().toJson(profiles)).apply()
                        message = "Профиль устройства сохранён"
                    }, modifier = Modifier.fillMaxWidth()) { Text("Сохранить профиль устройства") }
                    if (profiles.isNotEmpty()) {
                        Text("Сохранённые устройства: ${profiles.joinToString { it.name }}")
                    }
                    HorizontalDivider()
                    Text("Настройки Viewpie", style = MaterialTheme.typography.titleLarge)
                    val current = settings
                    if (current == null) {
                        Text("Настройки загружаются после подключения.")
                        Button(enabled = connected, onClick = {
                            scope.launch {
                                runCatching { api?.settings() }
                                    .onSuccess { settings = it }
                                    .onFailure { message = "Ошибка загрузки настроек: ${it.message}" }
                            }
                        }) { Text("Загрузить настройки") }
                    } else {
                        Text("Интервал сетки / переключения: ${current.rotation_interval} с")
                        var rotationText by remember(current.rotation_interval) { mutableStateOf(current.rotation_interval.toString()) }
                        OutlinedTextField(
                            value = rotationText, onValueChange = { rotationText = it.filter(Char::isDigit) },
                            label = { Text("Интервал ротации, секунды") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Таймаут полноэкранного режима: ${current.fullscreen_timeout} с")
                        var timeoutText by remember(current.fullscreen_timeout) { mutableStateOf(current.fullscreen_timeout.toString()) }
                        OutlinedTextField(
                            value = timeoutText, onValueChange = { timeoutText = it.filter(Char::isDigit) },
                            label = { Text("Таймаут fullscreen, секунды") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        var spacing by remember(current.spacing) { mutableFloatStateOf(current.spacing.toFloat()) }
                        Text("Отступ между камерами: ${spacing.toInt()}")
                        Slider(value = spacing, onValueChange = { spacing = it }, valueRange = 0f..20f, steps = 19)
                        var pauseOffScreen by remember(current.pause_off_screen) { mutableStateOf(current.pause_off_screen) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Пауза, когда экран выключен")
                            Switch(checked = pauseOffScreen, onCheckedChange = { pauseOffScreen = it })
                        }
                        var debugOverlay by remember(current.debug_overlay) { mutableStateOf(current.debug_overlay) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Диагностическая информация")
                            Switch(checked = debugOverlay, onCheckedChange = { debugOverlay = it })
                        }
                        var decoderLimit by remember(current.hardware_decoder_limit) { mutableFloatStateOf(current.hardware_decoder_limit.toFloat()) }
                        Text("Лимит аппаратных декодеров: ${decoderLimit.toInt()}")
                        Slider(value = decoderLimit, onValueChange = { decoderLimit = it }, valueRange = 0f..16f, steps = 15)
                        var startupPanel by remember(current.startup_panel) { mutableStateOf(current.startup_panel.orEmpty()) }
                        OutlinedTextField(startupPanel, { startupPanel = it }, label = { Text("Стартовая панель (ID)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        var screenBootMode by remember(current.screen_boot_mode) { mutableStateOf(current.screen_boot_mode) }
                        Text("Поведение экрана после подачи питания")
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("always_on", "always_off", "restore").forEach { mode ->
                                FilterChip(selected = screenBootMode == mode, onClick = { screenBootMode = mode }, label = { Text(when(mode) { "always_on" -> "Вкл."; "always_off" -> "Выкл."; else -> "Последнее" }) })
                            }
                        }
                        var background by remember(current.background) { mutableStateOf(current.background) }
                        OutlinedTextField(
                            value = background, onValueChange = { background = it },
                            label = { Text("Цвет фона (например #000000)") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = connected && !savingSettings,
                            onClick = {
                                val rotation = rotationText.toLongOrNull()
                                val timeout = timeoutText.toLongOrNull()
                                if (rotation == null || rotation !in 5L..3600L || rotation % 5L != 0L ||
                                    timeout == null || timeout !in 10L..3600L || timeout % 10L != 0L ||
                                    spacing.toInt() !in 0..20 || background.isBlank()) {
                                    message = "Проверьте настройки: ротация 5–3600 с (шаг 5), fullscreen 10–3600 с (шаг 10), spacing 0–20"
                                } else {
                                    scope.launch {
                                        savingSettings = true
                                        val patch = mapOf(
                                            "rotation_interval" to rotation,
                                            "fullscreen_timeout" to timeout,
                                            "spacing" to spacing.toInt(),
                                            "pause_off_screen" to pauseOffScreen,
                                            "debug_overlay" to debugOverlay,
                                            "hardware_decoder_limit" to decoderLimit.toInt(),
                                            "startup_panel" to startupPanel,
                                            "screen_boot_mode" to screenBootMode,
                                            "background" to background
                                        )
                                        runCatching { api?.updateSettings(patch) }
                                            .onSuccess {
                                                settings = SettingsDto(
                                                    spacing = spacing.toInt(),
                                                    pause_off_screen = pauseOffScreen,
                                                    debug_overlay = debugOverlay,
                                                    background = background,
                                                    rotation_interval = rotation,
                                                    fullscreen_timeout = timeout,
                                                    hardware_decoder_limit = decoderLimit.toInt(),
                                                    startup_panel = startupPanel,
                                                    screen_boot_mode = screenBootMode
                                                )
                                                message = "Настройки сохранены"
                                            }
                                            .onFailure { message = "Ошибка сохранения: ${it.message}" }
                                        savingSettings = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (savingSettings) "Сохранение…" else "Сохранить настройки") }
                    }
                    HorizontalDivider()
                    Button(
                        enabled = connected,
                        onClick = {
                            scope.launch {
                                runCatching { api?.reload() }
                                    .onSuccess { message = "Конфигурация перечитана"; runCatching { api?.let { refresh(it) } } }
                                    .onFailure { message = "Ошибка перечитывания: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Перечитать конфигурацию Viewpie") }
                    Text("Адрес и порт сохраняются на телефоне. Пароли камер не показываются в интерфейсе.")
                }
            }
        }
    }
}

@Composable
private fun PanelGridPreview(panel: PanelDetailDto, cameras: List<CameraDto>, rotationInterval: Long) {
    val rows = remember(panel.layout) {
        panel.layout.orEmpty().lines()
            .map { line -> line.trim().split(Regex("\\s+")).filter { it.isNotBlank() } }
            .filter { it.isNotEmpty() }
    }
    val feedBySlot = remember(panel.viewports) { panel.viewports.associate { it.slot to it.feeds } }
    val cameraByName = remember(cameras) { cameras.associateBy { it.name } }

    if (rows.isEmpty()) {
        Text("В конфигурации панели не найдена сетка layout")
        return
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { slot ->
                    PanelSlot(slot, feedBySlot[slot].orEmpty(), cameraByName, rotationInterval)
                }
            }
        }
    }
}

@Composable
private fun RowScope.PanelSlot(
    slot: String,
    feeds: List<String>,
    cameraByName: Map<String, CameraDto>,
    rotationInterval: Long
) {
    var selectedIndex by remember(feeds) { mutableIntStateOf(0) }
    LaunchedEffect(feeds, rotationInterval) {
        if (feeds.size > 1 && rotationInterval > 0) {
            while (true) {
                delay(rotationInterval.coerceAtLeast(1) * 1000L)
                selectedIndex = (selectedIndex + 1) % feeds.size
            }
        }
    }
    val feedName = feeds.getOrNull(selectedIndex)
    val camera = feedName?.let { cameraByName[it] }
    Card(Modifier.weight(1f).fillMaxHeight()) {
        Column(Modifier.fillMaxSize()) {
            if (!camera?.url.isNullOrBlank()) {
                RtspCameraPlayer(camera!!.url!!, Modifier.fillMaxWidth().weight(1f))
            } else {
                Column(Modifier.fillMaxWidth().weight(1f).padding(6.dp), verticalArrangement = Arrangement.Center) {
                    Text("Слот $slot", style = MaterialTheme.typography.titleMedium)
                    Text(feedName ?: "Камера не назначена")
                }
            }
            if (feeds.size > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { selectedIndex = (selectedIndex - 1 + feeds.size) % feeds.size }) { Text("‹") }
                    Text("${selectedIndex + 1}/${feeds.size}", style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { selectedIndex = (selectedIndex + 1) % feeds.size }) { Text("›") }
                }
            } else if (feedName != null) {
                Text(feedName, modifier = Modifier.padding(4.dp), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value)
    }
}

private fun formatUptime(seconds: Long): String {
    val days = seconds / 86400
    val hours = (seconds % 86400) / 3600
    val minutes = (seconds % 3600) / 60
    return if (days > 0) "${days} д ${hours} ч" else "${hours} ч ${minutes} мин"
}


@Composable
private fun FullscreenRtspDialog(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                RtspCameraPlayer(url, Modifier.fillMaxSize())
                FilledTonalButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                ) { Text("Закрыть") }
            }
        }
    }
}
