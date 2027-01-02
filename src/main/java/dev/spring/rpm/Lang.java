package dev.spring.rpm;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Interface texts are written in Russian in the code; this turns them into English when asked. */
final class Lang {
    static boolean english;
    private static final Map<String, String> CACHE = new HashMap<>();
    private static final String[] PAIRS = ("""
            Индикация=Indication|Броня=Armor|Мечи=Swords|Булавы=Maces|Предметы=Items|Блеск чар=Enchant glint|\
            Инвентарь=Inventory|Прицелы=Crosshairs|Категории=Categories|Категория=Category|Все=All|Чарки=Gapples|\
            Гэплы=Golden apples|Морковь=Carrots|Хорус=Chorus|Трапки=Traps|Трезубец=Trident|Перлы=Pearls|Опыт=XP|\
            Крушитель=Crusher|Каратель=Punisher|Раздор=Discord|Тиран=Tyrant|Ярость=Rage|Вихрь=Whirlwind|Мрак=Gloom|\
            Демон=Demon|Обычный тотем=Plain totem|★ Избранное=★ Favorites|Кресты=Crosses|Точки=Dots|Круги=Circles|\
            Свои=Custom|Стандарт=Default|+ Свой=+ Add|‹ Назад=‹ Back|Назад=Back|Сбросить тему=Reset theme|\
            Сбросить=Reset|Применить=Apply|Мод для друга=Mod for a friend|✎ Студия=✎ Studio|Студия=Studio|\
            Выбрано: =Selected: |Выберите тему=Choose a theme|Активная: =Active: |Сияние=Aurora|Поиск по пакам=Search packs|Размер=Size|Крупные предметы на земле и в полёте=Bigger items on the ground and in flight|Чарка=Enchanted apple|Включить все=Enable all|Выключить все=Disable all|Перекрасить:=Recolor:|Основа=Base|Детали=Details|Тени=Shadows|Размер текста=Text size|Жирный текст=Bold text|Фон=Background|Карточки=Cards|Текст=Text|Небо=Sky|Вода=Water|Зелья=Potions|ХотБар=Hotbar|БоссБар=Boss bar|Партиклы=Particles|Звуки=Sounds|Стили=Styles|Готовые стили=Ready styles|Мои стили=My styles|Пусто=Empty|Включить=Use|Сохранить сюда=Save here|Стиль сохранён=Style saved|Полярная ночь=Polar night|Малина=Raspberry|Мята=Mint|Янтарь=Amber|Графит=Graphite|Лёд=Ice|Пиксель=Pixel|Эффекты=Effects|Углы=Corners|Прямые=Square|Чуть-чуть=Slight|Обычные=Normal|Круглые=Round|Сияние за меню=Aurora behind menu|Крутящийся предмет=Spinning item|Анимации=Animations|Звуки меню=Menu sounds|ВКЛ=ON|ВЫКЛ=OFF|Тема=Theme|Собери свой набор паков=Build your own pack set|Выбери паки в каталоге, затем создай конфиг=Pick packs in the catalog, then create a config|Общие=General|Цвета=Colors|Окно=Window|Цвет HEX=HEX color|Нужно 6 символов, например #A45BF0=Enter 6 characters, like #A45BF0|Прозрачность=Opacity|Затемнение=Dimming|Размер меню=Menu size|Зимняя=Winter|\
            Летняя=Summer|Чёрно-серая=Black and grey|Осенняя=Autumn|Хэллоуин=Halloween|Настройки=Settings|\
            Язык=Language|Цвет=Color|Как в теме=Theme color|Жёлтый=Yellow|Красный=Red|Серый=Grey|Зелёный=Green|\
            Чёрный=Black|Голубой=Cyan|Перетащите ZIP в окно игры=Drag a ZIP into the game window|\
            Клик: предпросмотр, двойной клик: применить=Click: preview, double click: apply|\
            Нажмите ✕ ещё раз, чтобы удалить файл=Click ✕ again to delete the file|\
            PNG: перетащите в окно или положите в =PNG: drop into the window or put into |\
            Выберите категорию сверху=Choose a category|Перенесён: =Moved to: |Порядок изменён: дальше в списке — выше приоритет=Order changed: later means higher priority|\
            Убран из библиотеки. Файл сохранён=Removed from the library, file kept|\
            Стандартный вид: нажмите «Применить»=Default look: press Apply|Стандартный прицел=Default crosshair|\
            Стандартный=Default|✔ Применён: =✔ Applied: |Применено паков: =Packs applied: |\
            Часть файлов не найдена=Some files are missing|Паки сброшены=Packs reset|\
            Найдено новых: =New packs: |не паки: =not packs: |Добавлено: =Added: | из = of |Импорт…=Importing…|\
            Чтобы убрать экран загрузки, поставь мод rrls=Install the rrls mod to hide the loading screen|\
            Собираю мод для друга…=Building the mod for a friend…|Паков внутри: =Packs inside: |Отправь другу=Send to a friend:|\
            Не удалось создать файл=Could not create the file|Категории слева=Categories left|Категории сверху=Categories top|\
            Категории снизу=Categories bottom|Категории справа=Categories right|Прицел удалён=Crosshair deleted|\
            Крест =Cross |Точка =Dot |Круг =Circle |бел.=white|зел.=green|гол.=cyan|красн.=red|жёлт.=yellow|\
            Размер =Size |Карандаш=Pencil|Ластик=Eraser|Заливка=Fill|Пипетка=Picker|Зеркало: ВКЛ=Mirror: ON|\
            Зеркало: ВЫКЛ=Mirror: OFF|Сохранить и надеть=Save and apply|Отмена=Undo|Очистить=Clear|Талисман=Totem|\
            Меч=Sword|Булава=Mace|Золотое яблоко=Golden apple|Перка=Pearl|Нагрудник=Chestplate|\
            ЛКМ рисовать, ПКМ стереть, Ctrl+Z отмена=Left draws, right erases, Ctrl+Z undoes|\
            Новая категория=New category|Быстрая загрузка: ВКЛ=Fast swap: ON|Быстрая загрузка: ВЫКЛ=Fast swap: OFF|\
            Нажмите «Готово», чтобы применить=Press Done to apply|Паки будут грузиться полностью=Packs will load fully|Выберите PNG в открывшемся окне=Pick a PNG in the window that opened|\
            Положите PNG в открывшуюся папку и откройте прицелы снова=Put a PNG into the folder and reopen crosshairs|Мрамор=Marble|Пак удалён=Pack deleted|\
            Нажмите ✕ ещё раз: пак удалится с компьютера=Click ✕ again to delete the pack from the computer|+ Создать конфиг=+ New config|Конфиги=Configs|Каталог=Catalog|Избранные=Favorites|\
            Выбери карточку=Pick a card|Готово=Done|⌨ Клавиша=⌨ Key|Времена года=Seasons|Кастомные=Custom themes|\
            Жидкий хром=Liquid chrome|Багровый=Crimson|Фиалковый=Violet|Океан=Ocean|Изумруд=Emerald|Закат=Sunset|\
            Золото=Gold|Сакура=Sakura|+ Создать конфиг из выбранных паков=+ Create a config from selected packs|\
            паков: =packs: |Конфигов пока нет=No configs yet|Перетащи сюда ZIP от друга, чтобы добавить=Drop a friend's ZIP here|\
            Выбери конфиг слева=Pick a config on the left|Переделать (взять выбранное)=Update from selection|\
            Переименовать=Rename|Скинуть другу=Share with a friend|Точно удалить?=Really delete?|Удалить=Delete|\
            Имя конфига=Config name|Новое имя=New name|Сохранить=Save|Конфиг сохранён=Config saved|\
            Конфиг применён: =Config applied: |Конфиг обновлён=Config updated|Конфиг удалён=Config deleted|\
            Конфиг добавлен: =Config added: |Это не конфиг=Not a config|Не получилось=It did not work|\
            Такое имя уже есть=That name exists|Здесь пока пусто=Nothing here yet|Фиолетовый=Purple|Быстро, не точно: ВКЛ=Fast, not exact: ON|\
            Быстро, не точно: ВЫКЛ=Fast, not exact: OFF|Мои паки=My packs|Весенняя=Spring|Неоновая=Neon|Сменено без загрузки=Changed without loading|Паков с обычной загрузкой: =Packs loaded the normal way: |\
            Мгновенная смена не сработала=Instant change failed|Добавить свой ресурспак в мод=Add your own resource pack|\
            ⇩ Перетащи сюда ZIP-файл=⇩ Drop a ZIP file here|Или нажми на пак из папки:=Or click a pack from the folder:|\
            Новых паков в папке нет=No new packs in the folder|Открыть папку=Open folder|Файл для друга=Friend file|\
            ✔ Файл для друга готов=✔ The friend file is ready|Файла для друга ещё нет=No friend file yet|\
            Лежит здесь:=It is here:|Нажми «Мод для друга», и он появится здесь:=Press Mod for a friend, it appears here:|\
            1. Нажми «Показать файл»=1. Press Show file|2. Отправь другу именно этот файл=2. Send your friend this file|\
            3. Друг кладёт его в свою папку mods=3. Your friend puts it into mods|\
            4. Ему нужны Fabric 26.3 и Fabric API=4. Fabric 26.3 and Fabric API are needed|\
            Обычный skins из его mods надо убрать=Remove the normal skins from mods|Показать файл=Show file|\
            Понятно=Got it|Вернуть обычный вид=Restore vanilla look|Название=Name|Создать=Create|Поиск прицела=Search crosshair""").split("\\|");

    /** Longest phrases first, so a short word never breaks a longer one. */
    private static final List<String[]> TABLE = java.util.Arrays.stream(PAIRS)
            .map(p -> p.split("=", 2))
            .sorted(Comparator.comparingInt((String[] p) -> p[0].length()).reversed())
            .toList();

    static String t(String text) {
        if (!english) return text;
        String cached = CACHE.get(text);
        if (cached != null) return cached;
        String result = text;
        for (String[] pair : TABLE) result = result.replace(pair[0], pair[1]);
        CACHE.put(text, result);
        return result;
    }
}
