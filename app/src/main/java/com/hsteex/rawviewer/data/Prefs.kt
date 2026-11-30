package com.hsteex.rawviewer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _autoAdvance = MutableStateFlow(sp.getBoolean("autoAdvance", true))
    val autoAdvance: StateFlow<Boolean> = _autoAdvance.asStateFlow()

    private val _swipe = MutableStateFlow(sp.getBoolean("swipe", true))
    val swipeGestures: StateFlow<Boolean> = _swipe.asStateFlow()

    private val _columns = MutableStateFlow(sp.getInt("columns", 3))
    val columns: StateFlow<Int> = _columns.asStateFlow()

    private val _burstGap = MutableStateFlow(sp.getLong("burstGap", 1500L))
    val burstGapMs: StateFlow<Long> = _burstGap.asStateFlow()

    private val _timings = MutableStateFlow(sp.getBoolean("timings", false))
    val showTimings: StateFlow<Boolean> = _timings.asStateFlow()

    private val _histogram = MutableStateFlow(sp.getBoolean("histogram", false))
    val showHistogram: StateFlow<Boolean> = _histogram.asStateFlow()

    private val _clipping = MutableStateFlow(sp.getBoolean("clipping", false))
    val showClipping: StateFlow<Boolean> = _clipping.asStateFlow()

    private val _focus = MutableStateFlow(sp.getBoolean("focus", false))
    val showFocus: StateFlow<Boolean> = _focus.asStateFlow()

    private val _dynamicColor = MutableStateFlow(sp.getBoolean("dynamicColor", true))
    /** Material You: colori presi dallo sfondo del telefono (Android 12+). */
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _debugLog = MutableStateFlow(sp.getBoolean("debugLog", false))
    val debugLog: StateFlow<Boolean> = _debugLog.asStateFlow()

    private val _tags = MutableStateFlow(
        sp.getString("tags", null)?.split('\n')?.filter { it.isNotBlank() } ?: listOf("Da editare", "Da stampare")
    )
    /** Tag disponibili, nell'ordine scelto dall'utente. */
    val tags: StateFlow<List<String>> = _tags.asStateFlow()

    fun setTags(v: List<String>) {
        val clean = v.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        _tags.value = clean
        sp.edit().putString("tags", clean.joinToString("\n")).apply()
    }

    private val _importFormat = MutableStateFlow(
        runCatching { ImportFormat.valueOf(sp.getString("importFormat", null) ?: "JPEG") }.getOrDefault(ImportFormat.JPEG)
    )
    val importFormat: StateFlow<ImportFormat> = _importFormat.asStateFlow()

    fun setAutoAdvance(v: Boolean) { _autoAdvance.value = v; sp.edit().putBoolean("autoAdvance", v).apply() }
    fun setSwipe(v: Boolean) { _swipe.value = v; sp.edit().putBoolean("swipe", v).apply() }
    fun setColumns(v: Int) { _columns.value = v.coerceIn(2, 6); sp.edit().putInt("columns", _columns.value).apply() }
    fun setBurstGap(v: Long) { _burstGap.value = v; sp.edit().putLong("burstGap", v).apply() }
    /** Id dell'ultimo lavoro di copia il cui esito è già stato visto (il banner non torna). */
    var dismissedImport: String?
        get() = sp.getString("dismissedImport", null)
        set(v) { sp.edit().putString("dismissedImport", v).apply() }

    fun setShowHistogram(v: Boolean) { _histogram.value = v; sp.edit().putBoolean("histogram", v).apply() }
    fun setShowClipping(v: Boolean) { _clipping.value = v; sp.edit().putBoolean("clipping", v).apply() }
    fun setShowFocus(v: Boolean) { _focus.value = v; sp.edit().putBoolean("focus", v).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; sp.edit().putBoolean("dynamicColor", v).apply() }
    fun setDebugLog(v: Boolean) {
        _debugLog.value = v
        DebugLog.enabled = v
        sp.edit().putBoolean("debugLog", v).apply()
    }
    fun setShowTimings(v: Boolean) { _timings.value = v; sp.edit().putBoolean("timings", v).apply() }
    fun setImportFormat(v: ImportFormat) { _importFormat.value = v; sp.edit().putString("importFormat", v.name).apply() }
}
