package gg.vape.module.combat;

import gg.vape.event.Event;
import gg.vape.event.EventHandler;
import gg.vape.event.EventPriority;
import gg.vape.event.impl.EventClickMouse;
import gg.vape.event.impl.EventKeyPress;
import gg.vape.event.impl.EventMouseButton;
import gg.vape.event.impl.EventPostAttack;
import gg.vape.event.impl.EventPreTick;
import gg.vape.event.impl.SyntheticAttackRequestEvent;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.input.InputEventDispatcher;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.combat.automace.AutoMaceAttackGate;
import gg.vape.rotation.RotationManager;
import gg.vape.unmap.ItemLimitData;
import gg.vape.utils.ItemStackScoreUtil;
import gg.vape.utils.RotationUtil;
import gg.vape.value.BooleanValue;
import gg.vape.value.LimitValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityOtherPlayerMP;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.InventoryPlayer;
import gg.vape.wrapper.impl.ItemStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RayTraceResult;
import gg.vape.wrapper.impl.WorldClient;

public class ShieldBreaker extends Mod {
    private static final long MODULE_ID = -7666507152973844354L;

    private final NumberValue swapDelay;
    private final BooleanValue autoSwitchBack;
    private final NumberValue swapBackDelay;
    private final BooleanValue doubleClick;
    private final BooleanValue limitToItems;
    private final LimitValue allowedItems;
    private final AutoMaceAttackGate attackGate = new AutoMaceAttackGate();
    private volatile SwapState state = SwapState.IDLE;
    private int originalSlot = -1;
    private volatile int axeSlot = -1;
    private volatile Object playerObject;
    private volatile Object worldObject;
    private volatile Object targetObject;
    private volatile Object axeStackObject;
    private int ticksRemaining;
    private int waitTicks;
    private volatile boolean secondAttack;
    private volatile boolean expectedTrackedClick;

    public ShieldBreaker() {
        super("ShieldBreaker", (int)MODULE_ID, Category.COMBAT,
                "Swaps to an axe when attacking a player with a raised shield");
        this.swapDelay = NumberValue.create(
                this, "Swap delay", "#", "tick", 0.0, 0.0, 20.0, 1.0,
                "Delay between swapping to an axe and attacking");
        this.autoSwitchBack = BooleanValue.create(this, "Auto swap back", true, "Sweeping back to the original slot");
        this.swapBackDelay = NumberValue.create(
                this, "Swap back delay", "#", "tick", 0.0, 0.0, 20.0, 1.0,
                "Delay between attacking and sweeping back to the original slot");
        this.doubleClick = BooleanValue.create(this, "Double click", false,
                "Attacks again immediately after breaking the shield to knock the target back");
        this.limitToItems = BooleanValue.create(this, "Limit to items", false,
                "ShieldBreaker functions only while holding selected items");
        this.allowedItems = LimitValue.create(this, "shieldbreaker-alloweditems", "Allowed Items",
                LimitValue.ALLOW_LIST_COLOR, new ItemLimitData("swords"));
        this.swapDelay.setMaximumFractionDigits(0);
        this.swapBackDelay.setMaximumFractionDigits(0);
        this.autoSwitchBack.addDependentValues(this.swapBackDelay);
        this.limitToItems.addDependentValues(this.allowedItems);
        this.addValue(this.swapDelay, this.autoSwitchBack, this.swapBackDelay, this.doubleClick, this.limitToItems, this.allowedItems);
    }

    // EventBus visits HIGH before HIGHEST: let AutoMace/HitSwap claim their
    // weapon sequences first when the user has enabled those modules as well.
    @EventHandler(priority = EventPriority.HIGHEST, skipCanceled = true)
    public void onMouseButton(EventMouseButton event) {
        if (event.isKeybinding(Minecraft.gameSettings().F()) && event.isDown()) this.handleAttack(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, skipCanceled = true)
    public void onKeyPress(EventKeyPress event) {
        if (event.isKeybinding(Minecraft.gameSettings().F()) && event.isDown()) this.handleAttack(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, skipCanceled = true)
    public void onSyntheticAttack(SyntheticAttackRequestEvent event) {
        Mod source = event.getSource();
        if (source == this || source instanceof HitSwap
                || source instanceof AutoMace && ((AutoMace)source).isSyntheticAttackInProgress()) return;
        this.handleAttack(event);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClickMouse(EventClickMouse event) {
        if (this.state == SwapState.IDLE || !CombatSwapCoordinator.isOwner(this)) return;
        EntityPlayerSP player = Minecraft.thePlayer();
        if (this.state == SwapState.WAITING_TO_ATTACK || this.state == SwapState.WAITING_TO_SWAP_BACK
                || this.attackGate.isPending() || this.attackGate.isRejected()
                || !this.isSequenceValid(player, true)) {
            // Pressing a synthetic key only queues input. Revalidate at the
            // actual vanilla click so a later target/slot change cannot hit.
            event.setCancelled(true);
            this.resetState(player, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTick(EventPreTick event) {
        EntityPlayerSP player = event.getThePlayer();
        if (this.attackGate.takeRelease()) AttackKeyController.releaseTrackedAttackKey();
        if (this.state == SwapState.IDLE) return;
        if (!this.isSequenceValid(player, this.state != SwapState.WAITING_TO_SWAP_BACK)) {
            this.resetState(player, true);
            return;
        }
        if (this.state == SwapState.WAITING_TO_SWAP_BACK) {
            if (!this.autoSwitchBack.getEffectiveValue()) {
                this.resetState(player, false);
            } else if (this.ticksRemaining <= 0 || --this.ticksRemaining <= 0) {
                this.resetState(player, true);
            }
            return;
        }
        if (this.state == SwapState.WAITING_TO_ATTACK) {
            if (this.ticksRemaining <= 0 || --this.ticksRemaining <= 0) this.queueAxeAttack(player);
            return;
        }
        if (this.state == SwapState.REQUEST_PENDING && !this.settleAxeAttack(player)) {
            if (this.state == SwapState.REQUEST_PENDING && ++this.waitTicks > 4) this.resetState(player, true);
            return;
        }
        if (this.state == SwapState.WAITING_FOR_AXE && ++this.waitTicks > 6) {
            // A canceled/missed click or stalled client is not a completed hit.
            this.resetState(player, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPostAttack(EventPostAttack event) {
        // Legacy clients do not have the paired modern startAttack scope;
        // retain their same-target post-attack fallback instead of stalling.
        if (this.state == SwapState.IDLE
                || ForgeVersion.MC_1_20_6.d() && (!AttackClickContext.isClickControllerAttack()
                    || this.expectedTrackedClick && !AttackClickContext.isOwnedClick(this))
                || event.getTarget().isNull() || event.getTarget().getObject() != this.targetObject) return;
        EntityPlayerSP player = Minecraft.thePlayer();
        if (!this.isSequenceValid(player, true)) {
            this.resetState(player, true);
            return;
        }
        if (this.state == SwapState.REQUEST_PENDING && !this.settleAxeAttack(player)) return;
        if (this.state != SwapState.WAITING_FOR_AXE) return;
        if (this.attackGate.takeRelease()) AttackKeyController.releaseTrackedAttackKey();
        if (!this.secondAttack && this.doubleClick.getEffectiveValue()) {
            this.secondAttack = true;
            this.queueAxeAttack(player);
            return;
        }
        // This is a completed local controller call, not confirmation from the
        // server that a shield broke. Never restore while a click is just queued.
        if (this.originalSlot < 0 || !this.autoSwitchBack.getEffectiveValue()) {
            this.resetState(player, false);
        } else {
            this.ticksRemaining = this.getTickValue(this.swapBackDelay);
            if (this.ticksRemaining == 0) this.resetState(player, true);
            else this.state = SwapState.WAITING_TO_SWAP_BACK;
        }
    }

    @Override
    public void onDisable() {
        this.resetState(Minecraft.thePlayer(), true);
    }

    private void handleAttack(Event event) {
        if (event.isCanceled()) return;
        if (this.state != SwapState.IDLE) {
            if (CombatSwapCoordinator.isOwner(this)) event.setCancelled(true);
            return;
        }
        if (!this.isEnabled() || CombatSwapCoordinator.isOwnedByOther(this)
                || Minecraft.currentScreen().isNotNull()
                || !gg.vape.module.none.ClientSettings.INSTANCE.isInputEnabled()
                || !InputEventDispatcher.getInstance().getFocusState().isFocused()) return;

        EntityPlayerSP player = Minecraft.thePlayer();
        WorldClient world = Minecraft.theWorld();
        Entity target = this.getShieldedTarget();
        if (player.isNull() || world.isNull() || target == null || !this.canUseHeldItem(player)) return;
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        int selectedSlot = inventory.v();
        boolean holdingAxe = this.isAxe(inventory.c(selectedSlot));
        if (holdingAxe && !this.doubleClick.getEffectiveValue()) return;
        int selectedAxe = holdingAxe ? selectedSlot : this.findAxeSlot(inventory);
        if (selectedAxe < 0 || !CombatSwapCoordinator.tryAcquire(this)) return;

        this.originalSlot = holdingAxe ? -1 : selectedSlot;
        this.axeSlot = selectedAxe;
        this.playerObject = player.getObject();
        this.worldObject = world.getObject();
        this.targetObject = target.getObject();
        this.axeStackObject = inventory.c(selectedAxe).getObject();
        this.secondAttack = false;
        this.expectedTrackedClick = false;
        this.waitTicks = 0;
        if (holdingAxe) {
            // Leave the original click intact; observe it before a second one.
            this.state = SwapState.WAITING_FOR_AXE;
            return;
        }
        inventory.g(selectedAxe);
        this.state = SwapState.WAITING_TO_ATTACK;
        this.ticksRemaining = this.getTickValue(this.swapDelay);
        event.setCancelled(true);
        if (this.ticksRemaining == 0) this.queueAxeAttack(player);
    }

    private void queueAxeAttack(EntityPlayerSP player) {
        if (!this.isSequenceValid(player, true)) {
            this.resetState(player, true);
            return;
        }
        final long ticket = this.attackGate.begin(false);
        if (ticket < 0L) {
            this.resetState(player, true);
            return;
        }
        this.state = SwapState.REQUEST_PENDING;
        this.expectedTrackedClick = true;
        this.waitTicks = 0;
        AttackKeyController.releaseTrackedAttackKey();
        AttackKeyController.requestTrackedSyntheticAttack(this,
                () -> this.attackGate.isCurrent(ticket) && this.state == SwapState.REQUEST_PENDING
                        && this.isSequenceValid(Minecraft.thePlayer(), true),
                () -> (this.state == SwapState.REQUEST_PENDING || this.state == SwapState.WAITING_FOR_AXE)
                        && !this.attackGate.isPending() && !this.attackGate.isRejected()
                        && this.isSequenceValid(Minecraft.thePlayer(), true),
                pressed -> {
                    if (this.attackGate.complete(ticket, pressed)) {
                        AttackKeyController.cancelTrackedSyntheticAttacks(this);
                        AttackKeyController.releaseTrackedAttackKey();
                    }
                });
        this.settleAxeAttack(player);
    }

    private boolean settleAxeAttack(EntityPlayerSP player) {
        if (this.state != SwapState.REQUEST_PENDING) return true;
        if (this.attackGate.isPending()) return false;
        int outcome = this.attackGate.takeOutcome();
        if (outcome < 0) {
            this.resetState(player, true);
            return false;
        }
        if (outcome == 0) return false;
        this.state = SwapState.WAITING_FOR_AXE;
        this.waitTicks = 0;
        return true;
    }

    private boolean isSequenceValid(EntityPlayerSP player, boolean requireTarget) {
        WorldClient world = Minecraft.theWorld();
        if (!this.isEnabled() || !CombatSwapCoordinator.isOwner(this) || player == null || player.isNull()
                || this.secondAttack && !this.doubleClick.getEffectiveValue()
                || player.getObject() != this.playerObject || world.isNull() || world.getObject() != this.worldObject
                || Minecraft.currentScreen().isNotNull() || !gg.vape.module.none.ClientSettings.INSTANCE.isInputEnabled()
                || !InputEventDispatcher.getInstance().getFocusState().isFocused()) return false;
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        if (inventory.v() != this.axeSlot || this.axeSlot < 0 || this.axeSlot >= 9) return false;
        ItemStack stack = inventory.c(this.axeSlot);
        return this.isAxe(stack) && stack.getObject() == this.axeStackObject
                && (!requireTarget || this.isOriginalTargetUnderCrosshair());
    }

    private boolean canUseHeldItem(EntityPlayerSP player) {
        return !this.limitToItems.getEffectiveValue()
                || this.allowedItems.isValid(player.getHeldItemHand(), false);
    }

    private Entity getShieldedTarget() {
        RayTraceResult hit = RotationManager.INSTANCE.getExtendedReachRayTrace();
        if (hit == null || hit.isNull() || !hit.isEntityHit()) return null;
        Entity target = hit.getEntity();
        if (target == null || target.isNull() || !target.isInstance(MappedClasses.lG)) return null;
        return RotationUtil.n(new EntityOtherPlayerMP(target.getObject())) ? target : null;
    }

    private boolean isOriginalTargetUnderCrosshair() {
        RayTraceResult hit = RotationManager.INSTANCE.getExtendedReachRayTrace();
        return this.targetObject != null && hit != null && hit.isNotNull() && hit.isEntityHit()
                && hit.getEntity().isNotNull() && hit.getEntity().getObject() == this.targetObject;
    }

    public boolean hasAxeInHotbar() {
        EntityPlayerSP player = Minecraft.thePlayer();
        return player.isNotNull() && this.findAxeSlot(player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6()) >= 0;
    }

    private int findAxeSlot(InventoryPlayer inventory) {
        for (int slot = 0; slot < 9; ++slot) {
            if (this.isAxe(inventory.c(slot))) return slot;
        }
        return -1;
    }

    private boolean isAxe(ItemStack stack) {
        return stack != null && stack.isNotNull() && stack.getItem().isNotNull()
                && ItemStackScoreUtil.T(stack.getItem());
    }

    private int getTickValue(NumberValue value) {
        return Math.max(0, value.getValue().intValue());
    }

    private void resetState(EntityPlayerSP player, boolean restoreSlot) {
        boolean release = this.attackGate.cancel();
        AttackKeyController.cancelTrackedSyntheticAttacks(this);
        if (release) AttackKeyController.releaseTrackedAttackKey();
        if (restoreSlot && this.originalSlot >= 0 && player != null && player.isNotNull()
                && player.getObject() == this.playerObject) {
            InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
            if (inventory.v() == this.axeSlot && inventory.v() != this.originalSlot) inventory.g(this.originalSlot);
        }
        this.originalSlot = -1;
        this.axeSlot = -1;
        this.playerObject = null;
        this.worldObject = null;
        this.targetObject = null;
        this.axeStackObject = null;
        this.ticksRemaining = 0;
        this.waitTicks = 0;
        this.secondAttack = false;
        this.expectedTrackedClick = false;
        this.state = SwapState.IDLE;
        CombatSwapCoordinator.release(this);
    }

    private enum SwapState {
        IDLE,
        WAITING_TO_ATTACK,
        REQUEST_PENDING,
        WAITING_FOR_AXE,
        WAITING_TO_SWAP_BACK
    }
}
