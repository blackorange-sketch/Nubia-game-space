# Тема Nubia Themes у своєму лаунчері

Nubia Themes після кожного успішного «Застосувати» віддає тему лаунчеру `com.dynamicai.launcher` (також із суфіксом, напр. `.debug`).
Інший applicationId треба дописати у `FRIENDS` файлу `ShareProvider.java`.

## 1. Скопіювати
Папку `io/github/blackorange/themekit` (4 файли Java) у `app/src/main/java/` лаунчера, без змін. Залежностей немає. Перейменовувати пакет не треба.

| Файл | Для чого |
|---|---|
| `ThemeClient` | бере тему, тримає її копію, повідомляє про зміну |
| `ThemeClockView` | живий годинник теми з погодою |
| `Maml`, `Formula` | виконують скрипт теми |

Дозволи: лаунчеру вистачає `QUERY_ALL_PACKAGES`, який у нього вже є.

## 2. Стан теми (Kotlin)

```kotlin
object NubiaTheme {
    var theme by mutableStateOf<ThemeClient.Theme?>(null)
        private set
    private var client: ThemeClient? = null

    fun start(ctx: Context, scope: CoroutineScope) {
        if (client != null) return
        val c = ThemeClient(ctx).also { client = it }
        theme = c.saved()                       // одразу, без очікування
        fun refresh() = scope.launch {
            theme = withContext(Dispatchers.IO) { c.load() }
        }
        c.watch { refresh() }                   // щоразу, коли тему застосовано
        refresh()
    }
}
```

Викликати один раз, напр. у `DynamicApp.onCreate`, зі scope, що живе весь час програми.
`theme == null`: теми немає або стоїть заводська, тоді лишається звичайний вигляд.

## 3. Годинник замість `HomeWidget`

```kotlin
@Composable
fun ThemeClock(theme: ThemeClient.Theme, weather: WeatherState, city: String, onWeatherTap: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ThemeClockView(it).apply {
            setOnClickListener {
                // що саме під пальцем: дата, погода чи годинник
                val to = when (touched()) {
                    ThemeClockView.WEATHER -> { onWeatherTap(); null }
                    ThemeClockView.DATE -> Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}"))
                    else -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
                }
                try { to?.let { i -> ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } catch (_: Exception) {}
            }
        } },
        update = { v ->
            if (v.tag != theme.version) { v.reset(); v.tag = theme.version }
            v.script(theme.clockScript())
            v.weather((weather as? WeatherState.Data)?.let { w ->
                listOf(ThemeClockView.day(city, w.tempC, w.tempMin, w.tempMax, w.description, miType(w.icon))) +
                    w.forecast.drop(1).map { ThemeClockView.day(city, it.tempMax, it.tempMin, it.tempMax, it.description, miType(it.icon)) }
            } ?: emptyList())
        }
    )
}

// значки з WeatherRepository.weatherIcon → номери погоди Xiaomi
private fun miType(icon: String) = when (icon) {
    "☀️" -> 0; "⛅" -> 1; "☁️" -> 2; "🌫️" -> 3; "⛈️" -> 7; "🌦️" -> 11; "🌧️" -> 10; "❄️" -> 17; else -> 1
}
```

Показувати, лише коли `theme?.clockScript() != null`. Довге натискання для налаштувань: `setOnLongClickListener`.
`drop(1)`: якщо прогноз лаунчера починається з сьогодні. Якщо з завтра, прибрати.
Замість `miType` можна передавати код Open-Meteo: `ThemeClockView.weatherType(code)`.

## 4. Кольори, док, теки

```kotlin
val t = NubiaTheme.theme
val accent = t?.accent?.takeIf { it != 0 }?.let { Color(it) } ?: AppTheme.colors.accent
```

| Поле `Theme` | Значення (0 або null: тема не каже) |
|---|---|
| `accent` | акцент |
| `tile`, `tileSign` | підкладка ввімкненої плитки та її знак |
| `cardDay`/`cardNight`, `…Edge` | картка й рамка, день/ніч: підходить для `glassBackground`, `glassBorder` |
| `cardCorner`, `cardEdge` | кут і товщина рамки, dp |
| `iconShape` | форма значків, SVG path на полі 100×100 |
| `font()`, `font(вага)` | `Typeface` або null; для Compose див. нижче |
| `home()`, `lock()` | картинки шпалер (системні шпалери й так видно крізь лаунчер) |
| `drawable(ctx, "folder")` | готовий `Drawable`, правильно тягнеться |

Шрифт у Compose: `FontFamily(typeface)` ігнорує `fontWeight`, тож увесь текст стає однієї товщини. Потрібні окремі ваги:

```kotlin
private class ThemeFace(override val weight: FontWeight, val face: Typeface) :
    AndroidFont(FontLoadingStrategy.Blocking, ThemeFaceLoader, FontVariation.Settings()) {
    override val style: FontStyle = FontStyle.Normal
}

private object ThemeFaceLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? = (font as? ThemeFace)?.face
    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? = loadBlocking(context, font)
}

fun fontOf(t: ThemeClient.Theme): FontFamily? {
    val l = listOf(300, 400, 500, 600, 700).mapNotNull { w -> t.font(w)?.let { ThemeFace(FontWeight(w), it) } }
    return if (l.isEmpty()) null else FontFamily(l)
}
```

Імена картинок: `folder`, `folder_open`, `dock`, `dot_on`, `dot_off`, `search`. У багатьох тем є лише частина з них.

## 5. Значки програм
Окремо не передаються: `PackageManager.getApplicationIcon` на цій прошивці вже повертає значки теми. Коли `NubiaTheme` повідомив про зміну, варто одразу викликати наявне перемальовування (`iconProbe` / `redrawIcons` в `AppListViewModel`).

## 6. Вимикач
Радимо налаштування «Вигляд із теми»: коли вимкнено, вважати `theme` за null.
