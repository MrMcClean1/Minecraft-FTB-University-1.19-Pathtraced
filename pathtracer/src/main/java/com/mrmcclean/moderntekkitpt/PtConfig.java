package com.mrmcclean.moderntekkitpt;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client configuration for Modern Tekkit Path Tracer (Path B Vulkan RT + Path A Iris guard). */
public final class PtConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.BooleanValue AUTO_YIELD_TO_IRIS;
    public static final ForgeConfigSpec.IntValue MAX_BOUNCES;
    public static final ForgeConfigSpec.IntValue SECTIONS_PER_FRAME_BUDGET;
    public static final ForgeConfigSpec.ConfigValue<String> FSR3_QUALITY;
    public static final ForgeConfigSpec.BooleanValue USE_NVIDIA_SER;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("vulkan_rt");
        ENABLED = b.comment("Enable Path B Vulkan Hardware-RT + FSR3 path tracer (toggle in-game with F6).")
                .define("enabled", true);
        AUTO_YIELD_TO_IRIS = b.comment("Automatically yield to Iris Shaders (Path A) if Iris is loaded and GPU lacks hardware RT.")
                .define("autoYieldToIris", true);
        MAX_BOUNCES = b.comment("Path tracing bounce count (1-6).")
                .defineInRange("maxBounces", 3, 1, 6);
        SECTIONS_PER_FRAME_BUDGET = b.comment("Maximum dirty 16x16x16 chunk sections packed via Rust FFM per frame.")
                .defineInRange("sectionsPerFrameBudget", 8, 1, 64);
        FSR3_QUALITY = b.comment("FSR3 upscaling mode: native, quality, balanced, performance.")
                .define("fsr3Quality", "quality");
        USE_NVIDIA_SER = b.comment("Use NVIDIA Shader Execution Reordering (vkpath_ser.spv) when supported.")
                .define("useNvidiaSer", true);
        b.pop();

        SPEC = b.build();
    }

    private PtConfig() {}
}
