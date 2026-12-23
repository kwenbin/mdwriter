package com.dsh.mdwriter.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ThemeMode { Light, Dark, System }

/** 五档联动字号 */
val FontScales = listOf(0.85f, 0.95f, 1f, 1.12f, 1.25f)

/** 一个 AI 提供商配置 */
data class AiProvider(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val type: String = "deepseek",      // deepseek / openai
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val model: String = "deepseek-chat"
)

/**
 * 全局设置：皮肤、历史版本策略、AI 提供商。用 SharedPreferences 持久化 + StateFlow 暴露。
 */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("mdwriter_settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString("theme", ThemeMode.System.name)!!) }
            .getOrDefault(ThemeMode.System)
    )
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _versionInterval = MutableStateFlow(prefs.getInt("version_interval", 5))
    val versionIntervalMinutes: StateFlow<Int> = _versionInterval.asStateFlow()

    private val _maxVersions = MutableStateFlow(prefs.getInt("max_versions", 5))
    val maxVersions: StateFlow<Int> = _maxVersions.asStateFlow()

    private val _providers = MutableStateFlow(loadProviders())
    val providers: StateFlow<List<AiProvider>> = _providers.asStateFlow()

    /** 当前使用的提供商 id */
    private val _activeProviderId = MutableStateFlow(prefs.getString("active_provider", null))
    val activeProviderId: StateFlow<String?> = _activeProviderId.asStateFlow()

    /** AI 读写文档是否需要用户确认（默认不需要） */
    private val _autoApplyEdits = MutableStateFlow(prefs.getBoolean("auto_apply_edits", true))
    val autoApplyEdits: StateFlow<Boolean> = _autoApplyEdits.asStateFlow()

    /** 导出长图时底部是否带时间戳 */
    private val _imageTimestamp = MutableStateFlow(prefs.getBoolean("image_timestamp", false))
    val imageTimestamp: StateFlow<Boolean> = _imageTimestamp.asStateFlow()

    /** 界面/回答语言：system / zh / en */
    private val _language = MutableStateFlow(prefs.getString("language", "system") ?: "system")
    val language: StateFlow<String> = _language.asStateFlow()

    /** 网页搜索与抓取 */
    private val _webSearchEnabled = MutableStateFlow(prefs.getBoolean("web_search_enabled", false))
    val webSearchEnabled: StateFlow<Boolean> = _webSearchEnabled.asStateFlow()

    private val _webSearchKey = MutableStateFlow(prefs.getString("web_search_key", "") ?: "")
    val webSearchKey: StateFlow<String> = _webSearchKey.asStateFlow()

    private val _webSearchCount = MutableStateFlow(prefs.getInt("web_search_count", 10))
    val webSearchCount: StateFlow<Int> = _webSearchCount.asStateFlow()

    fun setWebSearchEnabled(enabled: Boolean) {
        _webSearchEnabled.value = enabled
        prefs.edit().putBoolean("web_search_enabled", enabled).apply()
    }

    fun setWebSearchKey(key: String) {
        _webSearchKey.value = key
        prefs.edit().putString("web_search_key", key).apply()
    }

    fun setWebSearchCount(count: Int) {
        val clamped = count.coerceIn(1, 50)
        _webSearchCount.value = clamped
        prefs.edit().putInt("web_search_count", clamped).apply()
    }

    /** 实际使用 Key：没单独填就复用 DeepSeek 提供商的 Key */
    fun resolveWebKey(): String {
        val own = _webSearchKey.value.trim()
        if (own.isNotBlank()) return own
        return providers.value.firstOrNull {
            it.baseUrl.contains("deepseek", ignoreCase = true)
        }?.apiKey?.trim().orEmpty()
    }

    /** MiniMax 图片生成与编辑 */
    private val _imageGenEnabled = MutableStateFlow(prefs.getBoolean("image_gen_enabled", false))
    val imageGenEnabled: StateFlow<Boolean> = _imageGenEnabled.asStateFlow()

    private val _imageGenKey = MutableStateFlow(prefs.getString("image_gen_key", "") ?: "")
    val imageGenKey: StateFlow<String> = _imageGenKey.asStateFlow()

    fun setImageGenEnabled(enabled: Boolean) {
        _imageGenEnabled.value = enabled
        prefs.edit().putBoolean("image_gen_enabled", enabled).apply()
    }

    fun setImageGenKey(key: String) {
        _imageGenKey.value = key
        prefs.edit().putString("image_gen_key", key).apply()
    }

    // 生图默认参数（记住上次）
    private val _genRatio = MutableStateFlow(prefs.getString("gen_ratio", "auto") ?: "auto")
    val genRatio: StateFlow<String> = _genRatio.asStateFlow()

    private val _genArea = MutableStateFlow(prefs.getString("gen_area", "2K") ?: "2K")
    val genArea: StateFlow<String> = _genArea.asStateFlow()

    private val _genCount = MutableStateFlow(prefs.getInt("gen_count", 1))
    val genCount: StateFlow<Int> = _genCount.asStateFlow()

    private val _genEnhance = MutableStateFlow(prefs.getBoolean("gen_enhance", false))
    val genEnhance: StateFlow<Boolean> = _genEnhance.asStateFlow()

    fun setGenOptions(ratio: String, area: String, count: Int, enhance: Boolean) {
        _genRatio.value = ratio
        _genArea.value = area
        _genCount.value = count.coerceIn(1, 10)
        _genEnhance.value = enhance
        prefs.edit()
            .putString("gen_ratio", ratio)
            .putString("gen_area", area)
            .putInt("gen_count", count.coerceIn(1, 10))
            .putBoolean("gen_enhance", enhance)
            .apply()
    }

    /** PDF 附件转成图片的页数上限（1..10） */
    private val _pdfPages = MutableStateFlow(prefs.getInt("pdf_pages", 3))
    val pdfPages: StateFlow<Int> = _pdfPages.asStateFlow()

    fun setPdfPages(value: Int) {
        val clamped = value.coerceIn(1, 10)
        _pdfPages.value = clamped
        prefs.edit().putInt("pdf_pages", clamped).apply()
    }

    /** 阅读字号档位 0..4，对应 0.85x ~ 1.25x */
    private val _fontScaleIndex = MutableStateFlow(prefs.getInt("font_scale_index", 2))
    val fontScaleIndex: StateFlow<Int> = _fontScaleIndex.asStateFlow()

    /** 编辑器背景：default / warm / green */
    private val _editorBackground = MutableStateFlow(prefs.getString("editor_bg", "default") ?: "default")
    val editorBackground: StateFlow<String> = _editorBackground.asStateFlow()

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        prefs.edit().putString("theme", mode.name).apply()
    }

    /** 版本保存间隔：最低 5 分钟，按分钟递增 */
    fun setVersionInterval(minutes: Int) {
        val value = minutes.coerceAtLeast(5)
        _versionInterval.value = value
        prefs.edit().putInt("version_interval", value).apply()
    }

    /** 最多保留版本数 */
    fun setMaxVersions(count: Int) {
        val value = count.coerceIn(1, 50)
        _maxVersions.value = value
        prefs.edit().putInt("max_versions", value).apply()
    }

    fun setActiveProvider(id: String?) {
        _activeProviderId.value = id
        prefs.edit().putString("active_provider", id).apply()
    }

    fun setAutoApplyEdits(auto: Boolean) {
        _autoApplyEdits.value = auto
        prefs.edit().putBoolean("auto_apply_edits", auto).apply()
    }

    fun setLanguage(value: String) {
        _language.value = value
        prefs.edit().putString("language", value).apply()
    }

    /** 实际使用的语言：system 跟随系统 */
    fun resolvedLanguage(): String {
        val value = _language.value
        if (value == "zh" || value == "en") return value
        val locale = java.util.Locale.getDefault().language
        return if (locale.startsWith("zh")) "zh" else "en"
    }

    fun setFontScaleIndex(index: Int) {
        val value = index.coerceIn(0, FontScales.size - 1)
        _fontScaleIndex.value = value
        prefs.edit().putInt("font_scale_index", value).apply()
    }

    fun setImageTimestamp(enabled: Boolean) {
        _imageTimestamp.value = enabled
        prefs.edit().putBoolean("image_timestamp", enabled).apply()
    }

    fun setEditorBackground(key: String) {
        _editorBackground.value = key
        prefs.edit().putString("editor_bg", key).apply()
    }

    fun upsertProvider(provider: AiProvider) {
        val list = _providers.value.toMutableList()
        val index = list.indexOfFirst { it.id == provider.id }
        if (index >= 0) list[index] = provider else list.add(provider)
        _providers.value = list
        saveProviders(list)
    }

    fun removeProvider(id: String) {
        val list = _providers.value.filterNot { it.id == id }
        _providers.value = list
        saveProviders(list)
    }

    private fun loadProviders(): List<AiProvider> {
        val raw = prefs.getString("ai_providers", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                AiProvider(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = obj.optString("name", ""),
                    type = obj.optString("type", "deepseek"),
                    baseUrl = obj.optString("baseUrl", ""),
                    apiKey = obj.optString("apiKey", ""),
                    model = obj.optString("model", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveProviders(list: List<AiProvider>) {
        val array = JSONArray()
        list.forEach { p ->
            array.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("type", p.type)
                    .put("baseUrl", p.baseUrl)
                    .put("apiKey", p.apiKey)
                    .put("model", p.model)
            )
        }
        prefs.edit().putString("ai_providers", array.toString()).apply()
    }
}
