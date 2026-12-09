# HBM Far View – souhrn pro nový chat (stav 8. 12. 2026)

Vlož tento soubor do nového chatu jako první zprávu.

## Projekt
- Mod: **HBM Far View** (mod id `hbm_farview`), addon pro NTM (HBM's Nuclear Tech Mod – Continuum), NeoForge 21.1.228, MC 1.21.1, Java 21, Mixin + MixinExtras.
- Složka: `C:\Users\info\OneDrive\Plocha\HBMNTM mod\HBM-FarView`
- Zdrojáky: `src\main\java\com\hbmfarview\` (client\, cloud\, mixin\, mixin\client\)
- Resources: `src\main\resources\assets\hbm_farview\` (lang, sounds, textures, shaders, patchouli_books)
- Verze: `gradle.properties` → `mod_version=0.3.1` (rozpracovaná, nevydaná)
- Testovací instance: `C:\Users\info\curseforge\minecraft\Instances\HBM Mods test` (mods: hbm-neoforge **1.0.7**, golemcore 1.0.7, gemrender 0.1.22, Distant Horizons 3.3.3, Sodium, Iris, Patchouli).
- NTM jar není v projektu – je v `mods` testovací instance. NTM tile entity dědí z `dev.golem.core`, která není na classpath → na NTM stroje NEodkazovat přímo, číst pole přes reflexi podle názvu třídy (viz `HeatEffects.Heater`). Názvy tříd/polí ověřovat v jaru (javap).
- NTM 1.0.7 zkontrolováno: všechny cíle mixinů a pole, které Far View používá, existují. `TorexRenderer` je v 1.0.6 a 1.0.7 stejný.
- Mod je dělaný pro hru **bez shader packů**.

## Pravidla spolupráce
- Odpovídat česky. Texty v modu anglicky, krátce, věcně, bez hype a emoji, vanilla styl.
- Přidávat jen to, o co uživatel požádá; extra věci napřed nabídnout.
- Čistý kód bez komentáře na každém řádku, vysvětlit, co kód dělá.
- Označit, co nebylo testováno ve hře (ověřuje se jen kontrola syntaxe přes javac).
- Logo, screenshoty a stránku na CurseForge dělá uživatel. Anglické texty (komentáře lidí) uživateli překládat do češtiny.
- Mod se vyvíjí podle postupu v survivalu: uživatel hraje a vylepšuje stroje, ke kterým se dostane. Další velký update po teplu: **ropa (oil)**.
- Build: v IntelliJ zavřít všechny záložky bez uložení → Reload All from Disk → Gradle build → jar z `build\libs` do `mods`, starý smazat. **IntelliJ opakovaně přepisuje soubory starým obsahem z otevřených záložek** → před každou úpravou soubor znovu stáhnout a porovnat s poslední verzí, po zápisu ověřit.
- Nástroj na stažení souborů (stage) zvládne max. 7 složek hloubky.

## Hotovo ve verzi 0.3.0 (vydaná)
- Vlastní kouř z komínů, blast furnace a wood burneru (`DenseSmoke`, `SmokePuff`, `SmokeSystem`), smog mraky (`CloudWeather.SMOG`) s šedým oparem (`WeatherEffects`), uhelný prach a azbest (`BreathEffects`), příkazy `/farview config|test|weather`.

## 0.3.1 – teplo (vše zapsané v projektu, většina netestovaná ve hře)
### `client/HeatEffects.java`
- **Teplo na obrazovce:** vlnky + červenooranžové okraje (shader `heat_haze`). Vlny jsou z plynulého šumu + zakřivené stoupající pruhy (ne rovné čáry), posun v pixelech přepočtený na 1080p, 4 vzorky (lehké rozmazání). Po resize framebufferu se znovu nastaví `GL_LINEAR` (Minecraft ho vrací na NEAREST → schody po rejoinu). **Uživatel potvrdil: čáry zmizely, pruhy fungují.**
- **Záře na vršku heaterů** (shader `heat_glow`, vodorovná plocha přes celý vršek, žhnoucí ocel s pohyblivými skvrnami): Firebox, Heating Oven, Fluid Burner, Heat Exchanger; Electric Heater modrofialově (paleta 1). **Ověřeno ve hře.**
- **Záře na bocích pecí** (měkký režim shaderu, paleta 0.5 – slabá oranžová, plynulý přechod do stran): Furnace, Smoker, Blast Furnace (vanilla), Brick Furnace, Blast Furnace LEGACY (4 strany), Iron Furnace, Steel Furnace, Wood Burner. Plochy jsou v souřadnicích OBJ modelu a otáčí se podle `facing` jako model NTM (Iron/Wood: posun -0.5 a stejné yaw jako blok, Steel: yaw -90). **Netestováno**, hlavně natočení vícebloků.
- **Stroje se zdrojem tepla (Source/Heater):** heatery výše, Combination Furnace (`heat`/`maxHeat`), Steel Furnace (`heat`/`maxHeat`), Wood Burner (`isOn`), Iron Furnace (`wasOn`), vanilla pece a Brick/LEGACY přes stav bloku `lit`.
- **Teplo z bloků** (sken okolí každých 5 ticků, okruh podle dosahu, max 10): láva, oheň, campfire (lit), magma, Magmatic Enargite Bricks (`hbm:brick_jungle_lava`), Blast Furnace LEGACY (`hbm:machine_difurnace_off`, lit), Electric Furnace (`hbm:machine_electric_furnace_off`, lit), vanilla Furnace/Blast Furnace/Smoker (lit), Brick Furnace (`hbm:machine_furnace_brick_off`, lit). Víc bloků se sčítá.
- Config `[heat]`: `heatGlow`, `heatScreenEffects`, `heatGlowStrength`, `heatGlowSize`, `heatReach`, `heatScreenStrength` (+ lang `en_us.json`).
- `/farview test heat [Ns]`.

### Opravy mraků a DH (8. 12., netestováno)
- **Mraky bez DH:** DH nechá v `options.txt` `renderClouds:"false"`; `CloudCompat.overrideOff` teď s `customClouds` vždy bere Vypnuto jako Zapnuto.
- **Opar pod smogem s DH:** `DhFalloutFog.update(fallout, smog)` zhušťuje mlhu DH i pod smogem (tloušťka po krocích 0.1, po odchodu vrací nastavení DH).

## Otevřené úkoly
1. **Záře u pecí:** uživatel chce záři odstranit a nechat jen teplo na obrazovce. Čeká se na odpověď: (a) jen z pecí, nebo (b) všude i z heaterů.
2. Otestovat opravy mraků bez DH a oparu pod smogem s DH.
3. **Houbový mrak u hráče GlebOver (CurseForge):** mrak není vidět, mraky a záblesk fungují. U uživatele funguje. Podezření: `MixinTorexRenderer` nahrazuje render type NTM vlastním (`NoFogRenderTypes.cloudlet()`), což může selhat např. s grafikou **Fabulous** nebo bez GemRender. Navržená oprava (neprovedená): obalit původní render type (`NoFogRenderTypes.wrap`) místo náhrady, napojit na `blastEffects`, přidat `require = 0` (jediný mixin bez něj). Čeká se na odpověď hráče (grafika, GemRender, log).
4. Oheň nad komínem byl bílo-růžově přepálený – zjistit, jestli je to částice NTM nebo naše.
5. Crucible s taveninou (až se k němu uživatel dostane).
6. Na konci: changelog 0.3.1 do knížky + CurseForge.

## Dlouhodobé nápady (nezačaté)
Ropa (další update), satelity rozpadající se na obloze viditelné z dálky, háček `ExplosionCreator.INTERCEPT` z NTM 1.0.7 pro menší výbuchy, Castle Bravo realismus, vlastní voda, stíny, tlaková vlna na obrazovce.
