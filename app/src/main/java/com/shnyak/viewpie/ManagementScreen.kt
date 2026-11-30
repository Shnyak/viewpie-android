package com.shnyak.viewpie

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shnyak.viewpie.data.*

@Composable
fun ManagementScreen(
    api: ViewpieApi?,
    cameras: List<CameraDto>,
    panels: List<PanelSummaryDto>,
    apiToken: String,
    onRefresh: () -> Unit,
    onMessage: (String) -> Unit
) {
    var mode by remember { mutableStateOf("Камеры") }
    var cameraName by remember { mutableStateOf("") }
    var cameraUrl by remember { mutableStateOf("") }
    var cameraMainUrl by remember { mutableStateOf("") }
    var decoder by remember { mutableStateOf("auto") }
    var panelId by remember { mutableStateOf("") }
    var panelName by remember { mutableStateOf("") }
    var panelLayout by remember { mutableStateOf("s0 s1\ns2 s3") }
    var viewportText by remember { mutableStateOf("s0:camera1\ns1:camera2\ns2:camera3\ns3:camera4") }
    var busy by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateCheckDto?>(null) }
    var updateStatus by remember { mutableStateOf<UpdateStatusDto?>(null) }
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var confirmInstall by remember { mutableStateOf(false) }
    var confirmApply by remember { mutableStateOf(false) }
    var bridgeUrl by remember { mutableStateOf("") }
    var bridgeToken by remember { mutableStateOf("") }
    var configYaml by remember { mutableStateOf("") }
    var deletingCamera by remember { mutableStateOf(false) }

    fun selectCamera(camera: CameraDto) {
        cameraName = camera.name
        cameraUrl = camera.url.orEmpty()
        cameraMainUrl = camera.fullscreen_url.orEmpty()
        decoder = camera.decoder ?: "auto"
    }
    suspend fun selectPanel(panel: PanelSummaryDto) {
        panelId = panel.id
        panelName = panel.name ?: panel.id
        val detail = api?.panel(panel.id)
        if (detail != null) {
            panelLayout = detail.layout.orEmpty()
            viewportText = detail.viewports.joinToString("\n") { viewport ->
                "${viewport.slot}:${viewport.feeds.joinToString(",")}"
            }
        }
    }
    suspend fun refreshUpdate() { updateStatus = api?.updateStatus() }
    LaunchedEffect(api, mode) {
        if (mode == "Обновление" && api != null && updateInfo == null) {
            runCatching { updateInfo = api.checkUpdate(); refreshUpdate() }
                .onFailure { onMessage("Не удалось автоматически проверить обновления: ${it.message}") }
        }
    }
    LaunchedEffect(updateStatus?.status) {
        val terminalStates = setOf("success", "failed", "idle", "none", "not_running")
        var attempts = 0
        var currentStatus = updateStatus?.status?.lowercase()
        while (currentStatus != null && currentStatus !in terminalStates && attempts < 90) {
            delay(2000)
            runCatching { refreshUpdate() }
            currentStatus = updateStatus?.status?.lowercase()
            attempts++
        }
    }
    if (confirmApply) {
        AlertDialog(
            onDismissRequest = { confirmApply = false },
            title = { Text("Применить YAML-конфигурацию?") },
            text = { Text("Bridge проверит конфигурацию и применит её транзакционно. При ошибке он должен восстановить предыдущий файл.") },
            confirmButton = { TextButton(onClick = { confirmApply = false; busy = true; scope.launch {
                runCatching { TransactionalConfigBridge.apply(bridgeUrl, bridgeToken, configYaml) }
                    .onSuccess { onMessage("Конфигурация применена: $it"); onRefresh() }
                    .onFailure { onMessage("Конфигурация не применена: ${it.message}") }
                busy = false
            } }) { Text("Применить") } },
            dismissButton = { TextButton(onClick = { confirmApply = false }) { Text("Отмена") } }
        )
    }
    if (confirmInstall) {
        AlertDialog(onDismissRequest = { confirmInstall = false }, title = { Text("Установить обновление Viewpie?") },
            text = { Text("Установка обновит программу на Raspberry Pi и может перезапустить API. Не отключайте питание устройства.") },
            confirmButton = { TextButton(onClick = { confirmInstall = false; busy = true; scope.launch {
                runCatching { api?.installUpdate("Bearer $apiToken") }.onSuccess { onMessage("Установка обновления запущена"); refreshUpdate() }.onFailure { onMessage("Не удалось запустить обновление: ${it.message}") }; busy = false
            } }) { Text("Установить") } },
            dismissButton = { TextButton(onClick = { confirmInstall = false }) { Text("Отмена") } })
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Полное управление Viewpie", style = MaterialTheme.typography.titleLarge)
        Text("Операции выполняются непосредственно на выбранной Raspberry Pi.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == "Камеры", onClick = { mode = "Камеры" }, label = { Text("Камеры") })
            FilterChip(selected = mode == "Панели", onClick = { mode = "Панели" }, label = { Text("Панели") })
            FilterChip(selected = mode == "Обновление", onClick = { mode = "Обновление" }, label = { Text("Обновление") })
            FilterChip(selected = mode == "Конфиг", onClick = { mode = "Конфиг" }, label = { Text("YAML") })
        }

        when (mode) {
            "Камеры" -> {
                Text("Существующие камеры", style = MaterialTheme.typography.titleMedium)
                cameras.forEach { camera ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(camera.name, style = MaterialTheme.typography.titleSmall)
                                Text("Декодер: ${camera.decoder ?: "auto"} · ссылок: ${camera.ref_count ?: 0}")
                            }
                            TextButton(onClick = { selectCamera(camera) }) { Text("Изменить") }
                        }
                    }
                }
                HorizontalDivider()
                Text(if (cameras.any { it.name == cameraName }) "Изменить камеру" else "Добавить камеру", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(cameraName, { cameraName = it }, label = { Text("Имя / ID камеры") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cameraUrl, { cameraUrl = it }, label = { Text("RTSP URL") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cameraMainUrl, { cameraMainUrl = it }, label = { Text("Fullscreen URL (необязательно)") }, modifier = Modifier.fillMaxWidth())
                Text("Режим декодирования")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("auto", "hardware", "software").forEach { value ->
                        FilterChip(selected = decoder == value, onClick = { decoder = value }, label = { Text(value) })
                    }
                }
                Button(
                    enabled = api != null && !busy && cameraName.isNotBlank() && cameraUrl.isNotBlank(),
                    onClick = {
                        busy = true
                        val client = api
                        scope.launch {
                            runCatching {
                                val body = CameraMutation(cameraName.trim(), cameraUrl.trim(), cameraMainUrl.trim(), decoder)
                                if (cameras.any { it.name == cameraName.trim() }) client!!.updateCamera(cameraName.trim(), body)
                                else client!!.createCamera(body)
                            }.onSuccess {
                                onMessage("Камера сохранена")
                                cameraName = ""; cameraUrl = ""; cameraMainUrl = ""; decoder = "auto"
                                onRefresh()
                            }.onFailure { onMessage("Ошибка сохранения камеры: ${it.message}") }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Сохранение…" else "Сохранить камеру") }
                OutlinedButton(
                    enabled = api != null && !busy && cameras.any { it.name == cameraName },
                    onClick = { deletingCamera = true; showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Удалить выбранную камеру") }
                if (showDeleteConfirm && deletingCamera) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirm = false },
                        title = { Text("Удалить камеру $cameraName?") },
                        text = { Text("Перед удалением проверьте, что камера больше не используется в панелях. Home Assistant очищает ссылки автоматически; здесь удаление выполняется напрямую через API Viewpie.") },
                        confirmButton = {
                            TextButton(onClick = {
                                showDeleteConfirm = false
                                busy = true
                                scope.launch {
                                    val client = api
                                    val changed = mutableListOf<Pair<String, PanelDetailDto>>()
                                    runCatching {
                                        requireNotNull(client)
                                        // Match HA behaviour: remove references from every viewport before deleting the camera.
                                        for (summary in panels) {
                                            val original = client.panel(summary.id)
                                            val affected = original.viewports.filter { cameraName in it.feeds }
                                            if (affected.isNotEmpty()) {
                                                val removedSlots = affected.map { it.slot }.toSet()
                                                val cleanedLayout = original.layout.orEmpty().lines().joinToString("\n") { line ->
                                                    line.trim().split(Regex("\\s+")).joinToString(" ") { slot ->
                                                        if (slot in removedSlots) "." else slot
                                                    }
                                                }
                                                client.updatePanel(summary.id, PanelMutation(
                                                    original.name ?: summary.name ?: summary.id,
                                                    cleanedLayout, original.viewports.filterNot { it.slot in removedSlots }
                                                ))
                                                changed.add(summary.id to original)
                                            }
                                        }
                                        client.deleteCamera(cameraName)
                                    }.onSuccess {
                                        onMessage("Камера удалена; ссылки из панелей очищены")
                                        cameraName = ""; cameraUrl = ""; cameraMainUrl = ""; onRefresh()
                                    }.onFailure { error ->
                                        changed.asReversed().forEach { (id, original) ->
                                            runCatching {
                                                client?.updatePanel(id, PanelMutation(
                                                    original.name.orEmpty(), original.layout.orEmpty(), original.viewports
                                                ))
                                            }
                                        }
                                        onMessage("Ошибка удаления камеры (изменённые панели восстановлены, где это удалось): ${error.message}")
                                    }
                                    busy = false
                                }
                            }) { Text("Удалить") }
                        },
                        dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Отмена") } }
                    )
                }
            }
            "Панели" -> {
                Text("Панели и порядок вывода", style = MaterialTheme.typography.titleMedium)
                panels.forEachIndexed { index, panel ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(panel.name ?: panel.id)
                                Text("ID: ${panel.id} · камер: ${panel.camera_count ?: "—"}")
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { selectPanel(panel) }
                                        .onSuccess { onMessage("Панель ${panel.id} загружена в редактор") }
                                        .onFailure { onMessage("Не удалось загрузить панель: ${it.message}") }
                                }
                            }) { Text("Выбрать") }
                            Column {
                                TextButton(enabled = index > 0 && api != null, onClick = {
                                    val reordered = panels.map { it.id }.toMutableList()
                                    val tmp = reordered[index - 1]; reordered[index - 1] = reordered[index]; reordered[index] = tmp
                                    scope.launch {
                                        runCatching { api?.reorderPanels(PanelOrderMutation(reordered)) }
                                            .onSuccess { onMessage("Порядок панелей сохранён"); onRefresh() }
                                            .onFailure { onMessage("Ошибка сортировки: ${it.message}") }
                                    }
                                }) { Text("↑") }
                                TextButton(enabled = index < panels.lastIndex && api != null, onClick = {
                                    val reordered = panels.map { it.id }.toMutableList()
                                    val tmp = reordered[index + 1]; reordered[index + 1] = reordered[index]; reordered[index] = tmp
                                    scope.launch {
                                        runCatching { api?.reorderPanels(PanelOrderMutation(reordered)) }
                                            .onSuccess { onMessage("Порядок панелей сохранён"); onRefresh() }
                                            .onFailure { onMessage("Ошибка сортировки: ${it.message}") }
                                    }
                                }) { Text("↓") }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("Редактор панели", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(panelId, { panelId = it }, label = { Text("ID панели") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(panelName, { panelName = it }, label = { Text("Название панели") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(panelLayout, { panelLayout = it }, label = { Text("Layout — строки и слоты через пробел") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    viewportText, { viewportText = it },
                    label = { Text("Назначения слотов: slot:camera1,camera2 (по строке)") },
                    minLines = 4, modifier = Modifier.fillMaxWidth()
                )
                Text("Пример: s0 s0 s1 s2 в layout; строка s0:camera1,camera2 назначает камеры слоту s0.")
                Button(
                    enabled = api != null && !busy && panelId.isNotBlank() && panelName.isNotBlank() && panelLayout.isNotBlank(),
                    onClick = {
                        val viewports = viewportText.lines().mapNotNull { line ->
                            val parts = line.split(":", limit = 2)
                            if (parts.size != 2 || parts[0].isBlank()) null
                            else ViewportDto(parts[0].trim(), parts[1].split(",").map { it.trim() }.filter { it.isNotBlank() })
                        }
                        if (viewports.isEmpty()) {
                            onMessage("Укажите хотя бы один слот и камеру")
                        } else {
                            busy = true
                            scope.launch {
                                runCatching {
                                    val updating = panels.any { it.id == panelId.trim() }
                                    val previouslyActive = if (updating) api!!.status().active_panel else null
                                    if (updating) api!!.updatePanel(
                                        panelId.trim(), PanelMutation(panelName.trim(), panelLayout.trim(), viewports)
                                    ) else api!!.createPanel(
                                        PanelCreateMutation(panelId.trim(), panelName.trim(), panelLayout.trim(), viewports)
                                    )
                                    api!!.reload()
                                    if (!previouslyActive.isNullOrBlank() && panels.any { it.id == previouslyActive }) {
                                        api!!.activatePanel(previouslyActive)
                                    }
                                }.onSuccess { onMessage("Панель сохранена, конфигурация перечитана"); onRefresh() }
                                    .onFailure { onMessage("Ошибка сохранения панели: ${it.message}") }
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Сохранение…" else "Сохранить / создать панель") }
                OutlinedButton(
                    enabled = api != null && panels.any { it.id == panelId },
                    onClick = {
                        busy = true
                        scope.launch {
                            runCatching { api?.deletePanel(panelId); api?.reload() }
                                .onSuccess { onMessage("Панель удалена"); onRefresh() }
                                .onFailure { onMessage("Ошибка удаления панели: ${it.message}") }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Удалить выбранную панель") }
            }
            "Конфиг" -> {
                Text("Транзакционное применение конфигурации", style = MaterialTheme.typography.titleMedium)
                Text("Этот сервис HA использует отдельный apply bridge. Введите его адрес и токен. Для удалённого адреса требуется HTTPS.")
                OutlinedTextField(bridgeUrl, { bridgeUrl = it }, label = { Text("URL apply bridge") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bridgeToken, { bridgeToken = it }, label = { Text("Токен apply bridge") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(configYaml, { configYaml = it }, label = { Text("Полный YAML Viewpie") }, minLines = 12, modifier = Modifier.fillMaxWidth())
                Text("Размер: ${configYaml.toByteArray(Charsets.UTF_8).size} / 1 048 576 байт")
                Button(enabled = !busy && bridgeUrl.isNotBlank() && bridgeToken.isNotBlank() && configYaml.isNotBlank()
                    && configYaml.toByteArray(Charsets.UTF_8).size <= 1024 * 1024,
                    onClick = { confirmApply = true }, modifier = Modifier.fillMaxWidth()
                ) { Text("Проверить и применить конфигурацию") }
            }
            "Обновление" -> {
                Text("Обновление Viewpie", style = MaterialTheme.typography.titleMedium)
                Button(enabled = api != null && !busy, onClick = {
                    busy = true
                    scope.launch {
                        runCatching { api?.checkUpdate() }
                            .onSuccess { updateInfo = it; onMessage("Проверка обновлений завершена") }
                            .onFailure { onMessage("Ошибка проверки обновлений: ${it.message}") }
                        runCatching { refreshUpdate() }
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Проверить обновления") }
                updateInfo?.let {
                    Text("Установлена: ${it.installed_version ?: "—"}")
                    Text("Последняя: ${it.latest_version ?: "—"}")
                    Text(if (it.update_available) "Доступно обновление" else "Обновлений нет")
                    if (it.manual_check_required) Text("Для установки требуется ручная проверка обновлений.")
                }
                Button(enabled = api != null && updateInfo?.update_available == true && updateInfo?.can_install == true && apiToken.isNotBlank() && !busy,
                    onClick = { confirmInstall = true }, modifier = Modifier.fillMaxWidth()
                ) { Text("Установить обновление") }
                if (apiToken.isBlank()) Text("Для установки укажите API-токен в настройках устройства.")
                OutlinedButton(enabled = api != null, onClick = {
                    scope.launch {
                        runCatching { refreshUpdate() }.onFailure { onMessage("Ошибка журнала: ${it.message}") }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Обновить журнал установки") }
                updateStatus?.let {
                    Text("Статус: ${it.status ?: "—"} · этап: ${it.phase ?: "—"}")
                    Text(it.message ?: "")
                    if (!it.version.isNullOrBlank()) Text("Версия пакета: ${it.version}")
                    if (!it.architecture.isNullOrBlank()) Text("Архитектура: ${it.architecture}")
                    if (it.progress_percent != null) {
                        Text("Прогресс: ${it.progress_percent}% · ${it.downloaded_bytes ?: 0} / ${it.total_bytes ?: 0} байт")
                    }
                    if (!it.error.isNullOrBlank()) Text("Ошибка: ${it.error}")
                    if (!it.log.isNullOrBlank()) {
                        Text("Журнал", style = MaterialTheme.typography.titleSmall)
                        Text(it.log, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
