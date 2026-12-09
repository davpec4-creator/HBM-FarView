package com.hbmfarview;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings that only change what this player sees. Saved in config/hbm_farview-client.toml.
 * Changes from the config screen apply at once, without a restart.
 */
public final class FarViewClientConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue BLAST_EFFECTS;
    private static final ModConfigSpec.BooleanValue MISSILES;
    private static final ModConfigSpec.BooleanValue MISSILE_SMOKE;
    private static final ModConfigSpec.BooleanValue CUSTOM_CLOUDS;

    private static final ModConfigSpec.BooleanValue RAIN_CLOSES_CLOUDS;
    private static final ModConfigSpec.IntValue RAIN_CLOSE_SECONDS;
    private static final ModConfigSpec.IntValue RAIN_OPEN_SECONDS;
    private static final ModConfigSpec.BooleanValue RAIN_GROUPS;
    private static final ModConfigSpec.IntValue RAIN_GROUP_CHANCE;
    private static final ModConfigSpec.BooleanValue LIGHTNING;
    private static final ModConfigSpec.BooleanValue FALLOUT;
    private static final ModConfigSpec.IntValue FALLOUT_CHANCE;
    private static final ModConfigSpec.IntValue FALLOUT_MINUTES;
    private static final ModConfigSpec.IntValue FALLOUT_DISTANCE;
    private static final ModConfigSpec.IntValue FALLOUT_FOG_DISTANCE;
    private static final ModConfigSpec.IntValue FALLOUT_MIN_MINUTES;
    private static final ModConfigSpec.BooleanValue BLAST_PUSHES_CLOUDS;
    private static final ModConfigSpec.IntValue BLAST_CLOUD_RADIUS;
    private static final ModConfigSpec.IntValue FALLOUT_MAX_MINUTES;
    private static final ModConfigSpec.BooleanValue SMOG_CLOUDS;

    private static final ModConfigSpec.BooleanValue BLAST_FLASH;
    private static final ModConfigSpec.EnumValue<FlashMode> FLASH_MODE;
    private static final ModConfigSpec.IntValue FLASH_DISTANCE;
    private static final ModConfigSpec.IntValue CINEMATIC_SECONDS;

    private static final ModConfigSpec.BooleanValue CUSTOM_SMOKE;
    private static final ModConfigSpec.DoubleValue SMOKE_SIZE;
    private static final ModConfigSpec.DoubleValue SMOKE_OPACITY;
    private static final ModConfigSpec.DoubleValue SMOKE_LIFETIME;

    private static final ModConfigSpec.BooleanValue COAL_DUST_EFFECTS;
    private static final ModConfigSpec.BooleanValue ASBESTOS_EFFECTS;
    private static final ModConfigSpec.IntValue ASBESTOS_LINGER;

    private static final ModConfigSpec.BooleanValue HEAT_GLOW;
    private static final ModConfigSpec.BooleanValue HEAT_SCREEN_EFFECTS;
    private static final ModConfigSpec.DoubleValue HEAT_GLOW_STRENGTH;
    private static final ModConfigSpec.DoubleValue HEAT_GLOW_SIZE;
    private static final ModConfigSpec.DoubleValue HEAT_REACH;
    private static final ModConfigSpec.DoubleValue HEAT_SCREEN_STRENGTH;

    /** REALISM: flash, dazzle and afterimage like a real one. CINEMATIC: white flash, orange glare, then darkness where only the explosion glows. */
    public enum FlashMode {
        REALISM,
        CINEMATIC
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        BLAST_EFFECTS = builder
                .comment("Show the mushroom cloud and the large blast effects from far away, beyond the render distance.")
                .define("blastEffects", true);
        MISSILES = builder
                .comment("Show NTM missiles in flight from far away, beyond the render distance.")
                .define("missiles", true);
        MISSILE_SMOKE = builder
                .comment("Draw the missile smoke from far away. Beyond 350 blocks it is thinner and the puffs are larger.")
                .define("missileSmoke", true);
        CUSTOM_CLOUDS = builder
                .comment("Replace the vanilla clouds with the Far View clouds. They show even when the vanilla Clouds setting is Off (Distant Horizons switches it off). Turn off to get the original clouds back.")
                .define("customClouds", true);

        builder.comment("Weather of the Far View clouds. Only visual and only for this player; the world does not change.")
                .push("weather");
        RAIN_CLOSES_CLOUDS = builder
                .comment("Rain and thunderstorms slowly close the clouds into one layer. They break apart again after the rain.")
                .define("rainClosesClouds", true);
        RAIN_CLOSE_SECONDS = builder
                .comment("How many seconds the clouds take to close when the rain starts; they grow in small steps. 0 closes them at once.")
                .defineInRange("rainCloseSeconds", 6, 0, 600);
        RAIN_OPEN_SECONDS = builder
                .comment("How many seconds the clouds take to break apart after the rain. 0 opens them at once.")
                .defineInRange("rainOpenSeconds", 180, 0, 1800);
        RAIN_GROUPS = builder
                .comment("Large groups of darker clouds appear now and then, with rain below them.")
                .define("rainGroups", true);
        RAIN_GROUP_CHANCE = builder
                .comment("Chance in percent that a rain group appears in an area of about 1000 x 1000 blocks during one day.")
                .defineInRange("rainGroupChance", 15, 0, 100);
        LIGHTNING = builder
                .comment("Rain groups flash with lightning now and then.")
                .define("lightning", true);
        FALLOUT = builder
                .comment("After a nuclear explosion, groups of black clouds appear downwind of it. Dust falls under them.")
                .define("fallout", true);
        FALLOUT_CHANCE = builder
                .comment("Chance in percent that a nuclear explosion brings fallout.")
                .defineInRange("falloutChance", 100, 0, 100);
        FALLOUT_MINUTES = builder
                .comment("For how many minutes after the explosion new fallout groups appear.")
                .defineInRange("falloutMinutes", 10, 1, 60);
        FALLOUT_DISTANCE = builder
                .comment("Largest distance in blocks from the explosion at which a fallout group appears.")
                .defineInRange("falloutDistance", 2000, 300, 8000);
        FALLOUT_FOG_DISTANCE = builder
                .comment("How far you can see under a fallout cloud, in blocks.")
                .defineInRange("falloutFogDistance", 3, 2, 256);
        FALLOUT_MIN_MINUTES = builder
                .comment("Shortest time in minutes one fallout group stays.")
                .defineInRange("falloutMinMinutes", 15, 1, 120);
        FALLOUT_MAX_MINUTES = builder
                .comment("Longest time in minutes one fallout group stays.")
                .defineInRange("falloutMaxMinutes", 30, 1, 120);
        BLAST_PUSHES_CLOUDS = builder
                .comment("The pressure wave of a nuclear explosion pushes the clouds away and leaves a clear ring around the mushroom cloud.")
                .define("blastPushesClouds", true);
        BLAST_CLOUD_RADIUS = builder
                .comment("Radius in blocks of the clear ring the pressure wave leaves in the clouds.")
                .defineInRange("blastCloudRadius", 300, 50, 2000);
        SMOG_CLOUDS = builder
                .comment("Where NTM chimneys, the blast furnace or wood burners keep smoking, grey smog clouds form above them and drift away with the wind. Under them a light grey haze closes in.")
                .define("smogClouds", true);
        builder.pop();

        builder.comment("Effects of a nuclear explosion on the screen. Only visual and only for this player.")
                .push("explosion");
        BLAST_FLASH = builder
                .comment("Far View draws the flash of a nuclear explosion instead of NTM. Turn off to get the original NTM flash back.")
                .define("blastFlash", true);
        FLASH_MODE = builder
                .comment("REALISM: like a real nuclear flash: a short flash and a longer second one, the view stays bleached for a few seconds and an afterimage stays if you looked at it; longer at night. CINEMATIC: a short white flash and an orange glare, then the world goes dark for a few seconds and only the explosion glows.")
                .defineEnum("flashMode", FlashMode.REALISM);
        FLASH_DISTANCE = builder
                .comment("Distance in blocks at which the flash fades out completely. It is full up to 40 % (REALISM) or half (CINEMATIC) of this distance.")
                .defineInRange("flashDistance", 3000, 200, 10000);
        CINEMATIC_SECONDS = builder
                .comment("How many seconds the world stays dark in the CINEMATIC mode.")
                .defineInRange("cinematicSeconds", 8, 2, 30);
        builder.pop();

        builder.comment("Smoke of NTM chimneys, the blast furnace and the wood burner. Only visual.")
                .push("smoke");
        CUSTOM_SMOKE = builder
                .comment("Far View draws the smoke of NTM chimneys, the blast furnace and the wood burner: thick rolling puffs that rise, spread and drift with the wind. Turn off to get the NTM smoke back.")
                .define("customSmoke", true);
        SMOKE_SIZE = builder
                .comment("Size of the smoke puffs.")
                .defineInRange("smokeSize", 1.0, 0.5, 3.0);
        SMOKE_OPACITY = builder
                .comment("How solid the smoke is. With 1.0 nothing can be seen through the middle of the plume.")
                .defineInRange("smokeOpacity", 0.8, 0.2, 1.0);
        SMOKE_LIFETIME = builder
                .comment("How long the smoke stays in the air. 1.0 is as long as in NTM.")
                .defineInRange("smokeLifetime", 1.0, 0.5, 3.0);
        builder.pop();

        builder.comment("What breathing NTM coal dust or asbestos looks and sounds like. Only visual and only for this player.")
                .push("breathing");
        COAL_DUST_EFFECTS = builder
                .comment("In coal dust: grey dust in the air, dark specks on the screen, a grey fog that lasts 2 seconds after leaving the dust, and a cough when NTM says the dust is being breathed. A mask stops the cough.")
                .define("coalDustEffects", true);
        ASBESTOS_EFFECTS = builder
                .comment("With asbestos: fast heavy breathing, the view darkens at the edges with every breath and faint white fibres float around.")
                .define("asbestosEffects", true);
        ASBESTOS_LINGER = builder
                .comment("How many seconds the asbestos breathing takes to calm down after the last contact.")
                .defineInRange("asbestosLinger", 5, 1, 30);
        builder.pop();

        builder.comment("Heat of the NTM heaters and hot NTM machines, of lit furnaces, smokers and blast furnaces, and of lava, fire, campfires and magma blocks. Only visual.")
                .push("heat");
        HEAT_GLOW = builder
                .comment("Hot heaters glow red to orange. The more heat they hold, the stronger the glow.")
                .define("heatGlow", true);
        HEAT_GLOW_STRENGTH = builder
                .comment("How bright the glow of a hot heater is.")
                .defineInRange("heatGlowStrength", 1.0, 0.1, 2.0);
        HEAT_GLOW_SIZE = builder
                .comment("How far the glow spreads from the middle of the heater's top. 1.0 reaches the edges.")
                .defineInRange("heatGlowSize", 1.0, 0.2, 1.0);
        HEAT_SCREEN_EFFECTS = builder
                .comment("Near a hot heater or on top of it the air shimmers on the screen and the edges of the view turn red to orange.")
                .define("heatScreenEffects", true);
        HEAT_REACH = builder
                .comment("How far the heat is felt. 1.0 is up to 6 blocks from a fully hot heater and 5 blocks from lava.")
                .defineInRange("heatReach", 1.0, 0.25, 4.0);
        HEAT_SCREEN_STRENGTH = builder
                .comment("How strong the shimmer and the red edges of the view are.")
                .defineInRange("heatScreenStrength", 1.0, 0.1, 2.0);
        builder.pop();
        SPEC = builder.build();
    }

    private FarViewClientConfig() {
    }

    public static boolean blastEffects() {
        return get(BLAST_EFFECTS);
    }

    public static boolean missiles() {
        return get(MISSILES);
    }

    public static boolean missileSmoke() {
        return get(MISSILE_SMOKE);
    }

    public static boolean customClouds() {
        return get(CUSTOM_CLOUDS);
    }

    public static boolean rainClosesClouds() {
        return get(RAIN_CLOSES_CLOUDS);
    }

    public static int rainCloseSeconds() {
        return get(RAIN_CLOSE_SECONDS);
    }

    public static int rainOpenSeconds() {
        return get(RAIN_OPEN_SECONDS);
    }

    public static boolean rainGroups() {
        return get(RAIN_GROUPS);
    }

    public static int rainGroupChance() {
        return get(RAIN_GROUP_CHANCE);
    }

    public static boolean lightning() {
        return get(LIGHTNING);
    }

    public static boolean fallout() {
        return get(FALLOUT);
    }

    public static int falloutChance() {
        return get(FALLOUT_CHANCE);
    }

    public static int falloutMinutes() {
        return get(FALLOUT_MINUTES);
    }

    public static int falloutDistance() {
        return get(FALLOUT_DISTANCE);
    }

    public static int falloutFogDistance() {
        return get(FALLOUT_FOG_DISTANCE);
    }

    public static int falloutMinMinutes() {
        return Math.min(get(FALLOUT_MIN_MINUTES), get(FALLOUT_MAX_MINUTES));
    }

    public static int falloutMaxMinutes() {
        return Math.max(get(FALLOUT_MIN_MINUTES), get(FALLOUT_MAX_MINUTES));
    }

    public static boolean blastPushesClouds() {
        return get(BLAST_PUSHES_CLOUDS);
    }

    public static int blastCloudRadius() {
        return get(BLAST_CLOUD_RADIUS);
    }

    public static boolean smogClouds() {
        return get(SMOG_CLOUDS);
    }

    public static boolean blastFlash() {
        return get(BLAST_FLASH);
    }

    public static FlashMode flashMode() {
        return SPEC.isLoaded() ? FLASH_MODE.get() : FLASH_MODE.getDefault();
    }

    public static int flashDistance() {
        return get(FLASH_DISTANCE);
    }

    public static int cinematicSeconds() {
        return get(CINEMATIC_SECONDS);
    }

    public static boolean customSmoke() {
        return get(CUSTOM_SMOKE);
    }

    public static float smokeSize() {
        return get(SMOKE_SIZE);
    }

    public static float smokeOpacity() {
        return get(SMOKE_OPACITY);
    }

    public static float smokeLifetime() {
        return get(SMOKE_LIFETIME);
    }

    public static boolean coalDustEffects() {
        return get(COAL_DUST_EFFECTS);
    }

    public static boolean asbestosEffects() {
        return get(ASBESTOS_EFFECTS);
    }

    public static int asbestosLinger() {
        return get(ASBESTOS_LINGER);
    }

    public static boolean heatGlow() {
        return get(HEAT_GLOW);
    }

    public static boolean heatScreenEffects() {
        return get(HEAT_SCREEN_EFFECTS);
    }

    public static float heatGlowStrength() {
        return get(HEAT_GLOW_STRENGTH);
    }

    public static float heatGlowSize() {
        return get(HEAT_GLOW_SIZE);
    }

    public static float heatReach() {
        return get(HEAT_REACH);
    }

    public static float heatScreenStrength() {
        return get(HEAT_SCREEN_STRENGTH);
    }

    private static boolean get(ModConfigSpec.BooleanValue value) {
        return !SPEC.isLoaded() || value.get();
    }

    private static float get(ModConfigSpec.DoubleValue value) {
        return (float) (double) (SPEC.isLoaded() ? value.get() : value.getDefault());
    }

    private static int get(ModConfigSpec.IntValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
