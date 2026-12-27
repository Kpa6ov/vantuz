package com.he.vantuz.gui;

import java.util.HashMap;
import java.util.Map;

/** One-line explanations shown when the cursor rests on a setting name. */
final class SettingHints {
    private static final Map<String, String> HINTS = new HashMap<>();

    static {
        HINTS.put("Range", "Дистанция удара. Выше 2.9 сервер может посчитать Reach.");
        HINTS.put("FOV", "Угол обзора ауры. 180 — цель со спины, 30 — только перед собой.");
        HINTS.put("Silent Aim", "Поворот уходит серверу, камера остаётся твоей.");
        HINTS.put("Trigger Lock", "Стоишь на цели — аура только бьёт, не наводит.");
        HINTS.put("Lock Angle", "Насколько точно надо смотреть, чтобы включился триггер.");
        HINTS.put("MinFall", "Минимальная высота падения для булавы.");
        HINTS.put("MinCharge", "Заряд удара, при котором бьёт сразу; ниже — только в последний шанс.");
        HINTS.put("Cone", "Угол, в котором ищется цель для смаша.");
        HINTS.put("Delay", "Пауза перед действием, мс.");
        HINTS.put("Active Probe", "При заходе на сервер отправить команды известных античитов и сравнить ответы с ответом на несуществующую команду. Один раз за подключение.");
        HINTS.put("Probe Delay", "Сколько ждать системный ответ на каждую команду активного пробника, мс.");
        HINTS.put("Behavioral Probe", "ОПАСНО: только с твинк-аккаунта! Шлёт характерные читерские пакеты (aim, tinyfly, timer, post) и смотрит на сетбек или кик. По умолчанию выключено; один раз за подключение, в одиночке не работает.");
        HINTS.put("Attempts", "Сколько попыток делает модуль.");
        HINTS.put("Sort", "Как выбирается цель: ближайшая, по здоровью, по углу.");
        HINTS.put("Ignore Walls", "Бить сквозь стены без проверки видимости.");
        HINTS.put("Ignore Vanished", "Не брать игроков, которых нет в списке сервера.");
        HINTS.put("Pause In Creative", "Не работать в креативе — полезно на спавне.");
        HINTS.put("Disable On Death", "Выключаться после смерти.");
        HINTS.put("Hue", "Цвет акцента интерфейса.");
        HINTS.put("Opacity", "Прозрачность фона панелей.");
        HINTS.put("Auto Collapse", "Сворачивает плеер на паузе. Наведи на плеер в инвентаре, чтобы открыть перемотку.");
        HINTS.put("Host", "После смены адреса relay включите ClientChat заново.");
        HINTS.put("Редактор прицела", "Открыть редактор. Предпросмотр не включает модуль.");
        HINTS.put("Оформление HUD", "Предпросмотр экипировки и плашки имени. Редактор не включает модули.");
        HINTS.put("ItemHudScale", "Масштаб экипировки, 70–150%. Масштаб плашки имени настраивается отдельно.");
        HINTS.put("Share Server", "Показывать участникам текущий публичный сервер и его адрес. По умолчанию выключено.");
        HINTS.put("Message Sound", "Звук входящих сообщений: Minecraft, свой файл или без звука.");
        HINTS.put("Message Volume", "Громкость только уведомлений ClientChat.");
        HINTS.put("Sound File", "Выбрать локальный WAV или OGG, прослушать или сбросить.");
        HINTS.put("Scale", "Масштаб всего интерфейса.");
        HINTS.put("Case Sensitive", "Учитывать регистр: «Хуй» и «хуй» станут разными словами.");
        HINTS.put("Regex", "Считать строку регулярным выражением, а не обычным текстом.");
        HINTS.put("Open File", "Открыть список в блокноте. Файл перечитывается каждую секунду.");
        HINTS.put("File", "Имя файла в папке config. Кириллица и пробелы допустимы.");
        HINTS.put("Item", "Предмет-триггер: с него начинается своп на копьё.");
        HINTS.put("Action", "Выбрать действие для совпавшего сообщения.");
        HINTS.put("Restore After", "Через сколько тиков вернуть прежний слот. 1 — рано, 2 обычно хватает.");
        HINTS.put("Air Swing", "Срабатывать по воздуху, без цели под прицелом.");
        HINTS.put("Hold", "Сколько тиков держать кнопку использования на копье.");
        HINTS.put("Double Click", "Окно двойного клика: быстрее — цель ауры, медленнее — друг.");
        HINTS.put("On Ground", "Клик по блоку — ветряной заряд.");
        HINTS.put("On Air", "Клик по воздуху — эндер-пёрл.");
        HINTS.put("On Entity", "Клик по игроку: один — в друзья, два — цель для ауры.");
        HINTS.put("Window", "Сколько секунд считать повторы одним сообщением.");
        HINTS.put("DelayTicks", "Пауза между сообщениями в тиках. 20 тиков = 1 секунда.");
        HINTS.put("Priority Manual", "Цель под прицелом важнее сортировки.");
    }

    private SettingHints() {
    }

    static String of(com.he.vantuz.module.Module owner, String name) {
        if (owner instanceof com.he.vantuz.module.combat.CrystalAura) {
            return switch (name) {
                case "Bind" -> "Клавиша включения модуля. Delete или Backspace снимает привязку.";
                case "AutoAnchor" -> "После ручной установки заряжает якорь один раз и взрывает его. В хотбаре нужны светокамень и другой предмет. MaxSelf здесь не действует.";
                case "Semi" -> "Ставишь кристалл сам, Break подрывает его даже при смертельном уроне себе. Пороги HP не действуют. Manual отключает подрыв.";
                case "Manual" -> "Показывает прогноз урона под прицелом. Все клики делаешь сам. Отключает автоматику кристаллов и якорей.";
                case "Marker" -> "В режиме Manual отмечает точку взрыва кольцом частиц.";
                case "Place" -> "Ставит кристаллы из руки на обсидиан или бедрок. В Semi ставишь сам.";
                case "Break" -> "Разрешает подрыв. В Semi учитываются только новые кристаллы после твоего клика.";
                case "HostileOnly" -> "Выбирает только монстров. Если выключить, целью могут стать мирные мобы и питомцы.";
                case "Priority" -> "Nearest выбирает ближайшего моба, Health — моба с наименьшим запасом HP, Crosshair — ближайшего к прицелу.";
                case "TargetRange" -> "Радиус поиска мобов вокруг тебя в блоках. Дальность клика задаётся отдельно.";
                case "FOV" -> "Полный угол поиска. При 90° цель должна быть в пределах 45° от прицела. При 360° поиск идёт во всех направлениях.";
                case "VisibleOnly" -> "Требует прямую видимость моба. Видимость основания и кристалла проверяется всегда.";
                case "PlacePriority" -> "Closest выбирает ближайшее место к мобу, Damage — наибольший урон цели. Balanced вычитает урон себе и 1 HP за блок расстояния.";
                case "TargetDistance" -> "Максимум блоков от точки взрыва до ног моба с учётом высоты. Дальность от игрока задаёт PlaceRange.";
                case "PreferNearest" -> "В Balanced и Damage выбирает ближайшую позицию среди тех, что уступают лучшей не более 1 балла. В Closest расстояние уже главное.";
                case "PlaceRange" -> "Расстояние в блоках от глаз до центра верхней грани основания. Действует и предел досягаемости игры.";
                case "BreakRange" -> "Расстояние от глаз до хитбокса кристалла в блоках. При включённом Break влияет и на выбор места установки.";
                case "PlaceDelay" -> "Пауза после попытки установки до следующего действия с кристаллом. 5 тиков при 20 TPS — четверть секунды.";
                case "BreakDelay" -> "Пауза после удара по кристаллу до следующего действия. 20 тиков при 20 TPS — секунда.";
                case "MinAge" -> "Сколько клиентских тиков должен прожить кристалл перед ударом. При нуле ждать не нужно.";
                case "Hand" -> "Рука для кристалла. Auto сначала проверяет основную, затем вторую. Main — только основная, Off — только вторая.";
                case "PauseOnUse" -> "Приостанавливает автоматику кристаллов, пока ты используешь предмет, например ешь.";
                case "GroundOnly" -> "Разрешает автоматические действия только на земле. В прыжке цепочка якоря прерывается.";
                case "MinHealth" -> "Порог обычного здоровья для автоматики в выживании. 8 HP — четыре сердца. Золотые сердца не учитываются. В Semi порог отключён для кристаллов.";
                case "ReserveHP" -> "После расчётного взрыва кристалла должно остаться больше этого запаса HP. Золотые сердца учитываются. В Semi этот запас не проверяется.";
                case "DryRun" -> "Записывает план действий с кристаллами в latest.log без автоматических кликов. AutoAnchor тоже отключается.";
                case "MinDamage" -> "Минимальный расчётный урон мобу от кристалла до брони. 2 HP — одно сердце.";
                case "MaxSelf" -> "Предел урона себе от кристалла до брони в выживании. На Semi и якоря не распространяется.";
                case "Diagnostics" -> "Пишет причины пауз и действия в logs/latest.log с меткой [crys]. При отключении показывает число попыток.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.extras.AutoArmor && name.equals("Keep Elytra")) {
            return "Не заменять надетые элитры нагрудником. Остальные части брони подбираются как обычно.";
        }
        if (owner instanceof com.he.vantuz.module.combat.SpearSwap && name.equals("Item")) {
            return "Предметы, с которыми разрешён свап на копьё. Пустой список отключает срабатывание.";
        }
        if (owner instanceof com.he.vantuz.module.extras.MiddleClickPearl) {
            return switch (name) {
                case "Delay" -> "Пауза между использованиями пёрла и ветряного заряда, мс. На клики по игроку не влияет.";
                case "Double Click" -> "Окно двойного клика по одному игроку. Одиночный клик меняет статус друга после ожидания.";
                case "On Entity" -> "Клик по игроку: один — добавить или убрать друга, два — выбрать цель ауры.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.extras.Nametags) {
            return switch (name) {
                case "Range" -> "Дальность подписи. За пределами остаётся ванильное имя.";
                case "Ping" -> "Показывать задержку, если она известна из списка игроков.";
                case "Prefix" -> "Показывать префикс команды или списка игроков, если он задан.";
                case "PlateOpacity" -> "Прозрачность фона плашки. Текст остаётся видимым.";
                case "NameplateMode" -> "Компакт — все разрешённые поля; Без пинга скрывает задержку; Мини оставляет имя, значок и здоровье. Выключатели полей не изменяются.";
                case "ServerSuffix" -> "Показывать серверный суффикс, кроме режима Мини. Голосовые значки сохраняются независимо.";
                case "NameplateScale" -> "Масштаб плашки имени, 75–125%, независимо от экипировки.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.render.PlayerESP) {
            return switch (name) {
                case "Range" -> "На каком расстоянии показывать рамки и ItemPanel. 0 — без ограничения.";
                case "Fill" -> "Плотность заливки рамки, %. 0 — без заливки (только контур).";
                case "Line Width" -> "Толщина контура рамки.";
                case "Through Walls" -> "Рисовать рамки поверх стен. Если выключить, рамка скрывается за блоками.";
                case "Invisible" -> "Показывать невидимых игроков: рамки и ItemPanel. Цвет рамки берётся из Invisible Color.";
                case "Invisible Color" -> "Цвет рамки невидимых игроков; важнее цвета друга, радуги и RangeTint.";
                case "Only Enemies" -> "Не показывать друзей совсем: ни рамку, ни ItemPanel. Остальные игроки считаются врагами.";
                case "Box" -> "Заливка рамки; её плотность задаёт Fill.";
                case "Outline" -> "Контур рамки.";
                case "RangeTint" -> "Зелёный цвет, если игрок в пределах StrikeRange, иначе красный.";
                case "StrikeRange" -> "Дальность удара для зелёного цвета RangeTint.";
                case "Rainbow" -> "Переливающийся цвет рамки вместо EnemyColor и RangeTint.";
                case "EnemyColor" -> "Цвет рамки игроков, которые не друзья.";
                case "FriendColor" -> "Цвет рамки друзей (если не включён Only Enemies).";
                case "ItemPanel" -> "Окно с экипировкой и зачарованиями над игроком.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.render.ChestESP) {
            return switch (name) {
                case "Range" -> "Дистанция поиска сундуков, бочек, шалкеров и предметов. 0 — без ограничения (скан до 256 блоков).";
                case "Chests" -> "Показывать сундуки и ловушки-сундуки.";
                case "Barrels" -> "Показывать бочки.";
                case "Shulkers" -> "Показывать шалкеры.";
                case "Items" -> "Показывать выпавшие предметы.";
                case "Color" -> "RGB задаёт цвет контура и заливки; прозрачность заливки — Fill.";
                case "Fill" -> "Плотность заливки, %. 0 — только контур.";
                case "Line Width" -> "Толщина контура.";
                case "Through Walls" -> "Рисовать поверх стен; иначе рамки скрываются за блоками.";
                case "Outline" -> "Рисовать контур; если выключить, останется только заливка (при Fill > 0).";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.render.StorageESP) {
            return switch (name) {
                case "Range" -> "Дистанция поиска контейнеров. 0 — без ограничения (скан до 256 блоков).";
                case "Hoppers" -> "Показывать воронки.";
                case "Furnaces" -> "Показывать печи, плавильни и коптильни.";
                case "Dispensers" -> "Показывать раздатчики (без выбрасывателей).";
                case "Droppers" -> "Показывать выбрасыватели.";
                case "Color" -> "RGB задаёт цвет контура и заливки; прозрачность заливки — Fill.";
                case "Fill" -> "Плотность заливки, %. 0 — только контур.";
                case "Line Width" -> "Толщина контура.";
                case "Through Walls" -> "Рисовать поверх стен; иначе рамки скрываются за блоками.";
                case "Outline" -> "Рисовать контур; если выключить, останется только заливка (при Fill > 0).";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.render.Tracers) {
            return switch (name) {
                case "Range" -> "Дистанция до игроков, для которых рисуется стрелка. 0 — без ограничения.";
                case "Radius" -> "Радиус кольца стрелок вокруг прицела.";
                case "Color" -> "Цвет стрелки для обычных игроков.";
                case "Only Offscreen" -> "Рисовать стрелку только если игрок вне экрана/поля зрения; для видимых на экране стрелка скрыта.";
                case "Invisible" -> "Показывать невидимых игроков отдельным цветом; если выключить — не рисовать их.";
                case "Invisible Color" -> "Цвет стрелки для невидимых игроков.";
                case "Friend Color" -> "Цвет стрелки для друзей (Friends).";
                case "Size" -> "Масштаб стрелки; точка стрелки остаётся на кольце.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.combat.NoMiss) {
            return switch (name) {
                case "Players" -> "Разрешать ручные удары по игрокам.";
                case "Hostile Mobs" -> "Разрешать ручные удары по враждебным мобам.";
                case "Passive Mobs" -> "Разрешать ручные удары по остальным мобам, включая нейтральных.";
                case "Other Entities" -> "Разрешать удары по стойкам для брони, лодкам и другим сущностям.";
                case "Block Breaking" -> "Разрешать начало и удержание добычи блока.";
                case "Weapon Only" -> "Применять фильтр только с мечом, топором, копьём, булавой или трезубцем.";
                case "Swing Animation" -> "При отмене клика показывать взмах только у тебя, без отправки на сервер.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.combat.FullCharge) {
            return switch (name) {
                case "Charge" -> "Минимальный заряд для ручного удара по сущности, в процентах.";
                case "Weapon Only" -> "Проверять заряд только с мечом, топором, копьём, булавой или трезубцем.";
                case "Show Indicator" -> "Показывать готовность удара рядом с прицелом.";
                case "Swing Animation" -> "При отмене клика показывать взмах только у тебя, без отправки на сервер.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.combat.Hitboxes) {
            return switch (name) {
                case "Expand" -> "На сколько блоков расширять хитбокс для наведения и рисовать боксы. Работает только в пределах Range, с учётом фильтров и Only With Weapon. Сервер видит исходный хитбокс.";
                case "Attack Margin" -> "Добавка к допуску дальности оружия с компонентом ATTACK_RANGE: ваниль прибавляет её к максимальной дальности удара. Действует глобально, независимо от Range и Players/Mobs; сервер может проверять дальность.";
                case "Range" -> "Максимальная дистанция от игрока до цели для Expand, боксов и ESP. 0 — без ограничения. На Attack Margin не влияет.";
                case "Players" -> "Применять Expand и боксы к игрокам.";
                case "Mobs" -> "Применять Expand и боксы к мобам.";
                case "Only With Weapon" -> "Expand, Attack Margin и боксы работают, только если в основной руке предмет с компонентом ATTACK_RANGE. ESP от этого не зависит.";
                case "Invisible" -> "Применять Expand и рисовать боксы у невидимых сущностей. ESP настраивается отдельно (ESP Invisible).";
                case "Render" -> "Рисовать границы сущностей: белый исходный и цветной расширенный бокс. Можно выключить, оставив ESP.";
                case "Original Box" -> "Рисовать тонкий белый бокс исходного размера рядом с расширенным (когда Expand больше нуля).";
                case "Box Color" -> "Цвет контура расширенного бокса.";
                case "Line Width" -> "Толщина линий боксов и контура ESP.";
                case "ESP" -> "Заливка и контур сущностей. Работает независимо от Render и Only With Weapon.";
                case "ESP Players Only" -> "ESP только для игроков. Если выключить, ESP рисуется и для мобов, предметов и других сущностей.";
                case "ESP Invisible" -> "Показывать ESP у невидимых сущностей; цвет берётся из ESP Invisible Color.";
                case "ESP Through Walls" -> "Рисовать ESP поверх стен, без проверки перекрытия. На боксы не влияет.";
                case "ESP Fill" -> "Прозрачность заливки ESP в процентах. 0 — только контур.";
                case "ESP Color" -> "Цвет ESP обычных сущностей.";
                case "ESP Invisible Color" -> "Цвет ESP невидимых сущностей.";
                default -> of(name);
            };
        }
        if (owner instanceof com.he.vantuz.module.combat.MaceKiller) {
            return switch (name) {
                case "SyncKillAura" -> "Синхронизация MaceKiller (Force) с KillAura (Click): после spoofFall включается кулдаун, и на это время KillAura не наводится и не перехватывает клик.";
                case "SyncCooldown" -> "Длительность кулдауна после spoofFall в тиках: 20 тиков — 1 секунда. Пока он активен, Force не отправляет новый spoofFall, а KillAura Click не наводится и не бьёт.";
                default -> of(name);
            };
        }
        return of(name);
    }

    static String label(com.he.vantuz.module.Module owner, String name) {
        if (owner instanceof com.he.vantuz.module.extras.AutoArmor && name.equals("Keep Elytra")) {
            return "Сохранять элитры";
        }
        if (owner instanceof com.he.vantuz.module.combat.SpearSwap && name.equals("Item")) {
            return "Предметы";
        }
        if (owner instanceof com.he.vantuz.module.combat.FullCharge && name.equals("Charge")) {
            return "Заряд, %";
        }
        if (owner instanceof com.he.vantuz.module.extras.Nametags) {
            return switch (name) {
                case "Range" -> "Дальность";
                case "Health" -> "Здоровье";
                case "Distance" -> "Расстояние";
                case "Ping" -> "Пинг";
                case "Prefix" -> "Префикс";
                case "PlateOpacity" -> "Фон плашки";
                case "NameplateMode" -> "Вид плашки";
                case "ServerSuffix" -> "Серверный суффикс";
                case "NameplateScale" -> "Масштаб плашки";
                default -> name;
            };
        }
        if (owner instanceof com.he.vantuz.module.render.PlayerESP) {
            return switch (name) {
                case "ItemArmor" -> "Броня";
                case "ItemOffhand" -> "Вторая рука";
                case "ItemEnchantments" -> "Зачарования";
                case "ItemHudScale" -> "Масштаб HUD";
                default -> name;
            };
        }
        return name;
    }

    static String of(String name) {
        String shared=HINTS.get(name);
        return shared!=null?shared:com.he.vantuz.module.render.StatisticsHud.hint(name);
    }

    record Hint(String name, String text) {
    }
}
