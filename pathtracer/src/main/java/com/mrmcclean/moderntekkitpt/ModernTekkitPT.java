package com.mrmcclean.moderntekkitpt;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrmcclean.moderntekkitpt.gui.PathTracerOptionsScreen121;
import com.mrmcclean.moderntekkitpt.gui.UiLayout121;
import com.mrmcclean.moderntekkitpt.vk.VulkanHardwareTracer;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.VideoSettingsScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;

/**
 * Modern Path Tracer (Minecraft 1.19.2 Forge client mod).
 * Path B Vulkan Hardware Ray Tracing + NVIDIA SER + ReSTIR GI + SVGF + F5 Shoulder Camera.
 */
@Mod(ModernTekkitPT.MOD_ID)
public final class ModernTekkitPT {
    public static final String MOD_ID = "moderntekkitpt";
    public static final Logger LOG = LoggerFactory.getLogger("ModernTekkitPT");

    public static final KeyMapping KEY_TOGGLE_PT = new KeyMapping(
            "key.moderntekkitpt.toggle",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F6,
            "key.categories.moderntekkitpt"
    );

    public static final KeyMapping KEY_F5_CAMERA_STYLE = new KeyMapping(
            "key.moderntekkitpt.f5_camera_style",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F8,
            "key.categories.moderntekkitpt"
    );

    private final VulkanHardwareTracer tracer = new VulkanHardwareTracer();
    private String autotestOut = "";
    private boolean autotestVisible = false;
    private DeepAuditRunner121 deepAudit = null;
    private boolean autotestStartedWorld = false;
    private boolean autotestWindowConfigured = false;
    private boolean autotestFinished = false;
    private long autotestStageSinceMs = 0L;
    private int autotestStage = 0;

    public ModernTekkitPT() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> this::initClient);
    }

    private void initClient() {
        org.lwjgl.system.Configuration.STACK_SIZE.set(512);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, PtConfig.SPEC);
        java.nio.file.Path gameDir = FMLPaths.GAMEDIR.get();
        String rawTrigger = resolveAutotestOut(gameDir);
        if (rawTrigger.startsWith("DEEP_AUDIT|")) {
            this.autotestVisible = true;
            this.autotestOut = rawTrigger.substring("DEEP_AUDIT|".length()).trim();
            this.deepAudit = new DeepAuditRunner121(this.tracer, this.autotestOut);
        } else if (rawTrigger.startsWith("VISIBLE|")) {
            this.autotestVisible = true;
            this.autotestOut = rawTrigger.substring("VISIBLE|".length()).trim();
        } else {
            this.autotestVisible = false;
            this.autotestOut = rawTrigger;
        }

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::onClientSetup);
        modBus.addListener(this::onRegisterKeys);
        modBus.addListener(this::onRegisterReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(this::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(this::onRenderTick);
        MinecraftForge.EVENT_BUS.addListener(this::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(this::onLevelUnload);
        MinecraftForge.EVENT_BUS.addListener(this::onScreenInit);
    }

    private void onScreenInit(ScreenEvent.Init.Post event) {
        var scr = event.getScreen();
        String cls = scr.getClass().getSimpleName();
        boolean isPauseOrOpt = (scr instanceof PauseScreen) || (scr instanceof OptionsScreen);
        boolean isVideo = (scr instanceof VideoSettingsScreen)
                || cls.contains("SodiumOptions")
                || cls.contains("EmbeddiumVideoOptions")
                || cls.contains("RubidiumVideoOptions");
        if (isPauseOrOpt || isVideo) {
            int[] rect = UiLayout121.placeTopRight(event, 104, 20);
            event.addListener(new Button(rect[0], rect[1], rect[2], rect[3], Component.literal("Path Tracer..."),
                    b -> Minecraft.getInstance().setScreen(new PathTracerOptionsScreen121(scr, tracer))));
        }
    }

    private static String resolveAutotestOut(java.nio.file.Path gameDir) {
        String prop = System.getProperty("moderntekkitpt.autotest", "");
        if (!prop.isEmpty()) return stripBom(prop);
        try {
            java.nio.file.Path trigger = gameDir.resolve("moderntekkitpt_autotest.txt");
            if (java.nio.file.Files.isRegularFile(trigger)) {
                String out = stripBom(java.nio.file.Files.readString(trigger));
                java.nio.file.Files.deleteIfExists(trigger);
                return out;
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static String stripBom(String s) {
        if (s == null) return "";
        String t = s.trim();
        while (!t.isEmpty() && t.charAt(0) == '\uFEFF') t = t.substring(1).trim();
        return t;
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        tracer.init();
        LOG.info("ModernTekkitPT (1.19.2) ready: {}", tracer.summary());
    }

    private void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY_TOGGLE_PT);
        event.register(KEY_F5_CAMERA_STYLE);
    }

    private void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) rm -> tracer.onResourceReload());
    }

    private void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (KEY_TOGGLE_PT.consumeClick()) {
            tracer.toggle();
            LOG.info("[ModernTekkitPT] Toggle -> {}", tracer.summary());
            if (mc.player != null) {
                String msg = tracer.isPathBActive() ? "[Path Tracer] ON (Vulkan RT)" : "[Path Tracer] OFF (Vanilla)";
                mc.player.displayClientMessage(Component.literal(msg), true);
            }
        }
        while (KEY_F5_CAMERA_STYLE.consumeClick()) {
            PtSettings121 s = PtSettings121.INSTANCE;
            s.thirdPersonStyle = (s.thirdPersonStyle + 1) % 3;
            s.save();
            if (mc.player != null) {
                String label = s.thirdPersonStyle == PtSettings121.F5_SHOULDER_RIGHT ? "Shoulder Right (Alpha 1.0.16)"
                        : (s.thirdPersonStyle == PtSettings121.F5_SHOULDER_LEFT ? "Shoulder Left" : "Behind-the-Back");
                mc.player.displayClientMessage(Component.literal("[F5 Camera] " + label), true);
            }
        }
        if (!autotestOut.isEmpty() && !autotestWindowConfigured && mc.getWindow() != null) {
            autotestWindowConfigured = true;
            try {
                mc.options.pauseOnLostFocus = false;
                long win = mc.getWindow().getWindow();
                GLFW.glfwSetWindowSize(win, 1280, 720);
                if (deepAudit != null) {
                    GLFW.glfwSetWindowAttrib(win, GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
                    GLFW.glfwShowWindow(win);
                    LOG.info("[ModernTekkitPT-DeepAudit] Running BACKGROUND visible 1280x720 audit -> {}", autotestOut);
                } else if (autotestVisible) {
                    GLFW.glfwShowWindow(win);
                    GLFW.glfwRestoreWindow(win);
                    GLFW.glfwFocusWindow(win);
                    LOG.info("[ModernTekkitPT-Autotest] Running FOREFRONT visible 1280x720 test -> {}", autotestOut);
                } else {
                    GLFW.glfwHideWindow(win);
                    LOG.info("[ModernTekkitPT-Autotest] Running HEADLESS hidden 1280x720 test -> {}", autotestOut);
                }
            } catch (Throwable ignored) {}
        }
        if (!autotestOut.isEmpty() && mc.level != null && mc.screen instanceof PauseScreen) {
            mc.setScreen(null);
        }
        if (!autotestOut.isEmpty() && !autotestStartedWorld && mc.level == null && mc.screen != null
                && (mc.screen instanceof TitleScreen
                || mc.screen.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT).contains("title"))) {
            autotestStartedWorld = true;
            String worldName = "pt_autotest_" + (System.currentTimeMillis() % 100000);
            LOG.info("[ModernTekkitPT-Autotest] Launching real 1.19.2 world '{}'...", worldName);
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DOFIRETICK).set(false, null);
            LevelSettings ls = new LevelSettings(worldName, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, DataPackConfig.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(worldName, ls, net.minecraft.core.RegistryAccess.BUILTIN.get(),
                    WorldPresets.createNormalWorldFromPreset(net.minecraft.core.RegistryAccess.BUILTIN.get()));
        }
    }

    private void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        RenderLevelStageEvent.Stage targetStage = (mc != null && mc.options != null
                && mc.options.graphicsMode().get() == GraphicsStatus.FABULOUS)
                ? RenderLevelStageEvent.Stage.AFTER_WEATHER
                : RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS;
        if (event.getStage() == targetStage) {
            float pt = event.getPartialTick();
            tracer.onFrameEnd(event.getCamera(), event.getProjectionMatrix(), event.getPoseStack().last().pose(), pt);
            if (tracer.isPathBActive()) {
                renderModdedOverlaysAfterPt(mc, event.getCamera(), event.getPoseStack(), pt);
                renderTargetedBlockOutline(mc, event);
            }
        }
    }

    private static void renderModdedOverlaysAfterPt(Minecraft mc, net.minecraft.client.Camera cam, PoseStack ps, float partialTick) {
        if (mc == null || mc.level == null || cam == null) return;
        Vec3 camPos = cam.getPosition();
        int ccx = Mth.floor(camPos.x) >> 4;
        int ccz = Mth.floor(camPos.z) >> 4;
        var dispatcher = mc.getBlockEntityRenderDispatcher();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean prevPolyOffset = GL11C.glIsEnabled(GL11C.GL_POLYGON_OFFSET_FILL);
        GL11C.glEnable(GL11C.GL_DEPTH_TEST);
        GL11C.glDepthFunc(GL11C.GL_LEQUAL);
        GL11C.glEnable(GL11C.GL_POLYGON_OFFSET_FILL);
        GL11C.glPolygonOffset(-1.0f, -2.0f);
        try {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    var chunk = mc.level.getChunk(ccx + dx, ccz + dz, net.minecraft.world.level.chunk.ChunkStatus.FULL, false);
                    if (!(chunk instanceof net.minecraft.world.level.chunk.LevelChunk lc)) continue;
                    for (var be : lc.getBlockEntities().values()) {
                        if (be == null || be.isRemoved()) continue;
                        if (be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
                                || be instanceof net.minecraft.world.level.block.entity.EnderChestBlockEntity
                                || be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity
                                || be instanceof net.minecraft.world.level.block.entity.CampfireBlockEntity) continue;
                        if (dispatcher.getRenderer(be) == null) continue;
                        BlockPos bp = be.getBlockPos();
                        double ddx = (bp.getX() + 0.5) - camPos.x;
                        double ddy = (bp.getY() + 0.5) - camPos.y;
                        double ddz = (bp.getZ() + 0.5) - camPos.z;
                        if (ddx * ddx + ddy * ddy + ddz * ddz > 64.0 * 64.0) continue;
                        ps.pushPose();
                        ps.translate(bp.getX() - camPos.x, bp.getY() - camPos.y, bp.getZ() - camPos.z);
                        try {
                            dispatcher.render(be, partialTick, ps, buffers);
                        } catch (Throwable ignored) {}
                        ps.popPose();
                    }
                }
            }
            buffers.endBatch();
        } finally {
            GL11C.glPolygonOffset(0.0f, 0.0f);
            if (!prevPolyOffset) GL11C.glDisable(GL11C.GL_POLYGON_OFFSET_FILL);
        }
    }

    private static void renderTargetedBlockOutline(Minecraft mc, RenderLevelStageEvent event) {
        if (mc == null || mc.level == null || mc.cameraEntity == null || mc.options.hideGui) return;
        if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) return;
        BlockPos bp = bhr.getBlockPos();
        BlockState st = mc.level.getBlockState(bp);
        if (st.isAir() || !mc.level.getWorldBorder().isWithinBounds(bp)) return;
        VoxelShape shape = st.getShape(mc.level, bp, CollisionContext.of(mc.cameraEntity));
        if (shape.isEmpty()) return;

        Vec3 camPos = event.getCamera().getPosition();
        double ox = bp.getX() - camPos.x;
        double oy = bp.getY() - camPos.y;
        double oz = bp.getZ() - camPos.z;
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lines());
        PoseStack.Pose pose = ps.last();
        shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
            float dx = (float) (x1 - x0), dy = (float) (y1 - y0), dz = (float) (z1 - z0);
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-6f) return;
            dx /= len; dy /= len; dz /= len;
            vc.vertex(pose.pose(), (float) (x0 + ox), (float) (y0 + oy), (float) (z0 + oz))
                    .color(0.0f, 0.0f, 0.0f, 0.45f).normal(pose.normal(), dx, dy, dz).endVertex();
            vc.vertex(pose.pose(), (float) (x1 + ox), (float) (y1 + oy), (float) (z1 + oz))
                    .color(0.0f, 0.0f, 0.0f, 0.45f).normal(pose.normal(), dx, dy, dz).endVertex();
        });
        buffers.endBatch(RenderType.lines());
    }

    private void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            if (deepAudit != null) {
                if (!deepAudit.isFinished()) deepAudit.step(Minecraft.getInstance());
                return;
            }
            if (!autotestOut.isEmpty() && !autotestFinished) {
                stepSimplePlayerViewTest();
            }
        }
    }

    private void stepSimplePlayerViewTest() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.screen != null && autotestStage != 3) return;
        if (mc.getOverlay() != null) return;
        if (autotestStage == 0 && mc.level.getChunkSource().getLoadedChunksCount() < 25) return;

        File dir = new File(autotestOut);
        dir.mkdirs();
        long now = System.currentTimeMillis();

        if (autotestStage == 0) {
            autotestStage = 1;
            autotestStageSinceMs = now;
            mc.options.pauseOnLostFocus = false;
            tracer.setEnabled(false);
            var srv = mc.getSingleplayerServer();
            if (srv != null) {
                srv.execute(() -> {
                    ServerLevel sl = srv.overworld();
                    sl.setDayTime(2500L);
                    sl.setWeatherParameters(24000, 0, false, false);
                });
            }
            return;
        }
        if (autotestStage == 1 && now - autotestStageSinceMs >= 4500L) {
            captureGlFramebuffer(mc, new File(dir, "01_vanilla.png"));
            tracer.setEnabled(true);
            autotestStage = 2;
            autotestStageSinceMs = now;
            return;
        }
        if (autotestStage == 2 && now - autotestStageSinceMs >= 6500L) {
            captureGlFramebuffer(mc, new File(dir, "02_pathtraced.png"));
            mc.setScreen(new PathTracerOptionsScreen121(null, tracer));
            autotestStage = 3;
            autotestStageSinceMs = now;
            return;
        }
        if (autotestStage == 3 && now - autotestStageSinceMs >= 1500L) {
            captureGlFramebuffer(mc, new File(dir, "03_pt_options.png"));
            autotestFinished = true;
            try {
                java.nio.file.Files.writeString(new File(dir, "report.txt").toPath(),
                        "PACK_1192_PT_OK\n" + tracer.summary() + "\n");
            } catch (Throwable ignored) {}
            LOG.info("[ModernTekkitPT-Autotest] DONE -> {} ({})", dir.getAbsolutePath(), tracer.summary());
            mc.stop();
        }
    }

    private static void captureGlFramebuffer(Minecraft mc, File outFile) {
        try {
            int w = mc.getWindow().getWidth();
            int h = mc.getWindow().getHeight();
            if (w <= 0 || h <= 0) return;
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
            GL11C.glReadBuffer(GL11C.GL_FRONT);
            GL11C.glReadPixels(0, 0, w, h, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buf);
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                int srcRow = (h - 1 - y) * w * 4;
                for (int x = 0; x < w; x++) {
                    int idx = srcRow + x * 4;
                    int r = buf.get(idx) & 0xFF;
                    int g = buf.get(idx + 1) & 0xFF;
                    int b = buf.get(idx + 2) & 0xFF;
                    img.setRGB(x, y, (r << 16) | (g << 8) | b);
                }
            }
            ImageIO.write(img, "png", outFile);
            LOG.info("[ModernTekkitPT-Autotest] Saved {} ({}x{})", outFile.getName(), w, h);
        } catch (Throwable t) {
            LOG.error("[ModernTekkitPT-Autotest] Failed capturing {}: {}", outFile, t.toString());
        }
    }

    private void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            tracer.onWorldUnload();
        }
    }
}
