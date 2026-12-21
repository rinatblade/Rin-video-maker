#!/usr/bin/env python3
"""Adds selected gl-transitions to the app.  Usage: import_gl.py <path to a gl-transitions clone>"""
import os, sys, shutil
from gl_convert import convert

# category -> "SourceName:Russian name; ..."
SELECT = {
"Бумага и объём": """Accordion:Гармошка; BookFlip:Перелистывание книги; BrickCollapse:Обвал кирпичей; ButterflyFlight:Полёт бабочки; CardDeal:Раздача карт; CardStunt:Живые карточки; CardSwipe:Смахнуть карту; Clothesline:На верёвке; CoinSettle:Упавшая монета; CornerPin:За уголок; Crumple:Скомканный лист; Cube:Куб с отражением; CylinderRoll:Свиток; Donut:Бублик; Doorway:Дверной проём; DominoFall:Домино; FallOver:Опрокидывание; Flutter:Порхающий лист; FoilBalloon:Фольгированный шар; Fold:Сгиб; Funnel:Воронка ткани; Gallery:Галерея; Globe:Глобус; HandPlane:Рубанок; HerringboneFold:Складки ёлочкой; HingedSquares:Квадраты на петлях; InsideCube:Внутри куба; InvertedPageCurl:Загиб страницы; Kite:Воздушный змей; PaperFold:Оригами; PaperLayers:Слои бумаги; PaperPlane:Бумажный самолётик; PaperTear:Разрыв бумаги; PinchLift:Приподнять ткань; PuzzleCube:Кубик-головоломка; RibbonTwist:Атласная лента""",
"Свет и огонь": """Arcing:Электрические дуги; BlackLight:Ультрафиолет; Bleach:Выбеливание; BloomDissolve:Свечение; BurnThrough:Прожжённая плёнка; DreamyZoom:Светлая мечта; FlameJets:Языки пламени; FlameWipe:Огненная волна; FlashFade:Мягкая вспышка; GlitterDissolve:Блёстки; GoldenHour:Золотой час; JacobsLadder:Молния-лестница; LaserClean:Лазерный луч; LensFlare:Блик объектива; LichtenbergBurn:Узоры молнии; LightRays:Лучи света; LightStreaks:Световые полосы; LightWipe:Луч прожектора; LightningFlash:Гроза; LightningRift:Разлом молнии; Nightfall:Наступление ночи; Overexposure:Пересвет; PrimaryLights:Цветные прожекторы; SparkCurtain:Искристый дождь; SkyLanterns:Небесные фонарики; SpotlightWipe:Софит; ShadowPlay:Игра теней; SlitScan:Световая щель""",
"Природа и погода": """AirShow:Розовые облака; Blossom:Цветение; Champagne:Пена шампанского; CloudBanks:Гряды облаков; CloudDive:Нырок в облака; Condensation:Запотевшее стекло; CryoJets:Ледяной пар; Downburst:Ливень; Drench:Окатить водой; FrostWipe:Морозный узор; IceFerns:Ледяные папоротники; LeafWipe:Большой лист; FlowerWipe:Распустившийся цветок; LiquidFill:Наполнение водой; PetalGust:Порыв лепестков; SandThrough:Песок времени; Sandblast:Песчаная буря; ShoreWash:Морской прибой; SmokeDissolve:Дым; SnowballFight:Снежки; Snowflake:Снежинка; WaterDrop:Капля; WaterfallWipe:Водопад; WaterWindow:Окно в воде; RainPuddle:Лужа под дождём; Whirlwind:Смерч; Wind:Ветер; Vaporize:Испарение; GalacticYear:Галактика; AccretionDisk:Чёрная дыра""",
"Краски и жидкости": """BeadUp:Бусины-капли; BrushWipe:Мазок кисти; ColorPowder:Краски холи; ColorFields:Цветовые поля; Curdle:Разводы; DirectionalWarp:Плавный наплыв; FoldedInk:Чернильный отпечаток; GreaseSpots:Расплывающиеся пятна; HandPrints:Отпечатки ладоней; HeatShrink:Плавление плёнки; HoneyDrip:Капля мёда; InkBleed:Чернила по бумаге; LavaLamp:Лавовая лампа; LuminanceMelt:Таяние; MarblingDissolve:Мрамор эбру; MeltedCrayons:Восковые мелки; Merger:Спиральное слияние; NailPolish:Лаковый мазок; PaintBucket:Заливка краской; SoapDrop:Мыльная капля; SoapFilm:Мыльная плёнка; SplatterWipe:Брызги краски; Streamgraph:Цветные реки; WatercolorDissolve:Акварель; Soak:Пропитка""",
"Фигуры и шторки": """ApertureWipe:Лепестки диафрагмы; ArrowWipe:Стрела; Atom:Атомы; BandWipe:Ленты навстречу; BillowWipe:Завитки волн; BowTie:Бабочка-бант; Braid:Коса; CircleBurst:Круговой взрыв; CircleIris:Ирис; CirclePacking:Пузыри-круги; ClockWipe:Циферблат; CurtainRise:Подъём занавеса; Curtains:Театральный занавес; CurvedWipe:Дуга; Cymatics:Узоры звука; EyeBlink:Моргание; Gape:Распахнутый овал; GoldenSpiral:Золотая спираль; HeartWipe:Большое сердце; HilbertWipe:Лабиринт; KeyholeWipe:Замочная скважина; PaperLayers:Слои бумаги; PlasmaGlobe:Плазменный шар; RadarSweep:Радар; RingSpin:Вращающиеся кольца; RingsWipe:Кольца; SawtoothWipe:Зубцы; SlashSplit:Удар клинка; SpeedLines:Линии скорости; SpiralWipe:Спираль из центра; Supergraphic:Ретро-дуги; Swim:Золотая рыбка; Tableau:Бархатный занавес; Umbrella:Зонтик; Venn:Пересечение кругов""",
"Мозаика и стекло": """BlockCover:Накрытие блоками; BoxClose:Коробочки; Bullseyes:Мишени; Captcha:Картинки-клетки; CellDissolve:Живые клетки; ComicPanels:Комикс; CubistSplit:Кубизм; DiscCascade:Каскад дисков; EmptySlot:Пятнашки; EqualizerWipe:Эквалайзер; FacetedGlass:Витражное стекло; ForceField:Силовое поле; GridFlip:Переворот сетки; Honeycomb:Соты; HoneycombFill:Мёд в сотах; HyperbolicMosaic:Гиперболическая мозаика; IrisFold:Складной ирис; Jackhammer:Пазл вразлёт; LayoutGrid:Журнальная сетка; LedWall:Светодиодный экран; MicroBrickCascade:Микроблоки; OutlineCrumble:Осыпание камней; PenroseWipe:Плитки Пенроуза; Physarum:Живая сеть; Prisms:Призмы; Puzzle:Пазл; Reassemble:Разбитое и собранное; ReededGlass:Рифлёное стекло; SequinStroke:Пайетки; SlotReels:Игровые барабаны; Subdivide:Деление плиток; Shred:Нарезка на ленты""",
"Движение и зум": """Bottleneck:Песочные часы; Bounce:Отскок снизу; Centrifuge:Центрифуга; CrossWarp:Перетекание; Crankshaft:Коленвал; DefocusBlur:Расфокус; EchoSlide:Эхо-сдвиг; FalseReflection:Зеркальный поворот; Fisheye:Рыбий глаз; GravityLens:Гравитационная линза; LensPush:Выпуклое стекло; LensWipe:Линза; ParallaxPush:Параллакс; PointCharges:Притяжение; Rebound:Квадраты вразлёт; Ripple:Круги на воде; RotateScaleVanish:Исчезающий поворот; Somersault:Сальто; SourceSink:Перетяжка; Sphere:Мяч; SpinningTop:Юла; Swap:Обмен местами; Swirl:Водоворот; TangentMotionBlur:Крутой вираж; WarpSpeed:Гиперпрыжок; WhipPan:Резкий поворот камеры; Wormhole:Кротовая нора; Slides:Уменьшающийся слайд""",
"Кино и фото": """CrossProcess:Проявка; DarkAdapt:Привыкание глаз; DuotoneFade:Дуотон; Faint:Обморок; FilmDissolve:Плёночное растворение; FilmLeader:Обратный отсчёт; FilmStrip:Киноплёнка; Clapperboard:Хлопушка; PhotoDevelop:Проявление снимка; Photocopy:Ксерокс; Pointillism:Пуантилизм; ProjectorThrow:Проектор; Runway:Подиум; SketchDissolve:Карандашный набросок; SlideProjector:Диапроектор; Snapshot:Моментальное фото; StopMotion:Покадровая анимация; StrobeToss:Стопка снимков; Grisaille:Гризайль; Halftone:Газетный растр; ScreenPrintWipe:Шелкография""",
"Цифровые и ретро": """Anaglyph:Стерео 3D; Ascii:Символы; BadBytes:Битые байты; Blueprint:Чертёж; Buffering:Загрузка; CodeRain:Цифровой дождь; DotMatrix:Матричная печать; EdgeGlow:Светящиеся контуры; GlitchMemories:Сбой памяти; GlitchDisplace:Смещение сигнала; Hologram:Голограмма; HorizontalHold:Срыв развёртки; Minesweeper:Сапёр; Oscilloscope:Осциллограф; StripDatamoshGlitch:Датамош; TvLostSignal:Нет сигнала; TvRoll:Прокрутка кадра; TvStatic:Помехи; VhsTracking:Перемотка кассеты""",
}

def main(src):
    root = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets")
    out = os.path.join(root, "shaders", "gl")
    shutil.rmtree(out, ignore_errors=True)
    os.makedirs(out)
    lines, seen = [], set()
    for cat, body in SELECT.items():
        for item in body.split(";"):
            name, title = item.strip().split(":")
            if name in seen:
                continue
            seen.add(name)
            text = open(os.path.join(src, "transitions", name + ".glsl"), encoding="utf-8").read()
            code = convert(text, CONST.get(name, True))
            open(os.path.join(out, name + ".glsl"), "w").write(code)
            lines.append(f"{cat}|{title}|gl/{name}|0 0 0 0|ffffff ffffff")
    shutil.copy(os.path.join(src, "LICENSE"), os.path.join(out, "LICENSE"))
    open(os.path.join(root, "transitions_gl.txt"), "w").write("\n".join(lines) + "\n")
    titles = [l.split("|")[:2] for l in lines]
    assert len({tuple(t) for t in titles}) == len(lines), "duplicate names"
    print(len(lines), "transitions imported")

# shaders that only compile when the parameters are ordinary variables
CONST = {}

if __name__ == "__main__":
    main(sys.argv[1])
