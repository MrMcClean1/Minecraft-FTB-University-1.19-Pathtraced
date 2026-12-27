package com.mrmcclean.moderntekkitpt;

import com.mrmcclean.moderntekkitpt.capture.BlockAtlas121;
import com.mrmcclean.moderntekkitpt.capture.EntityAndItemCapture121;
import com.mrmcclean.moderntekkitpt.vk.VulkanHardwareTracer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.lwjgl.opengl.GL11C;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Automated Deep Audit & Live Player-View Modded Showcase runner for 1.19.2 Forge packs.
 */
public final class DeepAuditRunner121 {
    private final VulkanHardwareTracer tracer;
    private final File outDir;
    private int stage = 0;
    private long stageSinceMs = 0L;
    private boolean finished = false;
    private final List<ResourceKey<Level>> dimsToVisit = new ArrayList<>();
    private int dimIndex = 0;
    private final StringBuilder auditText = new StringBuilder();
    private final List<String> capturedShots = new ArrayList<>();

    public DeepAuditRunner121(VulkanHardwareTracer tracer, String outDirPath) {
        this.tracer = tracer;
        this.outDir = new File(outDirPath);
    }

    public boolean isFinished() { return finished; }

    public void step(Minecraft mc) {
        if (finished || mc == null || mc.level == null || mc.player == null) return;
        if (mc.screen != null) { mc.setScreen(null); return; }
        if (mc.getOverlay() != null) return;
        if (stage == 0 && mc.level.getChunkSource().getLoadedChunksCount() < 25) return;

        outDir.mkdirs();
        long now = System.currentTimeMillis();
        long elapsed = now - stageSinceMs;

        if (stage == 0) {
            stage = 1;
            stageSinceMs = now;
            mc.options.pauseOnLostFocus = false;
            mc.options.hideGui = false;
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

        if (stage == 1 && elapsed >= 4500L) {
            captureShot(mc, "01_spawn_vanilla.png");
            tracer.setEnabled(true);
            stage = 2;
            stageSinceMs = now;
            return;
        }

        if (stage == 2 && elapsed >= 5500L) {
            captureShot(mc, "02_spawn_pt.png");
            runFullRegistryAudits(mc);
            tracer.setEnabled(false);
            buildModdedShowcase(mc);
            stage = 3;
            stageSinceMs = System.currentTimeMillis();
            return;
        }

        if (stage == 3 && elapsed >= 4500L) {
            lockLook(mc, 0f, 16f);
            captureShot(mc, "03_modded_showcase_vanilla.png");
            tracer.setEnabled(true);
            stage = 4;
            stageSinceMs = now;
            return;
        }

        if (stage == 4 && elapsed >= 5000L) {
            lockLook(mc, 0f, 16f);
            captureShot(mc, "04_modded_showcase_pt.png");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            PtSettings121.INSTANCE.thirdPersonStyle = PtSettings121.F5_SHOULDER_RIGHT;
            setHeldItems(mc, new ItemStack(Items.TORCH, 1), new ItemStack(Items.DIAMOND_SWORD, 1));
            tracer.invalidateHistory();
            stage = 5;
            stageSinceMs = now;
            return;
        }

        if (stage == 5 && elapsed >= 3000L) {
            lockLook(mc, 0f, 14f);
            captureShot(mc, "05_f5_player_pt.png");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            setWorldTime(mc, 18000L);
            tracer.invalidateHistory();
            stage = 6;
            stageSinceMs = now;
            return;
        }

        if (stage == 6 && elapsed >= 3500L) {
            lockLook(mc, 0f, 14f);
            captureShot(mc, "06_night_pt.png");
            setHeldItems(mc, ItemStack.EMPTY, ItemStack.EMPTY);
            dimIndex = 0;
            if (!dimsToVisit.isEmpty()) {
                teleportToDimSafe(mc, dimsToVisit.get(dimIndex));
                stage = 7;
                stageSinceMs = System.currentTimeMillis();
            } else {
                finishAudit(mc);
            }
            return;
        }

        if (stage == 7 && elapsed >= 5500L && (tracer.uploadedChunkCount() >= 12 || elapsed >= 14000L)) {
            ResourceKey<Level> curKey = dimsToVisit.get(dimIndex);
            String safe = curKey.location().toString().replace(':', '_').replace('/', '_');
            lockLook(mc, 0f, 12f);
            captureShot(mc, String.format(Locale.ROOT, "07_dim_%02d_%s_pt.png", dimIndex + 1, safe));
            dimIndex++;
            if (dimIndex < dimsToVisit.size()) {
                teleportToDimSafe(mc, dimsToVisit.get(dimIndex));
                stageSinceMs = System.currentTimeMillis();
            } else {
                finishAudit(mc);
            }
        }
    }

    private void runFullRegistryAudits(Minecraft mc) {
        String blkAudit = BlockAtlas121.auditAllRegisteredBlocks();
        String entAudit = EntityAndItemCapture121.auditAllRegisteredItemsAndEntities(mc.level);

        int totalFluids = 0, moddedFluids = 0;
        List<String> fluidSample = new ArrayList<>();
        for (Fluid fl : Registry.FLUID) {
            if (fl == Fluids.EMPTY) continue;
            ResourceLocation id = Registry.FLUID.getKey(fl);
            if (id.getPath().contains("flowing")) continue;
            totalFluids++;
            if (!"minecraft".equals(id.getNamespace())) {
                moddedFluids++;
                if (fluidSample.size() < 20) fluidSample.add(id.toString());
            }
        }

        int totalBeTypes = 0, moddedBeTypes = 0;
        for (BlockEntityType<?> bet : Registry.BLOCK_ENTITY_TYPE) {
            totalBeTypes++;
            ResourceLocation id = Registry.BLOCK_ENTITY_TYPE.getKey(bet);
            if (id != null && !"minecraft".equals(id.getNamespace())) moddedBeTypes++;
        }

        List<String> dimNames = new ArrayList<>();
        dimsToVisit.clear();
        var srv = mc.getSingleplayerServer();
        if (srv != null) {
            List<ResourceKey<Level>> customDims = new ArrayList<>();
            ResourceKey<Level> nether = null, end = null;
            for (ResourceKey<Level> k : srv.levelKeys()) {
                dimNames.add(k.location().toString());
                if (k.equals(Level.OVERWORLD)) continue;
                if (k.equals(Level.NETHER)) nether = k;
                else if (k.equals(Level.END)) end = k;
                else customDims.add(k);
            }
            if (nether != null) dimsToVisit.add(nether);
            if (end != null) dimsToVisit.add(end);
            customDims.sort(Comparator.comparing(k -> k.location().toString()));
            for (int i = 0; i < Math.min(4, customDims.size()); i++) dimsToVisit.add(customDims.get(i));
        }

        auditText.append("DEEP_AUDIT_1192_OK\n");
        auditText.append("TRACER_SUMMARY ").append(tracer.summary()).append('\n');
        auditText.append(blkAudit).append('\n');
        auditText.append(entAudit).append('\n');
        auditText.append(String.format(Locale.ROOT, "FLUIDS_AUDIT totalFluids=%d moddedFluids=%d sample=%s\n", totalFluids, moddedFluids, fluidSample));
        auditText.append(String.format(Locale.ROOT, "BLOCK_ENTITIES_AUDIT totalBeTypes=%d moddedBeTypes=%d\n", totalBeTypes, moddedBeTypes));
        auditText.append(String.format(Locale.ROOT, "DIMENSIONS_AUDIT count=%d all=%s visited=%s\n",
                dimNames.size(), dimNames, dimsToVisit.stream().map(k -> k.location().toString()).toList()));

        ModernTekkitPT.LOG.info("[DeepAudit] {}", blkAudit);
        ModernTekkitPT.LOG.info("[DeepAudit] {}", entAudit);
        ModernTekkitPT.LOG.info("[DeepAudit] Dimensions ({}): {}", dimNames.size(), dimNames);
        try {
            Files.writeString(new File(outDir, "registry_audit_report.txt").toPath(), auditText.toString(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
    }

    private void buildModdedShowcase(Minecraft mc) {
        var srv = mc.getSingleplayerServer();
        if (srv == null) return;
        srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().stream().findFirst().orElse(null);
            if (p == null) return;
            ServerLevel sl = p.getLevel();
            sl.setDayTime(3000L);
            sl.setWeatherParameters(24000, 0, false, false);

            int deckY = Math.min(sl.getMaxBuildHeight() - 16, Math.max(164, p.blockPosition().getY() + 48));
            BlockPos base = new BlockPos(p.blockPosition().getX(), deckY, p.blockPosition().getZ());
            for (int dx = -9; dx <= 9; dx++) {
                for (int dz = -6; dz <= 14; dz++) {
                    for (int dy = 1; dy <= 7; dy++) {
                        sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                    }
                    boolean border = (dx == -9 || dx == 9 || dz == -6 || dz == 14);
                    sl.setBlock(base.offset(dx, 0, dz),
                            border ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState(), 2);
                }
            }

            List<Block> pickedBlocks = pickDiverseModdedBlocks(12);
            for (int i = 0; i < pickedBlocks.size(); i++) {
                try { sl.setBlock(base.offset(-6 + i, 1, 8), pickedBlocks.get(i).defaultBlockState(), 2); } catch (Throwable ignored) {}
            }

            List<Block> allFluids = new ArrayList<>();
            allFluids.add(Blocks.WATER);
            allFluids.add(Blocks.LAVA);
            allFluids.addAll(pickModdedFluidBlocks(4));
            for (int i = 0; i < Math.min(6, allFluids.size()); i++) {
                BlockPos fp = base.offset(-7 + i * 3, 1, 6);
                sl.setBlock(fp.north(), Blocks.GLASS.defaultBlockState(), 2);
                sl.setBlock(fp.south(), Blocks.GLASS.defaultBlockState(), 2);
                sl.setBlock(fp.west(), Blocks.GLASS.defaultBlockState(), 2);
                sl.setBlock(fp.east(), Blocks.GLASS.defaultBlockState(), 2);
                try { sl.setBlock(fp, allFluids.get(i).defaultBlockState(), 2); } catch (Throwable ignored) {}
            }

            sl.setBlock(base.offset(-6, 1, 4), Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), 2);
            sl.setBlock(base.offset(-4, 1, 4), Blocks.CHEST.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    .setValue(BlockStateProperties.CHEST_TYPE, ChestType.RIGHT), 2);
            sl.setBlock(base.offset(-3, 1, 4), Blocks.CHEST.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    .setValue(BlockStateProperties.CHEST_TYPE, ChestType.LEFT), 2);
            sl.setBlock(base.offset(-1, 1, 4), Blocks.ENDER_CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), 2);
            sl.setBlock(base.offset(1, 1, 4), Blocks.OAK_SIGN.defaultBlockState(), 2);
            sl.setBlock(base.offset(3, 1, 4), Blocks.LANTERN.defaultBlockState(), 2);
            sl.setBlock(base.offset(5, 1, 4), Blocks.TORCH.defaultBlockState(), 2);

            List<Item> pickedItems = pickDiverseModdedItems(5);
            for (int i = 0; i < pickedItems.size(); i++) {
                try {
                    ItemEntity ie = new ItemEntity(sl, base.getX() - 4 + i * 2 + 0.5, base.getY() + 1.25, base.getZ() + 2.5, new ItemStack(pickedItems.get(i), 1));
                    ie.setNoGravity(true);
                    ie.setDeltaMovement(0, 0, 0);
                    sl.addFreshEntity(ie);
                } catch (Throwable ignored) {}
            }

            List<EntityType<?>> mobs = new ArrayList<>();
            mobs.add(EntityType.VILLAGER);
            mobs.add(EntityType.ZOMBIE);
            mobs.add(EntityType.SHEEP);
            mobs.addAll(pickDiverseModdedMobs(sl, 5));
            for (int i = 0; i < Math.min(8, mobs.size()); i++) {
                try {
                    Entity ent = mobs.get(i).create(sl);
                    if (ent != null) {
                        ent.moveTo(base.getX() - 7 + i * 2 + 0.5, base.getY() + 1.0, base.getZ() + 10.5, 180f, 0f);
                        if (ent instanceof Mob m) { m.setNoAi(true); m.setPersistenceRequired(); }
                        sl.addFreshEntity(ent);
                    }
                } catch (Throwable ignored) {}
            }

            p.teleportTo(sl, base.getX() + 0.5, base.getY() + 2.4, base.getZ() - 2.5, 0f, 16f);
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
    }

    private static List<Block> pickDiverseModdedBlocks(int limit) {
        List<Block> out = new ArrayList<>();
        Set<String> seenNs = new HashSet<>();
        for (int pass = 0; pass < 2 && out.size() < limit; pass++) {
            for (Block b : Registry.BLOCK) {
                if (out.size() >= limit) break;
                ResourceLocation id = Registry.BLOCK.getKey(b);
                String ns = id.getNamespace();
                if ("minecraft".equals(ns) || "moderntekkitpt".equals(ns)) continue;
                if (pass == 0 && seenNs.contains(ns)) continue;
                BlockState st = b.defaultBlockState();
                if (st.isAir() || b instanceof LiquidBlock || st.getRenderShape() == RenderShape.INVISIBLE) continue;
                String p = id.getPath();
                boolean interesting = (b instanceof EntityBlock) || p.contains("machine") || p.contains("generator")
                        || p.contains("furnace") || p.contains("pipe") || p.contains("cable") || p.contains("lamp")
                        || p.contains("light") || p.contains("glass") || p.contains("drawer") || p.contains("controller")
                        || p.contains("altar") || p.contains("casing") || p.contains("cogwheel");
                if (pass == 0 && !interesting) continue;
                if (!out.contains(b)) { out.add(b); seenNs.add(ns); }
            }
        }
        return out;
    }

    private static List<Block> pickModdedFluidBlocks(int limit) {
        List<Block> out = new ArrayList<>();
        Set<String> seenNs = new HashSet<>();
        for (int pass = 0; pass < 2 && out.size() < limit; pass++) {
            for (Block b : Registry.BLOCK) {
                if (out.size() >= limit) break;
                if (!(b instanceof LiquidBlock)) continue;
                ResourceLocation id = Registry.BLOCK.getKey(b);
                if ("minecraft".equals(id.getNamespace())) continue;
                if (pass == 0 && seenNs.contains(id.getNamespace())) continue;
                if (!out.contains(b)) { out.add(b); seenNs.add(id.getNamespace()); }
            }
        }
        return out;
    }

    private static List<Item> pickDiverseModdedItems(int limit) {
        List<Item> out = new ArrayList<>();
        Set<String> seenNs = new HashSet<>();
        for (Item it : Registry.ITEM) {
            if (out.size() >= limit) break;
            ResourceLocation id = Registry.ITEM.getKey(it);
            if ("minecraft".equals(id.getNamespace()) || "moderntekkitpt".equals(id.getNamespace())) continue;
            if (seenNs.contains(id.getNamespace()) || it == Items.AIR) continue;
            if (out.size() < 2 && !(it instanceof BlockItem)) continue;
            if (out.size() >= 2 && (it instanceof BlockItem)) continue;
            out.add(it);
            seenNs.add(id.getNamespace());
        }
        return out;
    }

    private static List<EntityType<?>> pickDiverseModdedMobs(ServerLevel sl, int limit) {
        List<EntityType<?>> out = new ArrayList<>();
        Set<String> seenNs = new HashSet<>();
        for (int pass = 0; pass < 2 && out.size() < limit; pass++) {
            for (EntityType<?> et : Registry.ENTITY_TYPE) {
                if (out.size() >= limit) break;
                ResourceLocation id = Registry.ENTITY_TYPE.getKey(et);
                if ("minecraft".equals(id.getNamespace()) || "moderntekkitbots".equals(id.getNamespace())) continue;
                if (pass == 0 && seenNs.contains(id.getNamespace())) continue;
                try {
                    Entity test = et.create(sl);
                    if (test instanceof Mob && !EntityAndItemCapture121.shouldSkipEntity(test)
                            && test.getBbWidth() <= 2.5f && test.getBbHeight() <= 3.5f) {
                        if (!out.contains(et)) { out.add(et); seenNs.add(id.getNamespace()); }
                    }
                } catch (Throwable ignored) {}
            }
        }
        return out;
    }

    private void teleportToDimSafe(Minecraft mc, ResourceKey<Level> targetKey) {
        var srv = mc.getSingleplayerServer();
        if (srv == null) return;
        srv.execute(() -> {
            ServerLevel target = srv.getLevel(targetKey);
            ServerPlayer p = srv.getPlayerList().getPlayers().stream().findFirst().orElse(null);
            if (target == null || p == null) return;
            int tx = 0, tz = 0;
            int ty;
            if (targetKey.equals(Level.NETHER) || target.dimensionType().hasCeiling()) {
                ty = 68;
            } else if (targetKey.equals(Level.END)) {
                ty = 66;
            } else {
                int surf = target.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, tx, tz);
                ty = Math.max(target.getMinBuildHeight() + 12, Math.min(target.getMaxBuildHeight() - 12, Math.max(96, surf + 6)));
            }
            BlockPos bp = new BlockPos(tx, ty, tz);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (target.getBlockState(bp.offset(dx, -1, dz)).isAir()) {
                        target.setBlock(bp.offset(dx, -1, dz), Blocks.GLASS.defaultBlockState(), 2);
                    }
                    for (int dy = 0; dy <= 3; dy++) {
                        if (!target.getBlockState(bp.offset(dx, dy, dz)).isAir()) {
                            target.setBlock(bp.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            }
            target.setBlock(bp.offset(0, 0, 2), Blocks.TORCH.defaultBlockState(), 2);
            p.teleportTo(target, tx + 0.5, ty + 0.2, tz + 0.5, 0f, 12f);
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
    }

    private static void setHeldItems(Minecraft mc, ItemStack main, ItemStack off) {
        var srv = mc.getSingleplayerServer();
        if (srv == null) return;
        srv.execute(() -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().stream().findFirst().orElse(null);
            if (p != null) {
                p.setItemInHand(InteractionHand.MAIN_HAND, main.copy());
                p.setItemInHand(InteractionHand.OFF_HAND, off.copy());
            }
        });
    }

    private static void setWorldTime(Minecraft mc, long time) {
        var srv = mc.getSingleplayerServer();
        if (srv == null) return;
        srv.execute(() -> srv.overworld().setDayTime(time));
    }

    private static void lockLook(Minecraft mc, float yaw, float pitch) {
        if (mc.player != null) {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
        }
    }

    private void captureShot(Minecraft mc, String name) {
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
                    int r = buf.get(idx) & 0xFF, g = buf.get(idx + 1) & 0xFF, b = buf.get(idx + 2) & 0xFF;
                    img.setRGB(x, y, (r << 16) | (g << 8) | b);
                }
            }
            File outFile = new File(outDir, name);
            ImageIO.write(img, "png", outFile);
            capturedShots.add(name);
            ModernTekkitPT.LOG.info("[DeepAudit] Saved {} ({}x{})", name, w, h);
        } catch (Throwable t) {
            ModernTekkitPT.LOG.error("[DeepAudit] Failed capturing {}: {}", name, t.toString());
        }
    }

    private void finishAudit(Minecraft mc) {
        finished = true;
        auditText.append("SHOTS ").append(capturedShots).append('\n');
        try {
            Files.writeString(new File(outDir, "report.txt").toPath(), auditText.toString(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
        ModernTekkitPT.LOG.info("[DeepAudit] COMPLETE -> {} ({} shots)", outDir.getAbsolutePath(), capturedShots.size());
        mc.stop();
    }
}
