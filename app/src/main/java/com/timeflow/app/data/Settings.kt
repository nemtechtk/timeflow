package com.timeflow.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val title: String) { SYSTEM("Системная"), LIGHT("Светлая"), DARK("Тёмная") }

enum class BgEffect(val title: String) {
    NONE("Без эффекта"), GRADIENT("Градиент"), WAVES("Волны"), STARS("Звёзды"),
    DOTS("Точки"), SHAPES("Фигуры"), BUBBLES("Пузыри"),
    AURORA("Сияние"), SNOW("Снег"), RAIN("Дождь"), FIREFLIES("Светлячки"), ORBITS("Орбиты"), METEORS("Метеоры"),
    BOKEH("Боке"), GRID("Неон-сетка"), CONFETTI("Конфетти"), HEARTS("Сердца"), LEAVES("Листья"), RIPPLES("Круги на воде")
}

enum class CardShapeStyle(val title: String) {
    ROUNDED("Скруглённая"), SQUIRCLE("Squircle"), ASYMMETRIC("Асимметричная"), LEAF("Листик")
}

enum class IconShapeStyle(val title: String) {
    CIRCLE("Круг"), COOKIE("Печенька"), FLOWER("Цветок"), CLOVER("Клевер"), SUNNY("Солнце"), SQUIRCLE("Squircle")
}

enum class ButtonShapeStyle(val title: String) {
    PILL("Таблетка"), ROUNDED("Скруглённая"), SQUARE("Квадратная")
}

enum class PaletteKind(val title: String) {
    TONAL_SPOT("Tonal Spot"), VIBRANT("Vibrant"), EXPRESSIVE("Expressive"), RAINBOW("Rainbow"),
    FRUIT_SALAD("Fruit Salad"), NEUTRAL("Neutral"), MONOCHROME("Mono")
}

enum class DockStyle(val title: String) { FLOATING("Парящий"), CLASSIC("Обычный"), MINIMAL("Минимал") }

data class AppSettings(
    val dockStyle: DockStyle = DockStyle.FLOATING,
    val waveAmp: Float = 1f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = Build.VERSION.SDK_INT >= 31,
    val seedColor: Int = 0xFF6750A4.toInt(),
    val palette: PaletteKind = PaletteKind.TONAL_SPOT,
    val amoled: Boolean = false,
    /** 0 = автоматически из палитры */
    val backgroundColor: Int = 0,
    /** 0 = автоматически из палитры */
    val cardColor: Int = 0,
    val effect: BgEffect = BgEffect.WAVES,
    val cardShape: CardShapeStyle = CardShapeStyle.ROUNDED,
    val iconShape: IconShapeStyle = IconShapeStyle.COOKIE,
    val buttonShape: ButtonShapeStyle = ButtonShapeStyle.PILL,
    val cardAlpha: Float = 1f,
    val cornerRadius: Float = 28f,
    val animations: Boolean = true,
    val animSpeed: Float = 1f,
    val dailyGoalMin: Int = 240,
)

private inline fun <reified T : Enum<T>> SharedPreferences.enumOf(key: String, def: T): T =
    getString(key, null)?.let { s -> runCatching { enumValueOf<T>(s) }.getOrNull() } ?: def

private fun readSettings(sp: SharedPreferences): AppSettings {
    val d = AppSettings()
    return AppSettings(
        dockStyle = sp.enumOf("dockStyle", d.dockStyle),
        waveAmp = sp.getFloat("waveAmp", d.waveAmp),
        themeMode = sp.enumOf("themeMode", d.themeMode),
        dynamicColor = sp.getBoolean("dynamicColor", d.dynamicColor),
        seedColor = sp.getInt("seedColor", d.seedColor),
        palette = sp.enumOf("palette", d.palette),
        amoled = sp.getBoolean("amoled", d.amoled),
        backgroundColor = sp.getInt("backgroundColor", d.backgroundColor),
        cardColor = sp.getInt("cardColor", d.cardColor),
        effect = sp.enumOf("effect", d.effect),
        cardShape = sp.enumOf("cardShape", d.cardShape),
        iconShape = sp.enumOf("iconShape", d.iconShape),
        buttonShape = sp.enumOf("buttonShape", d.buttonShape),
        cardAlpha = sp.getFloat("cardAlpha", d.cardAlpha),
        cornerRadius = sp.getFloat("cornerRadius", d.cornerRadius),
        animations = sp.getBoolean("animations", d.animations),
        animSpeed = sp.getFloat("animSpeed", d.animSpeed),
        dailyGoalMin = sp.getInt("dailyGoalMin", d.dailyGoalMin),
    )
}

private fun writeSettings(sp: SharedPreferences, s: AppSettings) {
    sp.edit()
        .putString("dockStyle", s.dockStyle.name)
        .putFloat("waveAmp", s.waveAmp)
        .putString("themeMode", s.themeMode.name)
        .putBoolean("dynamicColor", s.dynamicColor)
        .putInt("seedColor", s.seedColor)
        .putString("palette", s.palette.name)
        .putBoolean("amoled", s.amoled)
        .putInt("backgroundColor", s.backgroundColor)
        .putInt("cardColor", s.cardColor)
        .putString("effect", s.effect.name)
        .putString("cardShape", s.cardShape.name)
        .putString("iconShape", s.iconShape.name)
        .putString("buttonShape", s.buttonShape.name)
        .putFloat("cardAlpha", s.cardAlpha)
        .putFloat("cornerRadius", s.cornerRadius)
        .putBoolean("animations", s.animations)
        .putFloat("animSpeed", s.animSpeed)
        .putInt("dailyGoalMin", s.dailyGoalMin)
        .apply()
}

/** Хранилище настроек: SharedPreferences + StateFlow (читается и приложением, и виджетами). */
class SettingsStore private constructor(private val sp: SharedPreferences) {
    private val _state = MutableStateFlow(readSettings(sp))
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    /** Свои цвета пользователя (последние 8), не сбрасываются вместе с оформлением. */
    private val _custom = MutableStateFlow(
        sp.getString("customColors", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
    )
    val customColors: StateFlow<List<Int>> = _custom.asStateFlow()

    fun addCustomColor(c: Int) {
        val n = (_custom.value.filter { it != c } + c).takeLast(8)
        _custom.value = n
        sp.edit().putString("customColors", n.joinToString(",")).apply()
    }

    /** Приложения, убранные из статистики. */
    private val _hidden = MutableStateFlow(sp.getStringSet("hidden", emptySet()).orEmpty().toSet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    fun setHidden(pkg: String, hide: Boolean) {
        val n = if (hide) _hidden.value + pkg else _hidden.value - pkg
        _hidden.value = n
        sp.edit().putStringSet("hidden", n).apply()
    }

    /** Лимиты приложений: пакет → минуты в день. */
    private val _limits = MutableStateFlow(
        sp.getString("limits", "").orEmpty().split(';').mapNotNull { e ->
            val p = e.split('=')
            p.getOrNull(1)?.toIntOrNull()?.let { p[0] to it }
        }.toMap()
    )
    val limits: StateFlow<Map<String, Int>> = _limits.asStateFlow()

    fun setLimit(pkg: String, minutes: Int) {
        val n = if (minutes > 0) _limits.value + (pkg to minutes) else _limits.value - pkg
        _limits.value = n
        sp.edit().putString("limits", n.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    private val _alerts = MutableStateFlow(sp.getBoolean("alerts", false))
    val alerts: StateFlow<Boolean> = _alerts.asStateFlow()

    fun setAlerts(on: Boolean) {
        _alerts.value = on
        sp.edit().putBoolean("alerts", on).apply()
    }

    fun update(f: (AppSettings) -> AppSettings) {
        val n = f(_state.value)
        _state.value = n
        writeSettings(sp, n)
    }

    fun resetAppearance() = update { AppSettings(dailyGoalMin = it.dailyGoalMin) }

    companion object {
        @Volatile private var inst: SettingsStore? = null
        fun get(ctx: Context): SettingsStore = inst ?: synchronized(this) {
            inst ?: SettingsStore(
                ctx.applicationContext.getSharedPreferences("timeflow_settings", Context.MODE_PRIVATE)
            ).also { inst = it }
        }
        fun read(ctx: Context): AppSettings = get(ctx).state.value
    }
}
