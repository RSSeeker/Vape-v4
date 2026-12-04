package gg.vape.module.world;

import func.skidline.RectData;
import gg.vape.config.ClientSettings;
import gg.vape.event.EventHandler;
import gg.vape.event.EventPriority;
import gg.vape.event.impl.EventBedBreakerUpdate;
import gg.vape.event.impl.EventMotion;
import gg.vape.event.impl.EventPostLocalPlayerTick;
import gg.vape.event.impl.EventPreLocalPlayerTick;
import gg.vape.event.impl.EventPreMotion;
import gg.vape.event.impl.EventRender2D;
import gg.vape.event.impl.EventRender3D;
import gg.vape.event.impl.EventSendClickBlockToController;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.module.world.bedbreaker.BedBreakPhase;
import gg.vape.module.world.bedbreaker.BedCoverTarget;
import gg.vape.module.world.bedbreaker.BedCoverTargetSelector;
import gg.vape.module.world.bedbreaker.BedTargetRenderPosition;
import gg.vape.module.world.bedbreaker.BedTargetRenderState;
import gg.vape.movement.MovementInputHelper;
import gg.vape.unmap.ModeOption;
import gg.vape.unmap.ModeSelection;
import gg.vape.rotation.LocalPlayerRotationUtil;
import gg.vape.rotation.RotationAngles;
import gg.vape.rotation.RotationManager;
import gg.vape.utils.BlockUtil;
import gg.vape.utils.MathUtil;
import gg.vape.utils.PlayerSimulationUtil;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.RotationVectorMath;
import gg.vape.utils.Vec3d;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.utils.render.BufferedGuiRenderPrimitives;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.RenderBatchManager;
import gg.vape.utils.render.RenderMatrix4f;
import gg.vape.utils.render.RenderMatrixStack;
import gg.vape.utils.render.RenderUtils;
import gg.vape.value.ModeValue;
import gg.vape.wrapper.impl.AxisAlignedBB;
import gg.vape.wrapper.impl.Block;
import gg.vape.wrapper.impl.BlockBed;
import gg.vape.wrapper.impl.BlockPos;
import gg.vape.wrapper.impl.EntityOtherPlayerMP;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.EnumFacing;
import gg.vape.wrapper.impl.GameSettings;
import gg.vape.wrapper.impl.KeyBinding;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RayTraceResult;
import gg.vape.wrapper.impl.RayTraceResult_type;
import gg.vape.wrapper.impl.Vec3;
import gg.vape.wrapper.impl.World;
import gg.vape.wrapper.impl.WorldClient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

public class BedBreaker
extends Mod {
    private World lastWorld;
    private BedTargetRenderState selectedTarget;
    private BedTargetRenderState lastProgressTarget;
    private BlockPos serverRotationTarget;
    private boolean movementFixActive;
    private boolean movementKeysRemapped;
    private float savedMovementFixYaw;
    private boolean savedForwardKeyState;
    private boolean savedBackKeyState;
    private boolean savedLeftKeyState;
    private boolean savedRightKeyState;
    private static final long MODULE_ID = -5914606721811702784L;
    private final ModeOption normalMode = new ModeOption("Normal");
    private final ModeOption hypixelMode = new ModeOption("Hypixel");
    private final ModeValue mode;
    private final List<BedTargetRenderPosition> targets = new CopyOnWriteArrayList<BedTargetRenderPosition>();
    private List<BedTargetRenderState> pendingIndicators;
    private final HashMap<BedTargetRenderPosition, BedTargetRenderState> renderStates = new HashMap();

    @Override
    public void onScheduledAction() {
        EntityPlayerSP entityPlayerSP = Minecraft.thePlayer();
        WorldClient worldClient = Minecraft.theWorld();
        if (worldClient.isNull() || !worldClient.equals(this.lastWorld)) {
            this.targets.clear();
        }
        int radius = 100;
        for (int dx = -radius; dx < radius; ++dx) {
            for (int dz = -radius; dz < radius; ++dz) {
                int direction = 0;
                while (direction != -1) {
                    direction = direction == 0 ? 1 : -1;
                    for (int step = 0; step < 20; ++step) {
                        for (BedTargetRenderPosition bedTargetRenderPosition : this.targets) {
                            if (!this.renderStates.containsKey(bedTargetRenderPosition)) continue;
                            this.renderStates.get(bedTargetRenderPosition).updateVisibilityAnimation();
                        }
                        if (entityPlayerSP.isNull() || worldClient.isNull()) {
                            return;
                        }
                        int dy = step * direction;
                        int blockX = (int)entityPlayerSP.z() + dx;
                        int blockY = (int)entityPlayerSP.N() + dy;
                        int blockZ = (int)entityPlayerSP.h() + dz;
                        Block block = worldClient.getBlockByPos(blockX, blockY, blockZ);
                        int blockId = Block.R(block);
                        String blockName = block.U();
                        if (blockId != 26 && (blockName == null || !blockName.matches("block.minecraft.(.+_bed)"))) continue;
                        BedTargetRenderPosition bedTargetRenderPosition = new BedTargetRenderPosition(blockX, blockY, blockZ);
                        BlockBed blockBed = new BlockBed(block);
                        boolean isFoot = blockBed.isFoot(worldClient, blockX, blockY, blockZ);
                        if (this.targets.contains(bedTargetRenderPosition) || isFoot) continue;
                        this.targets.add(bedTargetRenderPosition);
                    }
                }
            }
        }
        this.lastWorld = worldClient;
    }

    public BedBreaker() {
        super("BedBreaker", (int)MODULE_ID, Category.MINIGAMES, "Allows you to break beds through walls\n\u00a7cWarning: This behavior is normally impossible and may be detected on servers");
        this.mode = ModeValue.create((Object)this, "Mode", (ModeSelection)this.normalMode,
                this.normalMode, this.hypixelMode);
        this.addValue(this.mode);
        this.mode.addChangeListener(this::onModeChanged);
    }

    @EventHandler
    public void onRender3D(EventRender3D eventRender3D) {
        WorldClient worldClient = Minecraft.theWorld();
        EntityPlayerSP player = Minecraft.thePlayer();
        if (worldClient.isNull() || player.isNull()) {
            this.clearTargetingState();
            return;
        }
        if (this.lastWorld != null && !worldClient.equals(this.lastWorld)) {
            this.targets.clear();
            this.resetRenderStates();
            this.clearTargetingState();
            return;
        }
        ArrayList<BedTargetRenderState> activeRenderStates = new ArrayList<BedTargetRenderState>();
        // 1.21.10-25.x 的 GUI 批次矩阵不会每帧跟着相机走：
        // 不刷新的话世界坐标投影只在某个朝向下才是对的（其余朝向指示器会偏出床）。
        if (ForgeVersion.MC_1_21_10.d() && !ForgeVersion.MC_26_1.d()) {
            LocalPlayerRotationUtil.updateProjectionMatrix(eventRender3D.getTicks());
        }
        for (BedTargetRenderPosition bedTargetRenderPosition : this.targets) {
            boolean isFoot;
            int blockZ;
            int blockY;
            int blockX = bedTargetRenderPosition.getBlockX();
            Block block = worldClient.getBlockByPos(blockX, blockY = bedTargetRenderPosition.getBlockY(), blockZ = bedTargetRenderPosition.getBlockZ());
            int blockId = Block.R(block);
            BlockBed blockBed = new BlockBed(block);
            if (blockId != 26 && !block.U().matches("block.minecraft.(.+_bed)") || (isFoot = blockBed.isFoot(worldClient, blockX, blockY, blockZ))) continue;
            BedTargetRenderState renderState;
            if (this.renderStates.containsKey(bedTargetRenderPosition)) {
                renderState = this.renderStates.get(bedTargetRenderPosition);
            } else {
                renderState = new BedTargetRenderState(bedTargetRenderPosition);
                this.renderStates.put(bedTargetRenderPosition, renderState);
            }
            renderState.updateProjectedBounds();
            if (this.isHypixelMode()) {
                this.updateHypixelState(worldClient, player, renderState);
            }
            activeRenderStates.add(renderState);
        }
        if (GuiRenderPrimitives.d()) {
            this.drawIndicators(activeRenderStates, true);
            this.updateSelectedFromReticle(activeRenderStates);
        } else {
            // 1.8.9 的 GuiRenderPrimitives.Y()/D() 会把投影写成 HUD 正交矩阵且不还原，
            // 在世界阶段画床框会破坏 ESP 等世界叠加物的投影。legacy 版本改为在 HUD 阶段绘制。
            this.pendingIndicators = activeRenderStates;
        }
    }

    private void drawIndicators(List<BedTargetRenderState> renderStates, boolean flushInWorldPass) {
        OpenGlBackendHolder.backend.pushMatrix();
        GuiRenderPrimitives.Y();
        RenderMatrix4f savedProjection = null;
        RenderMatrix4f savedView = null;
        RenderMatrixStack savedMatrixStack = null;
        boolean innerPushed = false;
        boolean renderUtilsBegan = false;
        try {
            if (flushInWorldPass) {
                savedProjection = BufferedGuiRenderPrimitives.projectionMatrix;
                savedView = BufferedGuiRenderPrimitives.viewMatrix;
                savedMatrixStack = BufferedGuiRenderPrimitives.matrixStack;
                BufferedGuiRenderPrimitives.projectionMatrix = new RenderMatrix4f().setIdentity()
                        .setOrthographic(0.0f, (float)Minecraft.J() / 2.0f, (float)Minecraft.h() / 2.0f, 0.0f, 21000.0f, -21000.0f);
                BufferedGuiRenderPrimitives.viewMatrix = new RenderMatrix4f().setIdentity();
                BufferedGuiRenderPrimitives.matrixStack = new RenderMatrixStack();
            }
            try {
                RenderUtils.g();
                renderUtilsBegan = true;
                OpenGlBackendHolder.backend.pushMatrix();
                innerPushed = true;
                OpenGlBackendHolder.backend.scale(0.5f, 0.5f, 0.5f);
                RectData rectData = this.reticleRect();
                for (BedTargetRenderState bedTargetRenderState : renderStates) {
                    try {
                        boolean selected = this.selectedTarget == bedTargetRenderState;
                        float breakProgress = selected && this.lastProgressTarget == bedTargetRenderState
                                ? Minecraft.playerController().c() : 0.0f;
                        BedCoverTarget coverTarget = this.isHypixelMode() ? bedTargetRenderState.getCoverTarget() : null;
                        bedTargetRenderState.renderIndicator(rectData, selected, breakProgress,
                                coverTarget == null ? null : coverTarget.getToolStack());
                    }
                    catch (Throwable ignored) {
                        // 单个床的渲染失败不能影响 GL 状态与其它模块
                    }
                }
                if (flushInWorldPass) {
                    RenderBatchManager.getInstance().flushGuiBatches(0.0f, false);
                }
            }
            finally {
                if (innerPushed) {
                    OpenGlBackendHolder.backend.popMatrix();
                }
                if (renderUtilsBegan) {
                    RenderUtils.f();
                }
            }
        }
        finally {
            GuiRenderPrimitives.D();
            if (flushInWorldPass) {
                BufferedGuiRenderPrimitives.projectionMatrix = savedProjection;
                BufferedGuiRenderPrimitives.viewMatrix = savedView;
                BufferedGuiRenderPrimitives.matrixStack = savedMatrixStack;
            }
            OpenGlBackendHolder.backend.popMatrix();
        }
    }

    private RectData reticleRect() {
        double reticleSize = 20.0;
        return new RectData((double)(Minecraft.J() / 2) - reticleSize / 2.0,
                (double)(Minecraft.h() / 2) - reticleSize / 2.0, reticleSize, reticleSize);
    }

    private void updateSelectedFromReticle(List<BedTargetRenderState> renderStates) {
        BedTargetRenderState selectedState = null;
        for (BedTargetRenderState candidateState : renderStates) {
            if (!candidateState.isInsideReticle()) continue;
            selectedState = candidateState;
        }
        this.selectedTarget = selectedState;
        this.lastProgressTarget = selectedState;
    }

    @EventHandler
    public void onRender2D(EventRender2D event) {
        List<BedTargetRenderState> pending = this.pendingIndicators;
        if (pending == null) {
            return;
        }
        this.pendingIndicators = null;
        if (GuiRenderPrimitives.d()) {
            return;
        }
        this.drawIndicators(pending, false);
        this.updateSelectedFromReticle(pending);
    }

    @EventHandler
    public void onBedBreakerUpdate(EventBedBreakerUpdate eventBedBreakerUpdate) {
        if (this.selectedTarget == null) {
            SharedModuleControlClaims.mouseOverUpdate.clearClaimed();
            this.serverRotationTarget = null;
            this.restoreMovementFix(Minecraft.thePlayer());
            return;
        }
        WorldClient world = Minecraft.theWorld();
        EntityPlayerSP player = Minecraft.thePlayer();
        if (world.isNull() || player.isNull() || !this.isBed(this.selectedTarget, world)) {
            this.clearTargetingState();
            return;
        }
        if (this.isHypixelMode()) {
            this.updateHypixelState(world, player, this.selectedTarget);
        }
        BedCoverTarget coverTarget = this.isHypixelMode() ? this.selectedTarget.getCoverTarget() : null;
        BlockPos targetPosition = coverTarget == null
                ? this.createBedPosition(this.selectedTarget) : coverTarget.getBlockPosition();
        this.updateMouseOver(this.selectedTarget, targetPosition);
    }

    @EventHandler
    public void onSendClickBlockToController(EventSendClickBlockToController event) {
        if (!this.isHypixelMode() || this.selectedTarget == null
                || !SharedModuleControlClaims.mouseOverUpdate.isClaimed()) {
            this.serverRotationTarget = null;
            return;
        }
        BedCoverTarget coverTarget = this.selectedTarget.getCoverTarget();
        this.serverRotationTarget = coverTarget == null ? null : coverTarget.getBlockPosition();
    }

    private RotationAngles computeServerRotationAngles(EntityPlayerSP player) {
        Vec3 eyePosition = player.O(0.0f);
        Vec3 targetPosition = Vec3.create(
                (double)this.serverRotationTarget.getX() + 0.5,
                (double)this.serverRotationTarget.getY() + 0.5,
                (double)this.serverRotationTarget.getZ() + 0.5);
        RotationAngles rotationAngles = RotationVectorMath.H(eyePosition, targetPosition, player.J(), false);
        float playerYaw = player.J();
        float yaw = playerYaw + MathUtil.wrapAngleTo180(rotationAngles.getYaw() - playerYaw);
        return new RotationAngles(yaw, rotationAngles.getPitch());
    }

    @EventHandler
    public void onPreMotion(EventPreMotion event) {
        if (!this.isHypixelMode() || this.serverRotationTarget == null) {
            return;
        }
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.isNull()) {
            return;
        }
        RotationAngles rotationAngles = this.computeServerRotationAngles(player);
        EventMotion.setRotationYaw(rotationAngles.getYaw());
        EventMotion.setRotationPitch(rotationAngles.getPitch());
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void onPreLocalPlayerTick(EventPreLocalPlayerTick event) {
        EntityPlayerSP player = event.getPlayer();
        if (!this.isHypixelMode() || this.serverRotationTarget == null
                || RotationManager.INSTANCE.hasAdaptiveController()
                || player.isNull() || Minecraft.currentScreen().isNotNull()) {
            this.restoreMovementFix(player);
            return;
        }
        GameSettings settings = Minecraft.gameSettings();
        KeyBinding forwardKey = settings.Y();
        KeyBinding leftKey = settings.g$src$Lgg_vape_wrapper_impl_KeyBinding_$qqn5n3();
        KeyBinding rightKey = settings.x$src$Lgg_vape_wrapper_impl_KeyBinding_$1cf7isg();
        KeyBinding backKey = settings.s();
        boolean forward = ClientSettings.isPhysicalKeyDown(forwardKey);
        boolean left = ClientSettings.isPhysicalKeyDown(leftKey);
        boolean right = ClientSettings.isPhysicalKeyDown(rightKey);
        boolean back = ClientSettings.isPhysicalKeyDown(backKey);
        boolean movementActive = forward || left || right || back;
        RotationAngles rotationAngles = this.computeServerRotationAngles(player);
        float targetYaw = rotationAngles.getYaw();
        this.savedMovementFixYaw = player.J();
        player.H(targetYaw);
        player.z(targetYaw);
        this.movementFixActive = true;
        if (!movementActive) {
            return;
        }
        float movementYaw = RotationManager.INSTANCE.adjustMovementYaw(this.savedMovementFixYaw, forward, left, right, back);
        float relativeMovementYaw = MathUtil.wrapAngleTo180(MathUtil.wrapAngleTo180(targetYaw) - movementYaw);
        float relativeMovementRadians = relativeMovementYaw * ((float)Math.PI / 180);
        float forwardProjection = (float)Math.cos(relativeMovementRadians);
        float leftProjection = (float)(-Math.sin(relativeMovementRadians));
        double movementThreshold = 0.4;
        boolean pressForward = (double)forwardProjection >= movementThreshold;
        boolean pressLeft = (double)leftProjection >= movementThreshold;
        boolean pressRight = (double)leftProjection <= -movementThreshold;
        boolean pressBack = (double)forwardProjection <= -movementThreshold;
        this.savedForwardKeyState = forwardKey.isKeyDown();
        this.savedLeftKeyState = leftKey.isKeyDown();
        this.savedRightKeyState = rightKey.isKeyDown();
        this.savedBackKeyState = backKey.isKeyDown();
        forwardKey.setPressed(pressForward);
        leftKey.setPressed(pressLeft);
        rightKey.setPressed(pressRight);
        backKey.setPressed(pressBack);
        this.movementKeysRemapped = true;
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void onPostLocalPlayerTick(EventPostLocalPlayerTick event) {
        this.restoreMovementFix(event.getPlayer());
    }

    private void restoreMovementFix(EntityPlayerSP player) {
        if (this.movementFixActive && player != null && player.isNotNull()) {
            player.H(this.savedMovementFixYaw);
            player.z(this.savedMovementFixYaw);
            this.movementFixActive = false;
        }
        if (this.movementKeysRemapped) {
            GameSettings settings = Minecraft.gameSettings();
            MovementInputHelper.synchronizeKeyState(settings.Y(), this.savedForwardKeyState);
            MovementInputHelper.synchronizeKeyState(settings.g$src$Lgg_vape_wrapper_impl_KeyBinding_$qqn5n3(), this.savedLeftKeyState);
            MovementInputHelper.synchronizeKeyState(settings.x$src$Lgg_vape_wrapper_impl_KeyBinding_$1cf7isg(), this.savedRightKeyState);
            MovementInputHelper.synchronizeKeyState(settings.s(), this.savedBackKeyState);
            this.movementKeysRemapped = false;
        }
    }

    private void updateMouseOver(BedTargetRenderState renderState, BlockPos blockPos) {
        int blockX = blockPos.getX();
        int blockY = blockPos.getY();
        int blockZ = blockPos.getZ();
        AxisAlignedBB axisAlignedBB = AxisAlignedBB.create(blockX, blockY, blockZ, blockX + 1, blockY + 1, blockZ + 1);
        EnumFacing enumFacing = null;
        EntityOtherPlayerMP entityOtherPlayerMP = PlayerSimulationUtil.y();
        if (entityOtherPlayerMP.R$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$r19dfl().getMinY() > (double)blockY) {
            enumFacing = EnumFacing.T(1);
        } else {
            entityOtherPlayerMP.u((double)blockY + 0.5 + MathUtil.randomRange(new Random(), -0.2, 0.2));
        }
        Vec3d vec3d = RotationUtil.T(entityOtherPlayerMP, axisAlignedBB, 0.0, 0.0, 0.0);
        if (enumFacing == null) {
            double bestDist = 10.0;
            for (EnumFacing enumFacing2 : EnumFacing.t()) {
                BlockPos blockPos2 = blockPos.offset(enumFacing2);
                if (enumFacing2.Y() <= 1) continue;
                double diffX = (double)blockPos2.getX() + 0.5 - vec3d.getX();
                double diffZ = (double)blockPos2.getZ() + 0.5 - vec3d.getZ();
                double dist = Math.abs(diffX) + Math.abs(diffZ);
                if (!(dist < bestDist)) continue;
                bestDist = dist;
                enumFacing = enumFacing2;
            }
        }
        renderState.setObstructionPoint(vec3d);
        Vec3 vec3 = Minecraft.F().O(1.0f);
        double eyeDist = vec3.distanceTo(vec3d.toVec3());
        if (eyeDist < 4.5) {
            RayTraceResult rayTraceResult = RayTraceResult.create(RayTraceResult_type.block(), vec3d.toVec3(), enumFacing, blockPos);
            Minecraft.O(rayTraceResult);
            SharedModuleControlClaims.mouseOverUpdate.setClaimed(true);
        } else {
            SharedModuleControlClaims.mouseOverUpdate.clearClaimed();
        }
    }

    @Override
    public void onEnable() {
        this.clearTargetingState();
        this.v(50L, true);
    }

    @Override
    public void onDisable() {
        this.clearTargetingState();
    }

    @Override
    public String getSimpleSuffix() {
        return this.mode.getDisplayValue();
    }

    private void onModeChanged(ModeValue changedMode) {
        this.resetRenderStates();
        this.clearTargetingState();
    }

    private boolean isHypixelMode() {
        return ((ModeSelection)this.mode.getValue()).equals(this.hypixelMode);
    }

    private void updateHypixelState(WorldClient world, EntityPlayerSP player,
                                    BedTargetRenderState renderState) {
        if (renderState.getBreakPhase() == BedBreakPhase.UNRESOLVED) {
            renderState.resolveCoverTarget(BedCoverTargetSelector.select(
                    world, player, renderState.getTargetPosition()));
        }
        BedCoverTarget coverTarget = renderState.getCoverTarget();
        if (coverTarget == null) {
            return;
        }
        BlockPos coverPosition = coverTarget.getBlockPosition();
        Block coverBlock = world.getBlockByPos(
                coverPosition.getX(), coverPosition.getY(), coverPosition.getZ());
        if (!BlockUtil.p(coverBlock)) {
            return;
        }
        renderState.finishCover();
        this.lastProgressTarget = null;
    }

    private boolean isBed(BedTargetRenderState renderState, WorldClient world) {
        BedTargetRenderPosition position = renderState.getTargetPosition();
        return BlockUtil.f(world.getBlockByPos(
                position.getBlockX(), position.getBlockY(), position.getBlockZ()));
    }

    private BlockPos createBedPosition(BedTargetRenderState renderState) {
        BedTargetRenderPosition position = renderState.getTargetPosition();
        return BlockPos.create(position.getBlockX(), position.getBlockY(), position.getBlockZ());
    }

    private void resetRenderStates() {
        for (BedTargetRenderState renderState : this.renderStates.values()) {
            renderState.resetBreakState();
        }
    }

    private void clearTargetingState() {
        if (this.selectedTarget != null) {
            this.selectedTarget.setObstructionPoint(null);
        }
        this.selectedTarget = null;
        this.lastProgressTarget = null;
        this.serverRotationTarget = null;
        this.restoreMovementFix(Minecraft.thePlayer());
        SharedModuleControlClaims.mouseOverUpdate.clearClaimed();
    }
}
