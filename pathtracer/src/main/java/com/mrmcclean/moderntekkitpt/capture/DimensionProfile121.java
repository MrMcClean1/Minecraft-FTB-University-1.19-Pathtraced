package com.mrmcclean.moderntekkitpt.capture;

import com.mrmcclean.moderntekkitpt.PtSettings121;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import com.mojang.math.Vector4f;

/**
 * Computes dimension-accurate sky, fog, sun/moon direction, wetness, cloud altitude,
 * and negative-Y section windowing (`yOrigin`) for ALL Minecraft 1.21.1 dimensions:
 * Overworld (Y=-64..319), Nether, End, The Aether, The Twilight Forest, and custom modded worlds.
 */
public final class DimensionProfile121 {
    private static Boolean dhLoadedCache = null;

    private DimensionProfile121() {}

    private static boolean isDistantHorizonsLoaded() {
        if (dhLoadedCache == null) {
            try {
                dhLoadedCache = net.minecraftforge.fml.ModList.get() != null
                        && net.minecraftforge.fml.ModList.get().isLoaded("distanthorizons");
            } catch (Throwable ignored) {
                dhLoadedCache = false;
            }
        }
        return dhLoadedCache;
    }

    /**
     * Computes a section-aligned vertical origin `yOrigin` so `worldY - yOrigin` stays inside `[0, 255]`
     * even in 1.21.1 Overworld (`-64..319`, 384 blocks tall) without thrashing on every Y step.
     */
    public static int computeYOrigin(int cameraY, int minBuildY, int maxBuildY) {
        int height = maxBuildY - minBuildY;
        if (height <= 256) {
            return minBuildY;
        }
        int desired = (cameraY - 128) & ~15; // snap to 16-block section boundary
        int maxOrigin = (maxBuildY - 256) & ~15;
        return Math.max(minBuildY, Math.min(maxOrigin, desired));
    }

    /** BetaPT FX_* bitflags consumed by vkpath_body.glsl (`P.ifx.x = uEffects`). */
    public static final int FX_WET = 1, FX_HAZE = 2, FX_SPARKLE = 4, FX_GODRAYS = 8,
            FX_WAVING = 16, FX_WAVES = 32, FX_CINEMATIC = 64, FX_CINEMATIC_SKY = 128;

    /**
     * Populates the 52-float `paramsF` and 16-int `paramsI` uniform blocks consumed by `vkpath.spv` / `vkpath_ser.spv`.
     */
    public static void fillCameraAndWorldParams(
            ClientLevel level,
            Camera camera,
            Matrix4f projMatrix,
            Matrix4f modelViewMatrix,
            float partialTick,
            float fovDeg,
            int yOrigin,
            int rtRadiusBlocks,
            float[] f,
            int[] iv,
            int width,
            int height,
            int frame,
            int lightCount
    ) {
        Vec3 pos = camera.getPosition();
        double camX = pos.x;
        double camY = pos.y - yOrigin;
        double camZ = pos.z;

        Vector3f look = camera.getLookVector();
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        float fx = look.x(), fy = look.y(), fz = look.z();
        float rx = -left.x(), ry = -left.y(), rz = -left.z();
        float ux = up.x(), uy = up.y(), uz = up.z();
        float tanHalfFov = (float) Math.tan(Math.toRadians(Math.max(30f, Math.min(120f, fovDeg)) * 0.5));

        if (projMatrix != null && modelViewMatrix != null) {
            try {
                Matrix4f clipToWorld = projMatrix.copy();
                clipToWorld.multiply(modelViewMatrix);
                if (clipToWorld.invert()) {
                    float[] c0 = unprojectClip(clipToWorld, 0f, 0f, -1f);
                    float[] c1 = unprojectClip(clipToWorld, 0f, 0f, 0.5f);
                    float[] u0 = unprojectClip(clipToWorld, 0f, 1f, -1f);
                    float[] u1 = unprojectClip(clipToWorld, 0f, 1f, 0.5f);
                    float[] r0 = unprojectClip(clipToWorld, 1f, 0f, -1f);
                    float[] r1 = unprojectClip(clipToWorld, 1f, 0f, 0.5f);

                    float[] dFwd = norm3(c1[0] - c0[0], c1[1] - c0[1], c1[2] - c0[2]);
                    float[] dUpRay = norm3(u1[0] - u0[0], u1[1] - u0[1], u1[2] - u0[2]);
                    float[] dRightRay = norm3(r1[0] - r0[0], r1[1] - r0[1], r1[2] - r0[2]);

                    float dotUp = dot3(dUpRay, dFwd);
                    float dotRight = dot3(dRightRay, dFwd);
                    if (dotUp > 0.25f && dotRight > 0.25f) {
                        float uxP = dUpRay[0] - dotUp * dFwd[0];
                        float uyP = dUpRay[1] - dotUp * dFwd[1];
                        float uzP = dUpRay[2] - dotUp * dFwd[2];
                        float upLen = (float) Math.sqrt(uxP * uxP + uyP * uyP + uzP * uzP);
                        float rxP = dRightRay[0] - dotRight * dFwd[0];
                        float ryP = dRightRay[1] - dotRight * dFwd[1];
                        float rzP = dRightRay[2] - dotRight * dFwd[2];
                        float rightLen = (float) Math.sqrt(rxP * rxP + ryP * ryP + rzP * rzP);
                        float extractedTan = upLen / dotUp;
                        if (upLen > 1e-4f && rightLen > 1e-4f && extractedTan > 0.05f && extractedTan < 4.0f) {
                            uxP /= upLen; uyP /= upLen; uzP /= upLen;
                            rxP /= rightLen; ryP /= rightLen; rzP /= rightLen;
                            float[] orthoRight = norm3(
                                    dFwd[1] * uzP - dFwd[2] * uyP,
                                    dFwd[2] * uxP - dFwd[0] * uzP,
                                    dFwd[0] * uyP - dFwd[1] * uxP
                            );
                            if (dot3(orthoRight, new float[]{rxP, ryP, rzP}) < 0f) {
                                orthoRight[0] = -orthoRight[0]; orthoRight[1] = -orthoRight[1]; orthoRight[2] = -orthoRight[2];
                            }
                            fx = dFwd[0]; fy = dFwd[1]; fz = dFwd[2];
                            ux = uxP; uy = uyP; uz = uzP;
                            rx = orthoRight[0]; ry = orthoRight[1]; rz = orthoRight[2];
                            tanHalfFov = extractedTan;

                            float duX = u0[0] - c0[0], duY = u0[1] - c0[1], duZ = u0[2] - c0[2];
                            float nearDist = (float) Math.sqrt(duX * duX + duY * duY + duZ * duZ) / extractedTan;
                            if (Float.isFinite(nearDist) && nearDist > 0.001f && nearDist < 2.0f) {
                                float ox = c0[0] - fx * nearDist;
                                float oy = c0[1] - fy * nearDist;
                                float oz = c0[2] - fz * nearDist;
                                if (ox * ox + oy * oy + oz * oz < 1.0f) {
                                    camX += ox;
                                    camY += oy;
                                    camZ += oz;
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }

        int bx = (int) Math.floor(camX);
        int by = (int) Math.floor(camY);
        int bz = (int) Math.floor(camZ);

        PtSettings121 s = PtSettings121.INSTANCE;
        float traceLimit = s.traceDistance > 0 ? (float) s.traceDistance : (float) rtRadiusBlocks;
        float maxDist = Math.max(64.0f, traceLimit + 48.0f);
        // When Distant Horizons blend is active, push PT distance fog well past the RT-to-DH handoff so closer PT
        // cliffs and oceans never turn milky white in front of crisp unfogged Distant Horizons LOD terrain!
        boolean dhActive = s.dhBlend && isDistantHorizonsLoaded();
        float fogStart = dhActive
                ? Math.max(220.0f, traceLimit * 2.2f)
                : Math.max(56.0f, traceLimit * 0.72f);
        float fogEnd = dhActive
                ? (fogStart + 260.0f)
                : Math.max(fogStart + 40.0f, traceLimit * 1.05f);

        f[0] = (float) (camX - bx);
        f[1] = (float) (camY - by);
        f[2] = (float) (camZ - bz);
        f[3] = tanHalfFov;

        f[4] = fx; f[5] = fy; f[6] = fz; f[7] = maxDist;
        f[8] = rx; f[9] = ry; f[10] = rz; f[11] = fogStart;
        f[12] = ux; f[13] = uy; f[14] = uz; f[15] = fogEnd;

        String dim = level.dimension().location().toString();
        float timeOfDay = level.getTimeOfDay(partialTick); // 0=noon, 0.25=sunset, 0.5=midnight, 0.75=sunrise
        float sunAngle = (float) (timeOfDay * Math.PI * 2.0);
        float sunY = (float) Math.cos(sunAngle);
        float sunX = (float) Math.sin(sunAngle);
        float sunZ = 0.25f;
        float slen = (float) Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ) + 1e-6f;
        sunX /= slen; sunY /= slen; sunZ /= slen;

        float rain = level.getRainLevel(partialTick);
        float daylight = Math.max(0f, Math.min(1f, sunY * 1.6f + 0.35f));
        Vec3 sky = level.getSkyColor(pos, partialTick);
        float sr = (float) sky.x, sg = (float) sky.y, sb = (float) sky.z;
        float fr = sr * 0.85f + 0.12f, fg = sg * 0.85f + 0.12f, fb = sb * 0.85f + 0.14f;
        float realism = s.realism;
        float ambient = 0.08f - 0.045f * realism;
        if (s.darkNights && daylight < 0.25f) {
            ambient *= 0.35f;
        }
        float skyFill = 0.28f + 0.16f * realism;
        float cloudY = 192f - yOrigin;
        float cloudStrength = 1.0f;
        float lavaGlow = 0.85f + 0.40f * realism;

        if ("minecraft:the_nether".equals(dim) || level.dimensionType().hasCeiling()) {
            sr = 0.28f; sg = 0.06f; sb = 0.05f;
            fr = 0.32f; fg = 0.07f; fb = 0.05f;
            daylight = 0.02f;
            ambient = 0.18f;
            skyFill = 0.05f;
            cloudStrength = 0.0f;
            lavaGlow = 1.85f;
            sunX = 0f; sunY = -1f; sunZ = 0f;
        } else if ("minecraft:the_end".equals(dim)) {
            sr = 0.06f; sg = 0.03f; sb = 0.11f;
            fr = 0.08f; fg = 0.04f; fb = 0.14f;
            daylight = 0.10f;
            ambient = 0.24f;
            skyFill = 0.14f;
            cloudStrength = 0.0f;
            sunX = 0.3f; sunY = -0.35f; sunZ = 0.3f;
        } else if (dim.contains("aether")) {
            sr = 0.48f; sg = 0.74f; sb = 1.0f;
            fr = 0.70f; fg = 0.86f; fb = 1.0f;
            daylight = 1.0f;
            ambient = 0.12f;
            skyFill = 0.55f;
            cloudY = 160f - yOrigin;
            sunX = 0.45f; sunY = 0.82f; sunZ = 0.35f;
        } else if (dim.contains("twilight")) {
            sr = 0.12f; sg = 0.28f; sb = 0.34f;
            fr = 0.16f; fg = 0.32f; fb = 0.36f;
            daylight = 0.38f;
            ambient = 0.14f;
            skyFill = 0.40f;
            sunX = 0.75f; sunY = 0.45f; sunZ = 0.48f;
        } else if (dim.contains("orbit") || dim.contains("moon") || dim.contains("mercury") || dim.contains("asteroid") || dim.contains("space")) {
            sr = 0.004f; sg = 0.005f; sb = 0.010f;
            fr = 0.006f; fg = 0.008f; fb = 0.015f;
            daylight = 0.85f;
            ambient = 0.12f;
            skyFill = 0.06f;
            cloudStrength = 0.0f;
        } else if (dim.contains("mars")) {
            sr = 0.56f; sg = 0.27f; sb = 0.15f;
            fr = 0.62f; fg = 0.32f; fb = 0.18f;
            daylight = Math.max(0.25f, daylight * 0.85f);
            ambient = 0.11f;
            skyFill = 0.28f;
            cloudStrength = 0.0f;
        } else if (dim.contains("venus")) {
            sr = 0.72f; sg = 0.52f; sb = 0.20f;
            fr = 0.78f; fg = 0.58f; fb = 0.24f;
            daylight = 0.65f;
            ambient = 0.16f;
            skyFill = 0.42f;
            cloudStrength = 0.45f;
        } else if (dim.contains("rift") || dim.contains("otherside") || dim.contains("compact") || dim.contains("spatial")
                || dim.contains("dungeon") || dim.contains("pocket") || dim.contains("abyss") || !level.dimensionType().hasSkyLight()) {
            cloudStrength = 0.0f;
            daylight = Math.min(daylight, 0.18f);
            ambient = Math.max(ambient, 0.22f);
            skyFill = Math.min(skyFill, 0.18f);
        }

        float moonGlow = daylight < 0.15f ? (s.darkNights ? 0.14f : 0.38f) : 0f;
        float skySat = 0.85f + 0.25f * realism;
        f[16] = sr; f[17] = sg; f[18] = sb; f[19] = daylight;
        f[20] = fr; f[21] = fg; f[22] = fb; f[23] = rain;
        f[24] = 0f; f[25] = 0f; f[26] = 0f; f[27] = 0f;
        f[28] = sunX; f[29] = sunY; f[30] = sunZ; f[31] = ambient;
        f[32] = moonGlow; f[33] = 0.12f; f[34] = skySat; f[35] = skyFill;
        f[36] = 0f; f[37] = 0f; f[38] = s.cloudShadows; f[39] = lavaGlow;
        f[40] = (level.getGameTime() * 0.02f) % 256f; f[41] = cloudY; f[42] = cloudStrength; f[43] = 0f;
        f[44] = (level.getGameTime() % 24000L) / 20.0f; f[45] = 0.25f; f[46] = rain; f[47] = 0f;

        boolean isNether = "minecraft:the_nether".equals(dim) || level.dimensionType().hasCeiling();
        boolean isEnd = "minecraft:the_end".equals(dim);

        // Underground cave detection via real Minecraft sky light: eliminate blue daytime valley mist AND
        // keep unlit caves genuinely dark (making torches, lava, and held lights dramatic!) while keeping
        // the exact outdoor sky, valley mist, and god rays untouched on the surface!
        BlockPos camBp = new BlockPos(pos.x, pos.y, pos.z);
        int camSkyLight = Math.max(
                level.getBrightness(LightLayer.SKY, camBp),
                level.getBrightness(LightLayer.SKY, camBp.above()));
        boolean underground = !isNether && !isEnd && camSkyLight <= 2;
        if (underground) {
            fogStart = Math.max(96.0f, traceLimit * 0.85f);
            fogEnd = Math.max(fogStart + 44.0f, traceLimit * 1.18f);
            f[11] = fogStart;
            f[15] = fogEnd;
            fr = 0.008f;
            fg = 0.010f;
            fb = 0.014f;
            f[20] = fr;
            f[21] = fg;
            f[22] = fb;
            // True dark underground caves when no torches are placed nearby (torchlight & lava pop!)
            ambient = 0.0045f;
            moonGlow = 0f;
            skyFill = camSkyLight == 0 ? 0.02f : 0.08f;
            f[31] = ambient;
            f[32] = moonGlow;
            f[35] = skyFill;
        }

        int effects = 0;
        if (s.fxWet) effects |= FX_WET;
        if (s.fxHaze) effects |= FX_HAZE;
        if (s.fxSparkle) effects |= FX_SPARKLE;
        if (s.fxGodRays) effects |= FX_GODRAYS;
        if (s.fxWaving) effects |= FX_WAVING;
        if (s.fxWaves) effects |= FX_WAVES;
        if (s.fxCinematic) effects |= (FX_CINEMATIC | FX_CINEMATIC_SKY);
        if (isNether || isEnd || underground) {
            effects &= ~(FX_WET | FX_GODRAYS | FX_HAZE | FX_CINEMATIC_SKY);
        }

        iv[0] = width;
        iv[1] = height;
        iv[2] = frame;
        iv[3] = lightCount;
        iv[4] = bx;
        iv[5] = by;
        iv[6] = bz;
        iv[7] = 0;
        iv[8] = frame & 1;
        iv[9] = s.reflections;
        iv[10] = 0;
        iv[11] = Math.max(1, Math.min(3, s.bounces));
        iv[12] = effects;
        iv[13] = 0; // uHandEnt
        iv[14] = s.fastLeaves ? 0 : (BlockAtlas121.GRASS_SIDE_OVERLAY_TILE + 1); // uGrassOverlay (Fancy grass side trim)
        iv[15] = (camera.getFluidInCamera() == FogType.WATER) ? 1 : 0; // uCamInWater
    }

    private static float[] unprojectClip(Matrix4f invClip, float ndcX, float ndcY, float ndcZ) {
        Vector4f v = new Vector4f(ndcX, ndcY, ndcZ, 1f);
        v.transform(invClip);
        float invW = Math.abs(v.w()) > 1e-7f ? (1f / v.w()) : 1f;
        return new float[]{v.x() * invW, v.y() * invW, v.z() * invW};
    }

    private static float[] norm3(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return l > 1e-7f ? new float[]{x / l, y / l, z / l} : new float[]{0f, 0f, 1f};
    }

    private static float dot3(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }
}
