package com.dsh.mdwriter.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.mdwriter.data.AiProvider
import com.dsh.mdwriter.data.SettingsRepository
import com.dsh.mdwriter.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class SettingsViewModel(
    private val settings: SettingsRepository
) : ViewModel() {

    val theme: StateFlow<ThemeMode> = settings.theme
    val versionInterval: StateFlow<Int> = settings.versionIntervalMinutes
    val maxVersions: StateFlow<Int> = settings.maxVersions
    val providers: StateFlow<List<AiProvider>> = settings.providers
    val editorBackground: StateFlow<String> = settings.editorBackground
    val activeProviderId: StateFlow<String?> = settings.activeProviderId
    val autoApplyEdits: StateFlow<Boolean> = settings.autoApplyEdits
    val imageTimestamp: StateFlow<Boolean> = settings.imageTimestamp
    val fontScaleIndex: StateFlow<Int> = settings.fontScaleIndex
    val language: StateFlow<String> = settings.language
    val pdfPages: StateFlow<Int> = settings.pdfPages
    val webSearchEnabled: StateFlow<Boolean> = settings.webSearchEnabled
    val webSearchKey: StateFlow<String> = settings.webSearchKey
    val webSearchCount: StateFlow<Int> = settings.webSearchCount
    val imageGenEnabled: StateFlow<Boolean> = settings.imageGenEnabled
    val imageGenKey: StateFlow<String> = settings.imageGenKey

    private val _fetching = MutableStateFlow(false)
    val fetching: StateFlow<Boolean> = _fetching.asStateFlow()

    fun setTheme(mode: ThemeMode) = settings.setTheme(mode)

    fun setVersionInterval(minutes: Int) = settings.setVersionInterval(minutes)

    fun setMaxVersions(count: Int) = settings.setMaxVersions(count)

    fun setEditorBackground(key: String) = settings.setEditorBackground(key)

    fun setActiveProvider(id: String) = settings.setActiveProvider(id)

    fun setAutoApplyEdits(auto: Boolean) = settings.setAutoApplyEdits(auto)

    fun setImageTimestamp(enabled: Boolean) = settings.setImageTimestamp(enabled)

    fun setFontScaleIndex(index: Int) = settings.setFontScaleIndex(index)

    fun setLanguage(value: String) = settings.setLanguage(value)

    fun setPdfPages(value: Int) = settings.setPdfPages(value)

    fun setWebSearchEnabled(enabled: Boolean) = settings.setWebSearchEnabled(enabled)

    fun setWebSearchKey(key: String) = settings.setWebSearchKey(key)

    fun setWebSearchCount(count: Int) = settings.setWebSearchCount(count)

    fun setImageGenEnabled(enabled: Boolean) = settings.setImageGenEnabled(enabled)

    fun setImageGenKey(key: String) = settings.setImageGenKey(key)

    fun saveProvider(provider: AiProvider) = settings.upsertProvider(provider)

    fun deleteProvider(id: String) = settings.removeProvider(id)

    /** 拉取 /models 列表（OpenAI 兼容接口都支持） */
    fun fetchModels(baseUrl: String, apiKey: String, onResult: (List<String>?, String?) -> Unit) {
        if (_fetching.value) return
        viewModelScope.launch {
            _fetching.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val base = baseUrl.trim().trimEnd('/')
                    require(base.isNotBlank()) { "地址不能为空" }
                    val conn = (URL("$base/models").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 10_000
                        readTimeout = 20_000
                        setRequestProperty("Authorization", "Bearer $apiKey")
                        setRequestProperty("Accept", "application/json")
                    }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    conn.disconnect()
                    if (code !in 200..299) error("HTTP $code")
                    val array = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    (0 until array.length()).mapNotNull { i ->
                        array.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
                    }
                }
            }
            _fetching.value = false
            onResult(result.getOrNull(), result.exceptionOrNull()?.message)
        }
    }
}
