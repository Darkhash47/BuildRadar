package ua.buildradar

import java.util.Locale

/** In-app translations. Index: 0 = ru, 1 = uk, 2 = en. */
object L {
    val codes = listOf("ru", "uk", "en")
    val names = listOf("Русский", "Українська", "English")

    var lang = 1
    val locale: Locale get() = Locale.forLanguageTag(codes[lang])

    fun t(key: String): String = map[key]?.get(lang) ?: key
    fun f(key: String, vararg args: Any): String = String.format(locale, t(key), *args)

    fun defaultFor(systemLang: String): Int = when (systemLang) {
        "uk" -> 1
        "ru", "be", "kk" -> 0
        else -> 2
    }

    private val map: Map<String, List<String>> = mapOf(
        "menu" to listOf("Меню", "Меню", "Menu"),
        "tagline" to listOf("Хакатоны мира и Украины", "Хакатони світу та України", "Hackathons worldwide and in Ukraine"),
        "hero_word" to listOf("HACKATHONS", "HACKATHONS", "HACKATHONS"),
        "hero_side" to listOf("Найди\nпострой\nпобеди", "Знайди\nзбудуй\nпереможи", "Find\nbuild\nwin"),
        "est" to listOf("Devpost · DOU", "Devpost · DOU", "Devpost · DOU"),

        "updated" to listOf("Обновлено %s", "Оновлено %s", "Updated %s"),
        "updating" to listOf("Обновление…", "Оновлення…", "Updating…"),
        "offline" to listOf("Нет сети · данные от %s", "Немає мережі · дані від %s", "Offline · data from %s"),
        "no_conn" to listOf("Нет подключения", "Немає з'єднання", "No connection"),
        "refresh_failed" to listOf("Не удалось обновить, показаны сохранённые данные", "Не вдалося оновити, показано збережені дані", "Couldn't update, showing saved data"),
        "source_failed" to listOf("Источник %s сейчас недоступен", "Джерело %s зараз недоступне", "%s is unavailable right now"),

        "featured_saved" to listOf("Избранное", "Обране", "Saved"),
        "featured_next" to listOf("Ближайший дедлайн", "Найближчий дедлайн", "Next deadline"),
        "featured_start" to listOf("Скоро старт", "Скоро старт", "Starting soon"),
        "to_deadline" to listOf("До дедлайна", "До дедлайну", "Until deadline"),
        "to_start" to listOf("До старта", "До старту", "Until start"),
        "view" to listOf("Подробнее", "Детальніше", "View details"),

        "numbers" to listOf("Цифры\nэтой недели.", "Цифри\nцього тижня.", "Numbers\nthis week."),
        "st_open" to listOf("Открыты сейчас", "Відкриті зараз", "Open now"),
        "st_soon" to listOf("Старт за 7 дней", "Старт за 7 днів", "Start in 7 days"),
        "st_prize" to listOf("Призовой фонд", "Призовий фонд", "In prizes"),

        "selected" to listOf("Хакатоны", "Хакатони", "Hackathons"),
        "search_hint" to listOf("Название, тема, город", "Назва, тема, місто", "Name, theme, city"),
        "tab_all" to listOf("Все", "Усі", "All"),
        "tab_open" to listOf("Открыты", "Відкриті", "Open"),
        "tab_upcoming" to listOf("Скоро", "Незабаром", "Upcoming"),
        "tab_online" to listOf("Онлайн", "Онлайн", "Online"),
        "tab_onsite" to listOf("Очно", "Наживо", "In person"),
        "tab_ua" to listOf("Украина", "Україна", "Ukraine"),
        "tab_fav" to listOf("Избранное", "Обране", "Saved"),

        "sec_open" to listOf("Открыты сейчас", "Відкриті зараз", "Open now"),
        "sec_week" to listOf("Старт на этой неделе", "Старт цього тижня", "Starting this week"),
        "sec_later" to listOf("Позже", "Пізніше", "Later"),
        "sorted" to listOf("Сортировка: %s", "Сортування: %s", "Sorted by %s"),

        "u_d" to listOf("д", "д", "d"),
        "u_h" to listOf("ч", "год", "h"),
        "u_m" to listOf("мин", "хв", "min"),
        "c_days" to listOf("дней", "днів", "days"),
        "c_hours" to listOf("часов", "годин", "hours"),
        "c_min" to listOf("минут", "хвилин", "min"),
        "c_sec" to listOf("секунд", "секунд", "sec"),

        "left_deadline" to listOf("дедлайн через %s", "дедлайн через %s", "deadline in %s"),
        "left_start" to listOf("старт через %s", "старт через %s", "starts in %s"),
        "ended" to listOf("Завершён", "Завершено", "Ended"),
        "today" to listOf("сегодня", "сьогодні", "today"),

        "online" to listOf("Онлайн", "Онлайн", "Online"),
        "onsite" to listOf("Очно", "Наживо", "In person"),
        "teams" to listOf("%d участников", "%d учасників", "%d participants"),
        "invite" to listOf("По приглашению", "За запрошенням", "Invite only"),
        "top" to listOf("TOP", "TOP", "TOP"),

        "f_dates" to listOf("Даты", "Дати", "Dates"),
        "f_deadline" to listOf("Приём проектов до", "Прийом проєктів до", "Submissions close"),
        "f_where" to listOf("Где", "Де", "Where"),
        "f_prize" to listOf("Призы", "Призи", "Prizes"),
        "f_people" to listOf("Участники", "Учасники", "Participants"),
        "f_org" to listOf("Организатор", "Організатор", "Organizer"),
        "f_cost" to listOf("Участие", "Участь", "Entry"),
        "f_source" to listOf("Источник", "Джерело", "Source"),
        "f_themes" to listOf("Темы", "Теми", "Themes"),
        "time_note" to listOf(
            "Источник указывает только даты. Точное время дедлайна смотрите на странице хакатона.",
            "Джерело вказує лише дати. Точний час дедлайну дивіться на сторінці хакатону.",
            "The source lists dates only. Check the exact deadline time on the hackathon page."
        ),

        "btn_register" to listOf("Регистрация", "Реєстрація", "Register"),
        "btn_open" to listOf("Открыть страницу", "Відкрити сторінку", "Open page"),
        "btn_calendar" to listOf("Дедлайн в календарь", "Дедлайн у календар", "Add deadline to calendar"),
        "btn_gallery" to listOf("Проекты участников", "Проєкти учасників", "Project gallery"),
        "a_fav_add" to listOf("В избранное", "До обраного", "Save"),
        "a_fav_remove" to listOf("Убрать из избранного", "Прибрати з обраного", "Remove from saved"),
        "a_share" to listOf("Поделиться", "Поділитися", "Share"),
        "a_copy" to listOf("Скопировать ссылку", "Скопіювати посилання", "Copy link"),
        "a_hide" to listOf("Скрыть", "Приховати", "Hide"),
        "back" to listOf("Назад", "Назад", "Back"),
        "fav_added" to listOf("Добавлено в избранное", "Додано до обраного", "Saved"),
        "fav_removed" to listOf("Убрано из избранного", "Прибрано з обраного", "Removed"),
        "copied" to listOf("Ссылка скопирована", "Посилання скопійовано", "Link copied"),
        "hidden_toast" to listOf("Скрыто. Вернуть можно в настройках", "Приховано. Повернути можна в налаштуваннях", "Hidden. Restore it in Settings"),
        "no_calendar" to listOf("Не найдено приложение календаря", "Не знайдено застосунок календаря", "No calendar app found"),
        "no_link" to listOf("Не удалось открыть ссылку", "Не вдалося відкрити посилання", "Couldn't open the link"),
        "shared_from" to listOf("Hackathon Radar by Sen_txl", "Hackathon Radar by Sen_txl", "Hackathon Radar by Sen_txl"),

        "e_loading_t" to listOf("Собираем хакатоны", "Збираємо хакатони", "Collecting hackathons"),
        "e_loading_s" to listOf("Загружаем Devpost и DOU, это займёт несколько секунд", "Завантажуємо Devpost і DOU, це займе кілька секунд", "Loading Devpost and DOU, this takes a few seconds"),
        "e_noconn_t" to listOf("Нет данных", "Немає даних", "No data"),
        "e_noconn_s" to listOf("Проверьте подключение к интернету и попробуйте ещё раз", "Перевірте підключення до інтернету та спробуйте ще раз", "Check your connection and try again"),
        "retry" to listOf("Повторить", "Повторити", "Retry"),
        "e_search_t" to listOf("Ничего не найдено", "Нічого не знайдено", "Nothing found"),
        "e_search_s" to listOf("Измените запрос или фильтры", "Змініть запит або фільтри", "Try another search or filter"),
        "e_fav_t" to listOf("Избранное пусто", "Обране порожнє", "Nothing saved yet"),
        "e_fav_s" to listOf("Отмечайте хакатоны звёздочкой, и они появятся здесь и в виджетах", "Позначайте хакатони зірочкою, і вони з'являться тут і у віджетах", "Star hackathons to see them here and in widgets"),
        "e_cat_t" to listOf("Пока пусто", "Поки порожньо", "Nothing here yet"),
        "e_cat_s" to listOf("В этой категории сейчас нет хакатонов", "У цій категорії зараз немає хакатонів", "No hackathons in this category right now"),
        "e_filter_t" to listOf("Фильтры скрыли всё", "Фільтри приховали все", "Filters hid everything"),
        "e_filter_s" to listOf("Ослабьте условия или сбросьте фильтры", "Послабте умови або скиньте фільтри", "Relax the filters or reset them"),
        "pull" to listOf("Потяните, чтобы обновить", "Потягніть, щоб оновити", "Pull to refresh"),
        "release" to listOf("Отпустите для обновления", "Відпустіть для оновлення", "Release to refresh"),

        "filters" to listOf("Фильтры", "Фільтри", "Filters"),
        "fl_format" to listOf("Формат", "Формат", "Format"),
        "fl_source" to listOf("Источник", "Джерело", "Source"),
        "fl_prize" to listOf("Призовой фонд от", "Призовий фонд від", "Prize pool from"),
        "fl_theme" to listOf("Тема", "Тема", "Theme"),
        "fl_sort" to listOf("Сортировка", "Сортування", "Sort by"),
        "any" to listOf("Любой", "Будь-який", "Any"),
        "s_deadline" to listOf("По дедлайну", "За дедлайном", "Deadline"),
        "s_prize" to listOf("По призам", "За призами", "Prizes"),
        "s_people" to listOf("По участникам", "За учасниками", "Participants"),
        "f_reset" to listOf("Сбросить", "Скинути", "Reset"),
        "f_apply" to listOf("Показать: %d", "Показати: %d", "Show %d"),

        "settings" to listOf("Настройки", "Налаштування", "Settings"),
        "theme" to listOf("Оформление", "Оформлення", "Appearance"),
        "theme_system" to listOf("Как в системе", "Як у системі", "System default"),
        "theme_light" to listOf("Светлая", "Світла", "Light"),
        "theme_dark" to listOf("Тёмная", "Темна", "Dark"),
        "th_presets" to listOf("Готовые темы", "Готові теми", "Presets"),
        "th_noir" to listOf("Нуар", "Нуар", "Noir"),
        "th_ivory" to listOf("Слоновая кость", "Слонова кістка", "Ivory"),
        "th_forest" to listOf("Лес", "Ліс", "Forest"),
        "th_sand" to listOf("Песок", "Пісок", "Sand"),
        "th_plum" to listOf("Слива", "Слива", "Plum"),
        "th_signal" to listOf("Сигнал", "Сигнал", "Signal"),
        "th_custom" to listOf("Своя тема", "Своя тема", "Custom"),
        "th_edit" to listOf("Настроить свою тему", "Налаштувати свою тему", "Customize your theme"),
        "th_bg" to listOf("Фон", "Тло", "Background"),
        "th_fg" to listOf("Текст", "Текст", "Text"),
        "th_accent" to listOf("Акцент", "Акцент", "Accent"),
        "th_panel" to listOf("Панели", "Панелі", "Panels"),
        "th_auto" to listOf("Авто", "Авто", "Auto"),
        "th_hex" to listOf("Свой цвет, HEX", "Свій колір, HEX", "Custom color, HEX"),
        "th_save" to listOf("Сохранить и применить", "Зберегти й застосувати", "Save and apply"),
        "th_reset" to listOf("Сбросить", "Скинути", "Reset"),
        "th_low" to listOf("Низкий контраст: текст будет плохо читаться", "Низький контраст: текст погано читатиметься", "Low contrast: text will be hard to read"),
        "language" to listOf("Язык", "Мова", "Language"),
        "sources" to listOf("Источники", "Джерела", "Sources"),
        "src_devpost" to listOf("Devpost: мировые онлайн и очные хакатоны", "Devpost: світові онлайн та очні хакатони", "Devpost: worldwide online and in-person hackathons"),
        "src_dou" to listOf("DOU: хакатоны и CTF в Украине", "DOU: хакатони та CTF в Україні", "DOU: hackathons and CTFs in Ukraine"),
        "notif" to listOf("Уведомления", "Сповіщення", "Notifications"),
        "notif_on" to listOf("Напоминать об избранных", "Нагадувати про обрані", "Remind me about saved hackathons"),
        "lead_0" to listOf("За 3 дня до дедлайна", "За 3 дні до дедлайну", "3 days before the deadline"),
        "lead_1" to listOf("За сутки до дедлайна", "За добу до дедлайну", "1 day before the deadline"),
        "lead_2" to listOf("В день старта", "У день старту", "On the start day"),
        "n_0" to listOf("Дедлайн через 3 дня", "Дедлайн через 3 дні", "Deadline in 3 days"),
        "n_1" to listOf("Дедлайн завтра", "Дедлайн завтра", "Deadline tomorrow"),
        "n_2" to listOf("Хакатон стартует сегодня", "Хакатон стартує сьогодні", "Starts today"),
        "notif_hint" to listOf("Напоминания приходят для хакатонов, отмеченных звёздочкой.", "Нагадування надходять для хакатонів, позначених зірочкою.", "Reminders come for starred hackathons."),
        "notif_denied" to listOf("Уведомления выключены. Разрешите их в настройках Android", "Сповіщення вимкнені. Дозвольте їх у налаштуваннях Android", "Notifications are off. Allow them in Android settings"),
        "widget" to listOf("Виджеты", "Віджети", "Widgets"),
        "widget_hint" to listOf(
            "Три виджета: мини (2×1), обычный (4×2) и список (4×3). Они показывают избранные хакатоны по очереди, а если избранного нет, то ближайшие дедлайны. Долгое нажатие на главном экране, затем «Виджеты» и Hackathon Radar.",
            "Три віджети: міні (2×1), звичайний (4×2) і список (4×3). Вони показують обрані хакатони по черзі, а якщо обраного немає, то найближчі дедлайни. Довге натискання на головному екрані, потім «Віджети» і Hackathon Radar.",
            "Three widgets: mini (2×1), regular (4×2) and list (4×3). They show your saved hackathons in order, or the nearest deadlines if nothing is saved. Long-press the home screen, then Widgets and Hackathon Radar."
        ),
        "w_empty" to listOf("Нет хакатонов", "Немає хакатонів", "No hackathons"),
        "w_more" to listOf("+ ещё %d в очереди", "+ ще %d у черзі", "+ %d more in queue"),
        "hidden_sec" to listOf("Скрытые хакатоны", "Приховані хакатони", "Hidden hackathons"),
        "hidden_count" to listOf("Скрыто: %d", "Приховано: %d", "Hidden: %d"),
        "restore_all" to listOf("Вернуть все", "Повернути всі", "Restore all"),
        "platforms" to listOf("Другие площадки", "Інші майданчики", "More platforms"),
        "platforms_note" to listOf(
            "У этих площадок нет открытого списка для приложений, поэтому они открываются в браузере.",
            "Ці майданчики не мають відкритого списку для застосунків, тому відкриваються в браузері.",
            "These platforms have no open feed for apps, so they open in your browser."
        ),
        "about" to listOf("О приложении", "Про застосунок", "About"),
        "about_text" to listOf(
            "Hackathon Radar собирает хакатоны с Devpost и украинские события с DOU в одном месте. Последний список хранится на устройстве и открывается без интернета.",
            "Hackathon Radar збирає хакатони з Devpost та українські події з DOU в одному місці. Останній список зберігається на пристрої та відкривається без інтернету.",
            "Hackathon Radar collects hackathons from Devpost and Ukrainian events from DOU in one place. The last list is stored on your device and works offline."
        ),
        "tip" to listOf(
            "Долгое нажатие на хакатон открывает быстрые действия. Потяните список вниз, чтобы обновить.",
            "Довге натискання на хакатон відкриває швидкі дії. Потягніть список донизу, щоб оновити.",
            "Long-press a hackathon for quick actions. Pull the list down to refresh."
        ),
        "version" to listOf("Версия", "Версія", "Version"),
        "author" to listOf("Автор", "Автор", "Author"),
        "made_by" to listOf("Сделано", "Зроблено", "Made by"),
        "github_profile" to listOf("Профиль на GitHub", "Профіль на GitHub", "GitHub profile"),
        "footer" to listOf("Идеи\nв результат.", "Ідеї\nв результат.", "Ideas\ninto impact."),
    )
}
