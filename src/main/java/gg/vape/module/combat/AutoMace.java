package gg.vape.module.combat;

import gg.vape.Vape;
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
import gg.vape.module.blatant.blockin.BlockPathPlanner;
import gg.vape.module.blatant.blockin.BlockPlacementGraph;
import gg.vape.module.combat.automace.AutoMaceRotationController;
import gg.vape.module.combat.automace.AimSelectionRules;
import gg.vape.module.combat.automace.AutoMaceAttackGate;
import gg.vape.module.control.AttackCancellationAdapter;
import gg.vape.module.control.PhysicalAttackCancellationAdapter;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.module.control.SyntheticAttackCancellationAdapter;
import gg.vape.module.none.ClientSettings;
import gg.vape.wrapper.impl.CPacketHeldItemChange;
import gg.vape.wrapper.impl.EnumHand;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.rotation.RotationControlClaim;
import gg.vape.rotation.RotationManager;
import gg.vape.unmap.ItemLimitData;
import gg.vape.unmap.ModeOption;
import gg.vape.utils.AttackCooldownUtil;
import gg.vape.utils.ItemStackScoreUtil;
import gg.vape.utils.RotationUtil;
import gg.vape.value.BooleanValue;
import gg.vape.value.EntityTargetFilterValue;
import gg.vape.value.LimitValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.value.RandomValue;
import gg.vape.wrapper.impl.AxisAlignedBB;
import gg.vape.wrapper.impl.EnchantmentHelper;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityOtherPlayerMP;
import gg.vape.wrapper.impl.EntityPlayer;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.EnumHand;
import gg.vape.wrapper.impl.InventoryPlayer;
import gg.vape.wrapper.impl.Item;
import gg.vape.wrapper.impl.ItemStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.MonsterAttributesBridge;
import gg.vape.wrapper.impl.RayTraceResult;
import gg.vape.wrapper.impl.RayTraceResult_type;
import gg.vape.wrapper.impl.WorldClient;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class AutoMace extends Mod {
    private static final int MODULE_ID = -16732037;
    /**
     * 滑翔起点到落点可能跨很高落差：20 tick 只能覆盖约 10 格的下落，
     * 高空接近目标时落点预测会全部失败（impactPass=0）。放宽到 40 tick（约 2 秒）。
     */
    /**
     * 1.21.10+/Fabric 上原版 isFallFlying 的映射（以及 InventoryPlayer 护甲槽）不可靠，
     * 下面这些针对 Fabric 的行为只在 Fabric 运行时生效；Forge/NeoForge（含 26.x）沿用改动前的参数，
     * 避免影响本来正常的版本。
     */
    private static final boolean FABRIC_RUNTIME = gg.vape.runtime.NativeBridge.isFabricRuntime();
    private static final int PREDICTION_TICKS = 40;
    private static final int MAX_AIM_IMPACT_TICK = 6;
    private static final int MIN_ELYTRA_IMPACT_TICK = 3;
    /** 落点预测窗口放宽到 40 tick 只用于「找得到落点」，但真正开始卸鞘翅仍要求 20 tick 内命中，
     *  与 26.1.2 的手感保持一致（否则会在过高的位置提前卸下）。 */
    private static final int MAX_ELYTRA_IMPACT_TICK = 20;
    /** 两次换装之间的最小间隔，避免连续切槽刷包被反作弊判定为 BadPacketsA。 */
    private static final long ELYTRA_SWAP_COOLDOWN_MILLIS = 1500L;
    private static final int ELYTRA_EXIT_TIMEOUT_TICKS = 8;
    private static final double REACH_MARGIN = 0.9;

    private static final ModeOption SELECTION_MANUAL = new ModeOption("Manual");
    private static final ModeOption SELECTION_AUTO = new ModeOption("Auto");
    private static final ModeOption TYPE_DENSITY = new ModeOption("Density");
    private static final ModeOption TYPE_BREACH = new ModeOption("Breach");

    public final EntityTargetFilterValue targetFilter = EntityTargetFilterValue.createForModule(this);
    public final ModeValue maceSelection;
    public final ModeValue maceType;
    public final BooleanValue stunSlam;
    public final NumberValue stunSlamChance;
    public final BooleanValue aim;
    public final BooleanValue silentAim;
    public final NumberValue aimRange;
    public final BooleanValue attack;
    public final BooleanValue ignoreRecharge = BooleanValue.create(this, "Ignore recharge", false,
            "Do not wait for weapon recharge. Early hits can deal reduced damage; server cooldowns still apply.");
    public final RandomValue extraDelay;
    public final BooleanValue autoUnequipElytra;
    public final BooleanValue reEquipElytra;
    public final BooleanValue smashOnly;
    public final BooleanValue limitToItems;
    public final LimitValue allowedItems;

    private final AtomicBoolean attackInputSinceTick = new AtomicBoolean();
    private final RotationControlClaim rotationClaim = SharedModuleControlClaims.rotation;
    private AutoMaceRotationController rotationController;
    private BlockPlacementGraph movementSnapshot;
    private Item cachedElytra;

    private final AutoMaceAttackGate attackGate = new AutoMaceAttackGate();
    private int queuedAttackTicks;
    private volatile boolean weaponSwapActive;
    private volatile boolean stunSlamFollowupPending;
    private volatile boolean stunSlamAxeObserved;
    private volatile boolean stunClickRequiresOwner;
    private boolean stunSlamAutomatic;
    private int originalSlot = -1;
    private int weaponSlot = -1;
    private Object weaponPlayerObject;
    private Object weaponWorldObject;
    private int maceSlot = -1;
    private Object stunSlamTargetObject;
    private int originalAttackTick = -1;
    private int weaponSwapTicks;

    private int armorOriginalSlot = -1;
    private int armorTargetSlot = -1;
    private int armorSwapTicks;
    private boolean armorSwapToElytra;
    private boolean swappedItemWasElytra;
    private boolean shouldReequipElytra;
    private boolean sawDownwardMotion;
    private ElytraFlightState elytraFlightState = ElytraFlightState.IDLE;
    private int elytraFlightStateTicks;

    public AutoMace() {
        super("AutoMace", MODULE_ID, Category.COMBAT);
        this.maceSelection = ModeValue.create(this, "Mace selection",
                "Manual uses Mace type. Auto chooses the best mace enchantment for your fall distance and target armor.",
                SELECTION_MANUAL, SELECTION_MANUAL, SELECTION_AUTO);
        this.maceType = ModeValue.create(this, "Mace type",
                "Selects which mace enchantment AutoMace should use. Bind this setting to cycle it in game.",
                TYPE_DENSITY, TYPE_DENSITY, TYPE_BREACH);
        this.stunSlam = BooleanValue.create(this, "Stun slam", false,
                "When holding an axe and attacking a shielded player:\nHits with axe first (breaks shield), then swaps to mace for a follow-up slam");
        this.stunSlamChance = NumberValue.create(this, "Chance", "#", "%", 0.0, 100.0, 100.0, 1.0,
                "Chance that Stun slam will trigger");
        this.aim = BooleanValue.create(this, "Aim", false,
                "Aims at the nearest valid target while falling for a smash attack");
        this.silentAim = BooleanValue.create(this, "Silent aim", false, "Uses Silent Aim system");
        this.aimRange = NumberValue.create(this, "Aim range", "#.#", "", 2.0, 6.0, 10.0, 0.1,
                "Maximum horizontal distance to search for targets");
        this.attack = BooleanValue.create(this, "Attack", false, "Automatically attacks valid mace targets");
        this.extraDelay = RandomValue.createWithDescription(this, "Extra delay", "#", "ticks",
                -20.0, 0.0, 0.0, 20.0, 0.1,
                "Extra delay after attack cooldown(in ticks)\nNegative values will attack before cooldown is complete");
        this.autoUnequipElytra = BooleanValue.create(this, "Auto unequip Elytra", false,
                "Equips a hotbar chestplate when your predicted fall can reach a mace target");
        this.reEquipElytra = BooleanValue.create(this, "Re-equip Elytra", false,
                "Puts the Elytra back on after upward mace bounce movement is detected");
        this.smashOnly = BooleanValue.create(this, "Smash only", true, "Only swap to mace if will smash");
        this.limitToItems = BooleanValue.create(this, "Limit to items", false);
        this.allowedItems = LimitValue.create(this, "am-alloweditems", "Allowed Items",
                LimitValue.ALLOW_LIST_COLOR, Arrays.asList(new ItemLimitData("swords")));

        this.addValue(this.targetFilter, this.aim, this.silentAim, this.aimRange, this.attack, this.ignoreRecharge, this.extraDelay,
                this.autoUnequipElytra, this.reEquipElytra, this.smashOnly, this.maceSelection, this.maceType,
                this.stunSlam, this.stunSlamChance, this.limitToItems, this.allowedItems);
        this.aim.addDependentValues(this.silentAim, this.aimRange);
        this.attack.addDependentValues(this.extraDelay);
        this.autoUnequipElytra.addDependentValues(this.reEquipElytra);
        this.maceSelection.addModeDependentValues(SELECTION_MANUAL, this.maceType);
        this.stunSlam.addDependentValues(this.stunSlamChance);
        this.limitToItems.addDependentValues(this.allowedItems);
        this.rotationClaim.setPriority(this, 5);
    }

    @Override
    public String getSimpleSuffix() {
        return this.isAutomaticSelection()
                ? this.maceSelection.getValue().toString()
                : this.maceType.getValue().toString();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onKeyPress(EventKeyPress event) {
        if (event.isKeybinding(Minecraft.gameSettings().F()) && event.isDown() && !event.isCanceled()) {
            this.attackInputSinceTick.set(true);
            this.handleAttack(new PhysicalAttackCancellationAdapter(event), false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMouseButton(EventMouseButton event) {
        if (event.isKeybinding(Minecraft.gameSettings().F()) && event.isDown() && !event.isCanceled()) {
            this.attackInputSinceTick.set(true);
            this.handleAttack(new PhysicalAttackCancellationAdapter(event), false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSyntheticAttack(SyntheticAttackRequestEvent event) {
        Mod source = event.getSource();
        if (source == this || source instanceof HitSwap || source instanceof ShieldBreaker) {
            return;
        }
        if (!event.isCanceled()) {
            this.attackInputSinceTick.set(true);
            this.handleAttack(new SyntheticAttackCancellationAdapter(event), false);
        }
    }

    private boolean isStunClickValid() {
        if (!this.weaponSwapActive || this.stunSlamTargetObject == null
                || !CombatSwapCoordinator.isOwner(this)) return false;
        EntityPlayerSP player = Minecraft.thePlayer();
        WorldClient world = Minecraft.theWorld();
        boolean invalid = !this.isEnabled() || !this.stunSlam.getEffectiveValue().booleanValue()
                || player.isNull() || world.isNull() || player.getObject() != this.weaponPlayerObject
                || world.getObject() != this.weaponWorldObject || Minecraft.currentScreen().isNotNull()
                || !ClientSettings.INSTANCE.isInputEnabled()
                || !InputEventDispatcher.getInstance().getFocusState().isFocused()
                || player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().v() != this.weaponSlot
                || !this.isCrosshairTarget(this.stunSlamTargetObject)
                || this.attackGate.isPending() || this.attackGate.isRejected()
                || this.stunSlamAutomatic && (!this.attack.getEffectiveValue().booleanValue() || !this.isFalling(player))
                || (this.stunSlamFollowupPending ? !this.isHoldingAxe(player)
                    : !this.isValidMaceSlot(player, this.weaponSlot)
                      || this.smashOnly.getEffectiveValue().booleanValue() && !RotationUtil.u(player));
        return !invalid;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClickMouse(EventClickMouse event) {
        if (!this.weaponSwapActive || this.stunSlamTargetObject == null
                || !CombatSwapCoordinator.isOwner(this)) return;
        if (!this.isStunClickValid()) {
            event.setCancelled(true);
            this.abortWeaponSwap(Minecraft.thePlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPostAttack(EventPostAttack event) {
        if (!this.weaponSwapActive || this.stunSlamTargetObject == null
                || !AttackClickContext.isClickControllerAttack() || this.attackGate.isPending()
                || this.stunClickRequiresOwner && !AttackClickContext.isOwnedClick(this)
                || event.getTarget().isNull() || event.getTarget().getObject() != this.stunSlamTargetObject) {
            return;
        }
        EntityPlayerSP player = Minecraft.thePlayer();
        if (!this.stunSlamFollowupPending) {
            // The mace controller call has finished. Restore immediately, not
            // merely because the key was accepted or an arbitrary tick elapsed.
            this.abortWeaponSwap(player);
            return;
        }
        if (this.stunSlamAxeObserved) return;
        WorldClient world = Minecraft.theWorld();
        if (!this.isEnabled() || !this.stunSlam.getEffectiveValue().booleanValue()
                || player.isNull() || player.getObject() != this.weaponPlayerObject || world.isNull()
                || world.getObject() != this.weaponWorldObject || Minecraft.currentScreen().isNotNull()
                || !ClientSettings.INSTANCE.isInputEnabled()
                || !InputEventDispatcher.getInstance().getFocusState().isFocused()
                || player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().v() != this.weaponSlot
                || !this.isHoldingAxe(player) || !this.isCrosshairTarget(this.stunSlamTargetObject)
                || this.stunSlamAutomatic && (!this.attack.getEffectiveValue().booleanValue() || !this.isFalling(player))) {
            this.abortWeaponSwap(player);
            return;
        }
        // A completed local axe call is not proof of a server-side shield
        // break. It does let us queue the revalidated mace click immediately;
        // Minecraft's attack-key loop may consume it in this same game tick.
        if (this.attackGate.takeRelease()) AttackKeyController.releaseTrackedAttackKey();
        if (this.attackGate.takeOutcome() < 0) {
            this.abortWeaponSwap(player);
            return;
        }
        this.originalAttackTick = player.l();
        this.stunSlamAxeObserved = true;
        this.completeStunSlamFollowup(player);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTick(EventPreTick event) {
        EntityPlayerSP player = event.getThePlayer();
        WorldClient world = event.getWorld();
        boolean otherAttackInput = this.attackInputSinceTick.getAndSet(false);
        boolean releasedAttackThisTick = this.attackGate.takeRelease();
        if (releasedAttackThisTick) AttackKeyController.releaseTrackedAttackKey();
        int attackOutcome = this.attackGate.takeOutcome();
        if (player.isNull() || world.isNull() || Minecraft.currentScreen().isNotNull()
                || !ClientSettings.INSTANCE.isInputEnabled()
                || !InputEventDispatcher.getInstance().getFocusState().isFocused()) {
            this.abortWeaponSwap(player);
            this.releaseRotation();
            return;
        }
        if (attackOutcome < 0) {
            this.abortWeaponSwap(player);
            return;
        }
        if (this.weaponSwapActive && (player.getObject() != this.weaponPlayerObject
                || world.getObject() != this.weaponWorldObject
                || player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().v() != this.weaponSlot
                || this.stunSlamFollowupPending && (!this.stunSlam.getEffectiveValue().booleanValue()
                    || !this.isHoldingAxe(player)
                    || this.stunSlamAutomatic && (!this.attack.getEffectiveValue().booleanValue()
                        || !this.isFalling(player))))) {
            this.abortWeaponSwap(player);
            return;
        }
        if (this.attackGate.isPending()) {
            // A stalled executor must not keep a swapped weapon indefinitely.
            if (++this.queuedAttackTicks > 4) {
                this.abortWeaponSwap(player);
            }
            return;
        }
        this.queuedAttackTicks = 0;

        this.movementSnapshot = new BlockPlacementGraph(player);
        boolean elytraBusy = this.updateElytraState(player, world);
        if (elytraBusy) {
            this.releaseRotation();
        } else {
            this.updateAim(player, world);
        }

        if (this.weaponSwapActive && this.stunSlamFollowupPending) {
            // Never issue the slam merely because a tick passed; wait for
            // the local axe attack event, then abandon a stalled sequence.
            if (AutoMaceAttackGate.followupExpired(this.stunSlamAxeObserved, player.l(), this.originalAttackTick)) {
                this.abortWeaponSwap(player);
                return;
            }
            if (!this.stunSlamAxeObserved) return;
            if (!this.isCrosshairTarget(this.stunSlamTargetObject)) {
                this.abortWeaponSwap(player);
                return;
            }
            this.completeStunSlamFollowup(player);
            return;
        }

        if (this.weaponSwapActive && this.stunSlamTargetObject != null) {
            // A pressed mace key is still pending until the local controller
            // attack runs. Bound the wait in case the click is canceled/missed.
            if (++this.weaponSwapTicks > 6) this.abortWeaponSwap(player);
            return;
        }
        if (this.weaponSwapActive && this.weaponSwapTicks++ > 1) {
            this.abortWeaponSwap(player);
        }

        // Do not enqueue a second automatic click in the same input cycle as
        // another attack, but do not impose an extra millisecond cooldown.
        if (!otherAttackInput && !releasedAttackThisTick && !elytraBusy) {
            this.updateAutoAttack(player);
        }
    }

    private void handleAttack(AttackCancellationAdapter cancellation, boolean automatic) {
        if (this.weaponSwapActive) {
            if (CombatSwapCoordinator.isOwner(this)) cancellation.setCancelled(true);
            return;
        }
        if (!this.isEnabled() || CombatSwapCoordinator.isOwnedByOther(this)
                || this.attackGate.isBusy() || !this.canOperate()) return;
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.isNull() || player.Y$src$Z$154rldp() || player.l$src$Z$1io4duf()) {
            return;
        }
        EntityLivingBase target = this.getCrosshairTarget();
        if (target == null) {
            return;
        }
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        if (this.shouldStunSlam(target)) {
            int selectedMaceSlot = this.findBestMaceSlot(target, false);
            if (selectedMaceSlot < 0) {
                return;
            }
            if (this.isHoldingAxe(player)) {
                if (CombatSwapCoordinator.tryAcquire(this)) {
                    this.beginStunSlam(player, selectedMaceSlot, target.getObject(), automatic);
                }
                return;
            }
            int axeSlot = this.findAxeSlot(inventory);
            if (axeSlot >= 0) {
                if (!CombatSwapCoordinator.tryAcquire(this)) return;
                cancellation.setCancelled(true);
                this.originalSlot = inventory.v();
                inventory.g(axeSlot);
                this.weaponSlot = axeSlot;
                this.weaponPlayerObject = player.getObject();
                this.weaponWorldObject = Minecraft.theWorld().getObject();
                this.maceSlot = selectedMaceSlot;
                this.originalAttackTick = player.l();
                this.stunSlamTargetObject = target.getObject();
                this.stunSlamAutomatic = automatic;
                this.stunSlamAxeObserved = false;
                this.stunClickRequiresOwner = true;
                this.stunSlamFollowupPending = true;
                this.weaponSwapTicks = 0;
                this.weaponSwapActive = true;
                AttackKeyController.releaseTrackedAttackKey();
                if (!this.requestSyntheticAttack(true, automatic)) this.abortWeaponSwap(player);
                return;
            }
        }

        int selectedMaceSlot = this.findBestMaceSlot(target, true);
        if (selectedMaceSlot < 0 || !CombatSwapCoordinator.tryAcquire(this)) {
            return;
        }
        this.originalSlot = inventory.v();
        inventory.g(selectedMaceSlot);
        this.weaponSlot = selectedMaceSlot;
        this.weaponPlayerObject = player.getObject();
        this.weaponWorldObject = Minecraft.theWorld().getObject();
        this.weaponSwapTicks = 0;
        this.weaponSwapActive = true;
    }

    private void beginStunSlam(EntityPlayerSP player, int selectedMaceSlot, Object target, boolean automatic) {
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        this.originalSlot = inventory.v();
        this.weaponSlot = this.originalSlot;
        this.weaponPlayerObject = player.getObject();
        this.weaponWorldObject = Minecraft.theWorld().getObject();
        this.maceSlot = selectedMaceSlot;
        this.originalAttackTick = player.l();
        this.stunSlamTargetObject = target;
        this.stunSlamAutomatic = automatic;
        this.stunSlamAxeObserved = false;
        // With a held axe a manual/synthetic input remains untouched. The
        // automatic path queues its own tracked first click immediately after.
        this.stunClickRequiresOwner = automatic;
        this.stunSlamFollowupPending = true;
        this.weaponSwapTicks = 0;
        this.weaponSwapActive = true;
    }

    private void completeStunSlamFollowup(EntityPlayerSP player) {
        if (player.isNull() || !this.isValidMaceSlot(player, this.maceSlot)
                || this.smashOnly.getEffectiveValue().booleanValue() && !RotationUtil.u(player)
                || !this.isCrosshairTarget(this.stunSlamTargetObject)) {
            this.abortWeaponSwap(player);
            return;
        }
        player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().g(this.maceSlot);
        this.weaponSlot = this.maceSlot;
        this.stunClickRequiresOwner = true;
        AttackKeyController.releaseTrackedAttackKey();
        this.stunSlamFollowupPending = false;
        if (!this.requestSyntheticAttack(true, this.stunSlamAutomatic)) {
            this.abortWeaponSwap(player);
            return;
        }
        this.weaponSwapTicks = 0;
        this.maceSlot = -1;
        this.originalAttackTick = -1;
        // Keep the target until restoration so the queued mace click can be
        // checked again when Minecraft actually consumes it.
    }

    private boolean isValidMaceSlot(EntityPlayerSP player, int slot) {
        if (slot < 0 || slot >= 9) {
            return false;
        }
        return this.isMace(player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().c(slot));
    }

    private void updateAutoAttack(EntityPlayerSP player) {
        if (!this.attack.getEffectiveValue().booleanValue() || this.weaponSwapActive || this.attackGate.isBusy()
                || CombatSwapCoordinator.isOwnedByOther(this)
                || player.l$src$Z$1io4duf() || player.Y$src$Z$154rldp() || !this.canUseAttackInput()
                || !this.isFalling(player)) {
            return;
        }

        EntityLivingBase target = this.getCrosshairTarget();
        if (target == null || !this.isAutoAttackReady(player, target,
                (float)(-this.extraDelay.getRandomValue()))) {
            return;
        }

        boolean heldMaceReady = this.isHeldMaceReady(player, target);
        boolean alternateMaceReady = this.findBestMaceSlot(target, true) >= 0;
        boolean stunSlamReady = this.stunSlam.getEffectiveValue().booleanValue()
                && this.findBestMaceSlot(target, false) >= 0
                && this.findAxeSlot(player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6()) >= 0;
        if (!heldMaceReady && !alternateMaceReady && !stunSlamReady) {
            return;
        }

        final boolean[] cancelled = new boolean[1];
        this.handleAttack(value -> cancelled[0] = value, true);
        if (!cancelled[0] && (heldMaceReady || alternateMaceReady || this.stunSlamFollowupPending)) {
            if (this.weaponSwapActive) AttackKeyController.releaseTrackedAttackKey();
            else AttackKeyController.releaseAttackKey();
            // An AutoMace-owned slot swap must not be re-swapped by HitSwap
            // or ShieldBreaker while its synthetic action is dispatched.
            if (!this.requestSyntheticAttack(this.weaponSwapActive, true)
                    && this.weaponSwapActive) this.abortWeaponSwap(player);
        }
    }

    private boolean isAutoAttackReady(EntityPlayerSP player, EntityLivingBase target, float cooldownOffset) {
        if (this.ignoreRecharge.getEffectiveValue()) return true;
        if (RotationUtil.u(player)
                && (this.findBestMaceSlot(target, true) >= 0 || this.isHeldMaceReady(player, target))) {
            return true;
        }
        return AttackCooldownUtil.isAttackReady(cooldownOffset);
    }

    private void updateAim(EntityPlayerSP player, WorldClient world) {
        if (!this.aim.getEffectiveValue().booleanValue() || world.isNull() || this.movementSnapshot == null
                || !this.canOperate() || player.b$src$Z$fqlxe4() || player.Y$src$Z$154rldp()
                || player.f$src$Z$fst3rk() || player.h$src$Z$ftwoya() || player.S$src$Z$151gttj()
                || player.C$src$Lgg_vape_wrapper_impl_ModelPlayer_$19uhx86().isFlying()
                || !this.hasMaceInHotbar()) {
            this.releaseRotation();
            return;
        }

        double reach = this.getMaceReach();
        AimSelection selection = this.findReachableAimTarget(player, world, reach);
        if (selection == null) {
            this.releaseRotation();
            return;
        }
        EntityLivingBase target = selection.target;
        ImpactPrediction prediction = selection.prediction;
        boolean directlyReachable = selection.directlyReachable;

        if (this.rotationClaim.isBlockedFor(this)) {
            this.releaseRotation();
            return;
        }
        boolean silent = this.silentAim.getEffectiveValue().booleanValue();
        // The controller's mode is fixed at construction. Release and recreate
        // it when the setting changes, rather than retaining the previous mode.
        if (this.rotationController != null && this.rotationController.isSilent() != silent) {
            this.releaseRotation();
        }
        if (!this.rotationClaim.isOwnedBy(this) && !this.rotationClaim.acquire(this, silent)) {
            return;
        }
        if (this.rotationController == null
                || RotationManager.INSTANCE.getActiveController() != this.rotationController) {
            this.rotationController = new AutoMaceRotationController(silent);
            this.rotationController.setRetainAfterCompletion(true);
            RotationManager.INSTANCE.setController(this.rotationController);
        }
        this.rotationController.setTargetEntity(target);
        this.rotationController.setRenderLineWidth(reach);
        this.rotationController.setPrediction(prediction.valid, prediction.tick,
                prediction.sourceX, prediction.sourceY, prediction.sourceZ,
                prediction.aimX, prediction.aimY, prediction.aimZ, directlyReachable);
    }

    private List<FallSample> simulateTrajectory(EntityPlayerSP player, WorldClient world,
                                                boolean startsFallFlying, int glideTicks) {
        List<FallSample> samples = new ArrayList<FallSample>();
        if (this.movementSnapshot == null) {
            return samples;
        }
        BlockPathPlanner simulation = new BlockPathPlanner(player, player, world, this.movementSnapshot);
        simulation.applySnapshot(this.movementSnapshot);
        simulation.restoreSnapshotInput();
        EntityPlayer simulatedPlayer = simulation.getSimulatedPlayer();
        float fallDistance = player.getFallDistance();
        double previousY = simulatedPlayer.N();
        boolean glideEnded = !startsFallFlying;
        for (int tick = 1; tick <= predictionTicks(); ++tick) {
            if (!glideEnded && simulatedPlayer.Y$src$Z$154rldp()) {
                if (simulatedPlayer.q() > -0.5 && fallDistance > 1.0f) {
                    fallDistance = 1.0f;
                }
                if (tick > glideTicks) {
                    simulatedPlayer.k(7, false);
                    glideEnded = true;
                }
            }
            simulation.simulateTick();
            double currentY = simulatedPlayer.N();
            double verticalDelta = currentY - previousY;
            if (verticalDelta < 0.0) {
                fallDistance += (float)(-verticalDelta);
            }
            previousY = currentY;
            FallSample sample = new FallSample(tick, simulatedPlayer.z(), currentY + simulatedPlayer.X(),
                    simulatedPlayer.h(), fallDistance, simulatedPlayer.b$src$Z$fqlxe4(),
                    simulatedPlayer.Y$src$Z$154rldp());
            samples.add(sample);
            if (sample.onGround) {
                break;
            }
        }
        return samples;
    }

    private ImpactPrediction findImpact(List<FallSample> samples, EntityLivingBase target, double reach) {
        ImpactPrediction result = new ImpactPrediction();
        AxisAlignedBB bounds = target.u$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$kogbsu();
        double motionX = target.t();
        double motionY = target.q();
        double motionZ = target.T();
        boolean targetOnGround = target.b$src$Z$fqlxe4();
        for (FallSample sample : samples) {
            double horizontalTicks = Math.min(sample.tick, 5);
            double offsetX = motionX * horizontalTicks;
            double offsetZ = motionZ * horizontalTicks;
            double offsetY = targetOnGround ? 0.0 : motionY * Math.min(sample.tick, 3);
            double distance = distanceToTarget(sample.x, sample.y, sample.z, target, offsetX, offsetY, offsetZ);
            if (sample.onGround || sample.fallFlying || distance > reach * REACH_MARGIN
                    || sample.fallDistance <= 1.5f) {
                continue;
            }
            result.valid = true;
            result.tick = sample.tick;
            result.sourceX = sample.x;
            result.sourceY = sample.y;
            result.sourceZ = sample.z;
            double minY = bounds.getMinY() + offsetY;
            double maxY = bounds.getMaxY() + offsetY;
            result.aimX = (bounds.getMinX() + bounds.getMaxX()) * 0.5 + offsetX;
            result.aimY = minY + (maxY - minY) * 0.75;
            result.aimZ = (bounds.getMinZ() + bounds.getMaxZ()) * 0.5 + offsetZ;
            break;
        }
        return result;
    }

    private long lastElytraSwapMillis;
    private int elytraBlockerLogTicks;
    private int elytraBlockerLogTicksTarget;

/**
     * 1.21.11 Fabric 上isFallFlying 的映射会偶发/持续返回 false（玩家实际滑翔时日志里 flying 仍为 false），
     * 导致卸下/重新装备鞘翅完全失效。这里在映射为 false 时用「穿着鞘翅 + 空中 + 已下落一段距离」兜底。
     */
    private boolean isElytraGliding(EntityPlayerSP player) {
        if (player.Y$src$Z$154rldp()) {
            return true;
        }
        if (!FABRIC_RUNTIME || !ForgeVersion.MC_1_21_10.d()
                || player.h$src$Z$ftwoya() || !this.isElytraEquipped(player)) {
            return false;
        }
        // 1.21.11 专用：原版滑翔时每 tick 会把 fallDistance 重置为 1.0F，而自由落体会持续累积。
        // 因此用「下落距离没有继续累积」判断是否真的滑翔：只是穿着鞘翅往下掉时不应进入
        // 换甲流程，应直接当普通攻击处理。（26.x 的 fallDistance 语义不同，保持旧的宽松判定，
        // 否则 26.1.2 会几乎不再卸/装鞘翅。）
        if (ForgeVersion.MC_1_21_11.d() && !ForgeVersion.MC_26_1.d()) {
            return player.getFallDistance() <= 1.15f;
        }
        return player.getFallDistance() > 1.0f || player.q() < -0.2;
    }

    private boolean isElytraEquipped(EntityPlayerSP player) {
        // 1.21.6+ 上 InventoryPlayer.i() 走 InventoryListBridge.armor() + getStackInSlot(index)，
        // 在 1.21.11 Fabric 上索引取到的是热栏物品（日志 armor=烟花火箭/重锤/风弹/末影珍珠），
        // 恒判不到鞘翅。改用实体护甲槽列表（1.21.6+ 走 getEquipment 迭代器）。
        try {
            ArrayList<ItemStack> arrayList = new gg.vape.wrapper.impl.EntityLiving(player.getObject())
                    .I$src$Ljava_util_ArrayList_$15zosdi();
            for (ItemStack itemStack : arrayList) {
                if (itemStack != null && this.isElytra(itemStack)) {
                    return true;
                }
            }
        } catch (Throwable throwable) {
            // 映射缺失时退回旧路径。
        }
        try {
            Object[] objectArray = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().i();
            for (Object object : objectArray) {
                if (object != null && this.isElytra(new ItemStack(object))) {
                    return true;
                }
            }
        } catch (Throwable throwable) {
            // 两条路径都不可用时按未穿着处理。
        }
        return false;
    }

    private static int predictionTicks() {
        return FABRIC_RUNTIME ? PREDICTION_TICKS : 20;
    }

    private static int maxElytraImpactTick() {
        return FABRIC_RUNTIME ? MAX_ELYTRA_IMPACT_TICK : Integer.MAX_VALUE;
    }

    private static long elytraSwapCooldownMillis() {
        return FABRIC_RUNTIME ? ELYTRA_SWAP_COOLDOWN_MILLIS : 0L;
    }

    private boolean updateElytraState(EntityPlayerSP player, WorldClient world) {
        if (!this.autoUnequipElytra.getEffectiveValue().booleanValue()) {
            this.restoreArmorSlot(player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6());
            this.resetElytraFlightState(true);
            return this.isElytraGliding(player);
        }

        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        if (this.isArmorSwapActive(false)) {
            return this.updateElytraUnequipSwap(player, inventory);
        }
        if (this.isArmorSwapActive(true)) {
            this.updateElytraReequipSwap(player, inventory);
            return this.isElytraGliding(player);
        }

        if (!this.isElytraGliding(player)) {
            this.updateBounceReequip(player);
            this.resetElytraFlightState(false);
            return false;
        }
        if (this.elytraFlightState == ElytraFlightState.WAITING_FOR_GLIDE_END) {
            if (++this.elytraFlightStateTicks > ELYTRA_EXIT_TIMEOUT_TICKS) {
                this.elytraFlightState = ElytraFlightState.ABORTED_THIS_FLIGHT;
            }
            return true;
        }
        StringBuilder blockers = new StringBuilder();
        if (this.elytraFlightState == ElytraFlightState.ABORTED_THIS_FLIGHT) blockers.append("aborted ");
        if (world.isNull()) blockers.append("worldNull ");
        if (this.movementSnapshot == null) blockers.append("noSnapshot ");
        if (this.weaponSwapActive) blockers.append("weaponSwap ");
        if (this.attackGate.isBusy()) blockers.append("attackPending ");
        if (player.l$src$Z$1io4duf()) blockers.append("usingItem ");
        if (player.b$src$Z$fqlxe4()) blockers.append("sprint ");
        if (player.f$src$Z$fst3rk()) blockers.append("fst3rk ");
        if (player.h$src$Z$ftwoya()) blockers.append("onGround ");
        if (player.S$src$Z$151gttj()) blockers.append("swim ");
        if (player.C$src$Lgg_vape_wrapper_impl_ModelPlayer_$19uhx86().isFlying()) blockers.append("modelFlying ");
        if (!this.canOperate()) blockers.append("cannotOperate ");
        if (!ClientSettings.INSTANCE.isInputEnabled()) blockers.append("inputDisabled ");
        if (!this.hasMaceInHotbar()) blockers.append("noMace ");
        if (blockers.length() > 0) {
            if (--this.elytraBlockerLogTicks <= 0) {
                this.elytraBlockerLogTicks = 10;
            }
            return true;
        }

        int chestplateSlot = this.findBestChestplateSlot(inventory);
        if (chestplateSlot < 0 || SharedModuleControlClaims.rightClickUse.isClaimed()) {
            return true;
        }
        ElytraTarget target = this.findElytraTarget(player, world, this.getMaceReach());
        if (target == null) {
            if (--this.elytraBlockerLogTicksTarget <= 0) {
                this.elytraBlockerLogTicksTarget = 10;
            }
            return true;
        }
        long now = System.currentTimeMillis();
        if (now - this.lastElytraSwapMillis < elytraSwapCooldownMillis()) {
            return true;
        }
        this.lastElytraSwapMillis = now;
        this.armorOriginalSlot = inventory.v();
        this.armorTargetSlot = chestplateSlot;
        this.armorSwapToElytra = false;
        this.armorSwapTicks = 0;
        this.selectHotbarSlot(player, inventory, chestplateSlot);
        this.swappedItemWasElytra = false;
        return true;
    }

    private boolean updateElytraUnequipSwap(EntityPlayerSP player, InventoryPlayer inventory) {
        if (inventory.v() != this.armorTargetSlot) {
            this.clearArmorSwapState();
            this.elytraFlightState = this.swappedItemWasElytra
                    ? ElytraFlightState.WAITING_FOR_GLIDE_END
                    : ElytraFlightState.ABORTED_THIS_FLIGHT;
            this.elytraFlightStateTicks = 0;
            return this.isElytraGliding(player);
        }
        if (!this.isElytraGliding(player) && this.armorSwapTicks < 2) {
            this.restoreArmorSlot(inventory);
            this.resetElytraFlightState(false);
            return false;
        }
        int ticks = this.armorSwapTicks + 1;
        if (ticks == 2) {
            if (player.l$src$Z$1io4duf() || SharedModuleControlClaims.rightClickUse.isClaimed()) {
                return true;
            }
            this.selectHotbarSlot(player, inventory, this.armorTargetSlot);
            this.sawDownwardMotion = false;
        } else if (ticks == 3) {
            this.sendEquipUse(player, inventory, this.armorTargetSlot);
        }
        this.armorSwapTicks = ticks;
        if (this.armorSwapTicks < 5) {
            return true;
        }
        // 装备结果是服务端权威的，等 2 tick 再确认（本地槽位此时应已变成被换下的鞘翅）。
        this.swappedItemWasElytra = this.isElytra(inventory.c(this.armorTargetSlot));
        this.shouldReequipElytra = this.swappedItemWasElytra
                && this.reEquipElytra.getEffectiveValue().booleanValue();
        this.restoreArmorSlot(inventory);
        this.elytraFlightState = this.swappedItemWasElytra
                ? ElytraFlightState.WAITING_FOR_GLIDE_END
                : ElytraFlightState.ABORTED_THIS_FLIGHT;
        this.elytraFlightStateTicks = 0;
        if (!this.isElytraGliding(player)) {
            this.resetElytraFlightState(false);
            return false;
        }
        return true;
    }

    private void updateElytraReequipSwap(EntityPlayerSP player, InventoryPlayer inventory) {
        if (inventory.v() != this.armorTargetSlot) {
            this.clearArmorSwapState();
            this.shouldReequipElytra = false;
            this.sawDownwardMotion = false;
            return;
        }
        int ticks = this.armorSwapTicks + 1;
        if (ticks == 2) {
            if (player.l$src$Z$1io4duf() || SharedModuleControlClaims.rightClickUse.isClaimed()) {
                return;
            }
            this.selectHotbarSlot(player, inventory, this.armorTargetSlot);
        } else if (ticks == 3) {
            this.sendEquipUse(player, inventory, this.armorTargetSlot);
        }
        this.armorSwapTicks = ticks;
        if (this.armorSwapTicks < 5) {
            return;
        }
        this.restoreArmorSlot(inventory);
        this.shouldReequipElytra = false;
        this.sawDownwardMotion = false;
    }

    private void updateBounceReequip(EntityPlayerSP player) {
        if (!this.shouldReequipElytra) {
            return;
        }
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        if (!this.reEquipElytra.getEffectiveValue().booleanValue()) {
            this.restoreArmorSlot(inventory);
            this.shouldReequipElytra = false;
            this.sawDownwardMotion = false;
            return;
        }
        if (this.isArmorSwapActive(true)) {
            this.updateElytraReequipSwap(player, inventory);
            return;
        }
        double verticalMotion = player.N() - player.W();
        if (verticalMotion < -0.05) {
            this.sawDownwardMotion = true;
        }
        if (!this.sawDownwardMotion || verticalMotion <= 0.05 || this.weaponSwapActive
                || this.attackGate.isBusy() || player.l$src$Z$1io4duf()
                || SharedModuleControlClaims.rightClickUse.isClaimed()) {
            return;
        }
        int elytraSlot = this.findElytraSlot(inventory);
        if (elytraSlot < 0) {
            this.shouldReequipElytra = false;
            return;
        }
        this.armorOriginalSlot = inventory.v();
        this.armorTargetSlot = elytraSlot;
        this.armorSwapToElytra = true;
        this.armorSwapTicks = 0;
        this.selectHotbarSlot(player, inventory, elytraSlot);
    }

    private ElytraTarget findElytraTarget(EntityPlayerSP player, WorldClient world, double reach) {
        List<FallSample> immediateExit = this.simulateTrajectory(player, world, true, 0);
        List<FallSample> delayedExit = this.simulateTrajectory(player, world, true, 1);
        if (immediateExit.isEmpty() || delayedExit.isEmpty()) {
            return null;
        }
        int candidates = 0;
        int rangePass = 0;
        int impactPass = 0;
        ElytraTarget best = null;
        double horizontalRange = this.aimRange.getValue();
        for (Object entityObject : new ArrayList<Object>(world.z())) {
            Entity entity = new Entity(entityObject);
            if (!entity.isInstance(MappedClasses.zm)) {
                continue;
            }
            EntityLivingBase target = new EntityLivingBase(entityObject);
            ++candidates;
            if (!this.isValidTarget(player, target)) {
                continue;
            }
            if (!this.isWithinHorizontalRange(immediateExit, target, horizontalRange)
                    && !this.isWithinHorizontalRange(delayedExit, target, horizontalRange)) {
                continue;
            }
            ++rangePass;
            ImpactPrediction immediateImpact = this.findImpact(immediateExit, target, reach);
            ImpactPrediction delayedImpact = this.findImpact(delayedExit, target, reach);
            if (!immediateImpact.valid || !delayedImpact.valid
                    || immediateImpact.tick < MIN_ELYTRA_IMPACT_TICK
                    || delayedImpact.tick < MIN_ELYTRA_IMPACT_TICK
                    || immediateImpact.tick > maxElytraImpactTick()
                    || delayedImpact.tick > maxElytraImpactTick()) {
                continue;
            }
            ++impactPass;
            int impactTick = Math.max(immediateImpact.tick, delayedImpact.tick);
            if (best != null && impactTick >= best.impactTick) {
                continue;
            }
            best = new ElytraTarget(impactTick);
        }
        if (best == null) {
            best = this.findFallbackElytraTarget(player, world, horizontalRange);
            if (best != null) {
            }
        }
        if (best == null) {
        }
        return best;
    }

    /**
     * 落点预测失败（高空、距离远、目标移动快）时的兜底：只要目标在水平范围内、且玩家明显高于目标，
     * 就直接开始卸鞘翅——重锤的实际瞄准由常规 aim 逻辑负责，不需要精确落点预测。
     */
    private ElytraTarget findFallbackElytraTarget(EntityPlayerSP player, WorldClient world, double horizontalRange) {
        double playerY = player.N();
        double bestDistance = Double.MAX_VALUE;
        ElytraTarget best = null;
        for (Object entityObject : new ArrayList<Object>(world.z())) {
            Entity entity = new Entity(entityObject);
            if (!entity.isInstance(MappedClasses.zm)) {
                continue;
            }
            EntityLivingBase target = new EntityLivingBase(entityObject);
            if (!this.isValidTarget(player, target)) {
                continue;
            }
            double deltaX = target.z() - player.z();
            double deltaZ = target.h() - player.h();
            double horizontal = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
            if (horizontal > horizontalRange || horizontal < 1.0) {
                continue;
            }
            if (playerY - target.N() < 2.5) {
                continue;
            }
            if (horizontal < bestDistance) {
                bestDistance = horizontal;
                best = new ElytraTarget(MIN_ELYTRA_IMPACT_TICK);
            }
        }
        return best;
    }

    private boolean isWithinHorizontalRange(List<FallSample> samples, EntityLivingBase target, double range) {
        AxisAlignedBB bounds = target.u$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$kogbsu();
        double motionX = target.t();
        double motionZ = target.T();
        for (FallSample sample : samples) {
            double ticks = Math.min(sample.tick, 5);
            double minX = bounds.getMinX() + motionX * ticks;
            double maxX = bounds.getMaxX() + motionX * ticks;
            double minZ = bounds.getMinZ() + motionZ * ticks;
            double maxZ = bounds.getMaxZ() + motionZ * ticks;
            double closestX = clamp(sample.x, minX, maxX);
            double closestZ = clamp(sample.z, minZ, maxZ);
            double deltaX = sample.x - closestX;
            double deltaZ = sample.z - closestZ;
            if (Math.sqrt(deltaX * deltaX + deltaZ * deltaZ) <= range) {
                return true;
            }
        }
        return false;
    }

    /**
     * 只改客户端热栏选择不会通知服务端，服务端仍按旧槽位处理右键 → 装备/使用无效。
     * 这里本地切槽后补发 C09 手持物品切换包（与 AutoHeal 的做法一致）。
     */
    private void selectHotbarSlot(EntityPlayerSP player, InventoryPlayer inventory, int slot) {
        // 只改客户端选中槽位，C09 交给原版：控制器执行 UseItem 前会 ensureHasSentCarriedItem
        // 自动补发一次；自己再发一遍会让服务端收到重复的手持槽位变化，Grim 会记 BadPacketsA(slot=...)。
        if (inventory.v() != slot) {
            inventory.g(slot);
        }
        if (!FABRIC_RUNTIME) {
            try {
                player.sendQueue().addToSendQueue(CPacketHeldItemChange.create(slot));
            } catch (Throwable throwable) {
                // 旧平台上的行为保持不变：本地切槽后补发一次 C09。
            }
        }
    }

    /**
     * 用控制器 sendUseItem 直接以指定槽位的物品发包（服务端权威），比
     * "切槽 + useItem(空手)" 更可靠，1.21.11 上装备鞘翅/胸甲走这条路径。
     */
    private void useEquipItem(EntityPlayerSP player, InventoryPlayer inventory, int slot) {
        this.selectHotbarSlot(player, inventory, slot);
        this.sendEquipUse(player, inventory, slot);
    }

    /**
     * 只发包使用当前选中槽位的物品，不再切槽——切槽包与使用包拆到相邻两 tick，
     * 避免同一 tick 内「切槽 + 使用」被 Grim 判定为 BadPacketsA。
     */
    private void sendEquipUse(EntityPlayerSP player, InventoryPlayer inventory, int slot) {
        try {
            ItemStack itemStack = inventory.c(slot);
            Minecraft.playerController().sendUseItem(player, player.getWorld(), itemStack);
        } catch (Throwable throwable) {
        }
    }

    private void useSelectedItem() {
        SharedModuleControlClaims.rightClickUse.blockUse();
        try {
            // 1.21.10 起原版把右键拆成 Minecraft.startUseItem → PlayerController.useItem，
            // 26.x 上 startUseItem 的行为已不保证（会静默什么都不做），直接调控制器更可靠。
            if (ForgeVersion.MC_1_21_10.d()) {
                boolean result = Minecraft.playerController().useItem(Minecraft.thePlayer(), EnumHand.mainHand());
            } else {
                Minecraft.F$src$V$aoypvc();
            }
        } catch (Throwable throwable) {
        } finally {
            SharedModuleControlClaims.rightClickUse.clearClaimed();
        }
    }

    private boolean isArmorSwapActive(boolean toElytra) {
        return this.armorTargetSlot >= 0 && this.armorSwapToElytra == toElytra;
    }

    private void restoreArmorSlot(InventoryPlayer inventory) {
        if (this.armorTargetSlot >= 0 && this.armorOriginalSlot >= 0 && inventory.v() == this.armorTargetSlot) {
            this.selectHotbarSlot(Minecraft.thePlayer(), inventory, this.armorOriginalSlot);
        }
        this.clearArmorSwapState();
    }

    private void clearArmorSwapState() {
        this.armorSwapTicks = 0;
        this.armorSwapToElytra = false;
        this.armorTargetSlot = -1;
        this.armorOriginalSlot = -1;
    }

    private void resetElytraFlightState(boolean clearReequip) {
        this.elytraFlightState = ElytraFlightState.IDLE;
        this.elytraFlightStateTicks = 0;
        this.swappedItemWasElytra = false;
        if (clearReequip) {
            this.shouldReequipElytra = false;
            this.sawDownwardMotion = false;
            this.clearArmorSwapState();
        }
    }

    private int findBestChestplateSlot(InventoryPlayer inventory) {
        int bestSlot = -1;
        double bestScore = -1.0;
        for (int slot = 0; slot < 9; ++slot) {
            ItemStack stack = inventory.c(slot);
            if (stack.isNull() || stack.r() || stack.getItem().isNull() || this.isElytra(stack)
                    || ItemStackScoreUtil.t(stack) != 1 || ItemStackScoreUtil.P(stack) <= 0.0) {
                continue;
            }
            double score = ItemStackScoreUtil.L(stack);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private int findElytraSlot(InventoryPlayer inventory) {
        for (int slot = 0; slot < 9; ++slot) {
            if (this.isElytra(inventory.c(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private boolean isElytra(ItemStack stack) {
        if (stack == null || stack.isNull() || stack.getItem().isNull()) {
            return false;
        }
        if (this.cachedElytra == null || this.cachedElytra.isNull()) {
            this.cachedElytra = Item.L("minecraft:elytra");
        }
        return this.cachedElytra != null && this.cachedElytra.isNotNull()
                && stack.getItem().equals(this.cachedElytra);
    }

    private AimSelection findReachableAimTarget(EntityPlayerSP player, WorldClient world, double reach) {
        double range = this.aimRange.getValue();
        double bestDistance = Double.MAX_VALUE;
        AimSelection best = null;
        List<FallSample> samples = null;
        boolean fallingForSmash = RotationUtil.u(player);
        for (Object entityObject : new ArrayList<Object>(world.z())) {
            Entity entity = new Entity(entityObject);
            if (!entity.isInstance(MappedClasses.zm)) {
                continue;
            }
            EntityLivingBase candidate = new EntityLivingBase(entityObject);
            double deltaX = candidate.z() - player.z();
            double deltaZ = candidate.h() - player.h();
            double horizontalDistance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
            double distance = player.getDistanceToEntity(candidate);
            if (!this.isValidTarget(player, candidate) || horizontalDistance > range || distance >= bestDistance) {
                continue;
            }
            // Simulate the player's movement once, then evaluate every nearer
            // valid candidate. An unreachable nearest entity must not mask a
            // slightly farther entity that can actually be hit.
            if (samples == null) {
                samples = this.simulateTrajectory(player, world, false, 0);
            }
            boolean direct = fallingForSmash
                    && distanceToTarget(player.z(), player.N() + player.X(), player.h(), candidate, 0.0, 0.0, 0.0) <= reach;
            ImpactPrediction prediction = this.findImpact(samples, candidate, reach);
            if (!AimSelectionRules.isBetterCandidate(distance, bestDistance, direct,
                    prediction.valid, prediction.tick, MAX_AIM_IMPACT_TICK)) {
                continue;
            }
            best = new AimSelection(candidate, prediction, direct);
            bestDistance = distance;
        }
        return best;
    }

    private boolean isValidTarget(EntityPlayerSP player, EntityLivingBase target) {
        if (target == null || target.isNull() || target.equals(player) || target.C$src$Z$f9kazx()
                || target.w$src$F$15l9epb() <= 0.0f) {
            return false;
        }
        Entity vehicle = player.S$src$Lgg_vape_wrapper_impl_Entity_$dgzs12();
        if (vehicle.isNotNull() && target.equals(vehicle)) {
            return false;
        }
        return this.targetFilter.isValidTarget(target) && target.N() <= player.N() + 1.0;
    }

    private EntityLivingBase getCrosshairTarget() {
        RayTraceResult rayTrace = RotationManager.INSTANCE.getExtendedReachRayTrace();
        if (rayTrace == null || rayTrace.isNull()
                || !rayTrace.getTypeOfHit().equals(RayTraceResult_type.entity())) {
            return null;
        }
        Entity entity = rayTrace.getEntity();
        return this.targetFilter.isValidTarget(entity) ? new EntityLivingBase(entity.getObject()) : null;
    }

    private boolean isCrosshairTarget(Object expectedTarget) {
        EntityLivingBase target = this.getCrosshairTarget();
        return expectedTarget != null && target != null && target.getObject() == expectedTarget;
    }

    private boolean canOperate() {
        if (Minecraft.currentScreen().isNotNull() || Minecraft.theWorld().isNull()
                || !ClientSettings.INSTANCE.isInputEnabled()
                || !InputEventDispatcher.getInstance().getFocusState().isFocused()) {
            return false;
        }
        EntityPlayerSP player = Minecraft.thePlayer();
        return player.isNotNull() && (!this.limitToItems.getEffectiveValue().booleanValue()
                || this.allowedItems.isValid(player.getHeldItemHand(), false));
    }

    private boolean canUseAttackInput() {
        return this.canOperate() && ClientSettings.INSTANCE.isInputEnabled();
    }

    private boolean isFalling(EntityPlayerSP player) {
        return !player.b$src$Z$fqlxe4() && player.N() - player.W() < 0.0;
    }

    private boolean shouldStunSlam(EntityLivingBase target) {
        double chance = this.stunSlamChance.getValue();
        if (!this.stunSlam.getEffectiveValue().booleanValue() || chance <= 0.0
                || chance < 100.0 && chance <= Math.random() * 100.0) {
            return false;
        }
        Entity entity = new Entity(target.getObject());
        if (!entity.isInstance(MappedClasses.lG)) {
            return false;
        }
        EntityOtherPlayerMP targetPlayer = new EntityOtherPlayerMP(entity.getObject());
        EnumHand shieldHand = RotationUtil.q(targetPlayer);
        return shieldHand != null && RotationUtil.f(targetPlayer, shieldHand) >= 5.0f;
    }

    private boolean isHeldMaceReady(EntityPlayerSP player, EntityLivingBase target) {
        return this.scoreMace(player.getHeldItemHand(), this.hasConfiguredMaceInHotbar(), target) >= 0.0;
    }

    private int findBestMaceSlot(EntityLivingBase target, boolean excludeSelected) {
        EntityPlayerSP player = Minecraft.thePlayer();
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        int selectedSlot = inventory.v();
        boolean filterByEnchantment = this.hasConfiguredMaceInHotbar();
        int bestSlot = -1;
        double bestScore = -1.0;
        for (int slot = 0; slot < 9; ++slot) {
            if (excludeSelected && slot == selectedSlot) {
                continue;
            }
            double score = this.scoreMace(inventory.c(slot), filterByEnchantment, target);
            if (score < 0.0 || this.isAutomaticSelection() && score <= bestScore) {
                continue;
            }
            bestSlot = slot;
            bestScore = score;
            if (!this.isAutomaticSelection()) {
                return slot;
            }
        }
        return bestSlot;
    }

    private double scoreMace(ItemStack stack, boolean filterByEnchantment, EntityLivingBase target) {
        if (this.smashOnly.getEffectiveValue().booleanValue() && !RotationUtil.u(Minecraft.thePlayer())
                || !this.isMace(stack)) {
            return -1.0;
        }
        if (!filterByEnchantment) {
            return 0.0;
        }
        int density = EnchantmentHelper.e("density", stack);
        int breach = EnchantmentHelper.e("breach", stack);
        if (this.isAutomaticSelection()) {
            return this.scoreAutomaticMace(density, breach, target);
        }
        if (this.isDensityType() && density > 0) {
            return 0.0;
        }
        if (this.isBreachType() && breach > 0) {
            return 0.0;
        }
        return -1.0;
    }

    private double scoreAutomaticMace(int density, int breach, EntityLivingBase target) {
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.b$src$Z$fqlxe4()) {
            return breach > 0 ? 0.0 : -1.0;
        }
        double score = -1.0;
        if (density > 0) {
            score = this.estimateMaceDamage(player.getFallDistance(), target, density, 0);
        }
        if (breach > 0) {
            score = Math.max(score, this.estimateMaceDamage(player.getFallDistance(), target, 0, breach));
        }
        return score;
    }

    private double estimateMaceDamage(float fallDistance, EntityLivingBase target, int density, int breach) {
        double damage = 6.0 + this.smashBonusDamage(fallDistance) + 0.5 * density * fallDistance;
        if (target == null || target.isNull()) {
            return damage;
        }
        double armor = target.o(MonsterAttributesBridge.L());
        double toughness = target.o(MonsterAttributesBridge.m$src$Lgg_vape_wrapper_impl_Holder_$1lgjxui());
        double effectiveArmor = clamp(armor - damage / (2.0 + toughness / 4.0), armor * 0.2, 20.0);
        double reduction = clamp(effectiveArmor / 25.0 - 0.15 * breach, 0.0, 1.0);
        return damage * (1.0 - reduction);
    }

    private double smashBonusDamage(float fallDistance) {
        if (fallDistance <= 3.0f) {
            return 4.0 * fallDistance;
        }
        if (fallDistance <= 8.0f) {
            return 12.0 + 2.0 * (fallDistance - 3.0f);
        }
        return 22.0 + fallDistance - 8.0f;
    }

    private boolean hasConfiguredMaceInHotbar() {
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.isNull()) {
            return false;
        }
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        for (int slot = 0; slot < 9; ++slot) {
            if (this.isConfiguredMace(inventory.c(slot))) {
                return true;
            }
        }
        return false;
    }

    private boolean isConfiguredMace(ItemStack stack) {
        if (!this.isMace(stack)) {
            return false;
        }
        if (this.isAutomaticSelection()) {
            return EnchantmentHelper.e("density", stack) > 0 || EnchantmentHelper.e("breach", stack) > 0;
        }
        if (this.isDensityType()) {
            return EnchantmentHelper.e("density", stack) > 0;
        }
        return this.isBreachType() && EnchantmentHelper.e("breach", stack) > 0;
    }

    private boolean hasMaceInHotbar() {
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.isNull()) {
            return false;
        }
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        for (int slot = 0; slot < 9; ++slot) {
            if (this.isMace(inventory.c(slot))) {
                return true;
            }
        }
        return false;
    }

    private int findAxeSlot(InventoryPlayer inventory) {
        int selectedSlot = inventory.v();
        for (int slot = 0; slot < 9; ++slot) {
            ItemStack stack = inventory.c(slot);
            if (slot != selectedSlot && this.isAxe(stack)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean isHoldingAxe(EntityPlayerSP player) {
        return player.isNotNull() && this.isAxe(player.getHeldItemHand());
    }

    private boolean isAxe(ItemStack stack) {
        return stack != null && stack.isNotNull() && !stack.r()
                && stack.getItem().isNotNull() && ItemStackScoreUtil.T(stack.getItem());
    }

    private boolean isMace(ItemStack stack) {
        return stack != null && stack.isNotNull() && stack.getItem().isNotNull()
                && stack.getItem().isInstance(MappedClasses.zx);
    }

    private boolean isAutomaticSelection() {
        return this.maceSelection.getValue().toString().equals(SELECTION_AUTO.toString());
    }

    private boolean isDensityType() {
        return this.maceType.getValue().toString().equals(TYPE_DENSITY.toString());
    }

    private boolean isBreachType() {
        return this.maceType.getValue().toString().equals(TYPE_BREACH.toString());
    }

    private double getMaceReach() {
        Reach reach = Vape.INSTANCE.getModManager().getMod(Reach.class);
        return reach == null ? 3.0 : reach.getReachDistance();
    }

    private static double distanceToTarget(double x, double y, double z, EntityLivingBase target,
                                           double offsetX, double offsetY, double offsetZ) {
        AxisAlignedBB bounds = target.u$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$kogbsu();
        double closestX = clamp(x, bounds.getMinX() + offsetX, bounds.getMaxX() + offsetX);
        double closestY = clamp(y, bounds.getMinY() + offsetY, bounds.getMaxY() + offsetY);
        double closestZ = clamp(z, bounds.getMinZ() + offsetZ, bounds.getMaxZ() + offsetZ);
        double deltaX = x - closestX;
        double deltaY = y - closestY;
        double deltaZ = z - closestZ;
        return Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private boolean requestSyntheticAttack(boolean guardOwnedSwap, boolean automatic) {
        EntityPlayerSP player = Minecraft.thePlayer();
        WorldClient world = Minecraft.theWorld();
        EntityLivingBase target = this.getCrosshairTarget();
        if (player.isNull() || world.isNull() || target == null || target.isNull()) return false;
        InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
        final int expectedSlot = inventory.v();
        ItemStack stack = inventory.c(expectedSlot);
        if (stack == null || stack.isNull()) return false;
        final Object expectedPlayer = player.getObject();
        final Object expectedWorld = world.getObject();
        final Object expectedTarget = target.getObject();
        final Object expectedStack = stack.getObject();
        final boolean expectedSwap = this.weaponSwapActive;
        final boolean expectedStunSlam = this.stunSlamFollowupPending;
        if (guardOwnedSwap && !expectedSwap) return false;
        final long ticket = this.attackGate.begin(guardOwnedSwap);
        if (ticket < 0L) return false;
        this.queuedAttackTicks = 0;
        AttackKeyController.requestTrackedSyntheticAttack(this, () -> {
            if (!this.attackGate.isCurrent(ticket) || !this.isEnabled()
                    || Minecraft.currentScreen().isNotNull() || !ClientSettings.INSTANCE.isInputEnabled()
                    || !InputEventDispatcher.getInstance().getFocusState().isFocused()) return false;
            EntityPlayerSP current = Minecraft.thePlayer();
            WorldClient currentWorld = Minecraft.theWorld();
            if (current.isNull() || current.getObject() != expectedPlayer || currentWorld.isNull()
                    || currentWorld.getObject() != expectedWorld
                    || current.l$src$Z$1io4duf() || current.Y$src$Z$154rldp()) return false;
            if (expectedSwap && (!this.weaponSwapActive || this.weaponPlayerObject != expectedPlayer
                    || this.weaponWorldObject != expectedWorld || this.weaponSlot != expectedSlot)) return false;
            InventoryPlayer currentInventory = current.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
            if (currentInventory.v() != expectedSlot) return false;
            ItemStack currentStack = currentInventory.c(expectedSlot);
            if (currentStack == null || currentStack.isNull() || currentStack.getObject() != expectedStack) return false;
            if (expectedStunSlam && !this.stunSlam.getEffectiveValue().booleanValue()) return false;
            if (this.isMace(currentStack) && this.smashOnly.getEffectiveValue().booleanValue()
                    && !RotationUtil.u(current)) return false;
            if (automatic && (!this.attack.getEffectiveValue().booleanValue() || !this.isFalling(current))) return false;
            EntityLivingBase currentTarget = this.getCrosshairTarget();
            return currentTarget != null && currentTarget.getObject() == expectedTarget;
        }, guardOwnedSwap ? () -> {
            if (this.stunSlamTargetObject != null) return this.isStunClickValid();
            EntityPlayerSP current = Minecraft.thePlayer();
            WorldClient currentWorld = Minecraft.theWorld();
            if (!this.isEnabled() || !this.weaponSwapActive || !CombatSwapCoordinator.isOwner(this)
                    || current.isNull() || current.getObject() != expectedPlayer
                    || currentWorld.isNull() || currentWorld.getObject() != expectedWorld
                    || Minecraft.currentScreen().isNotNull() || !ClientSettings.INSTANCE.isInputEnabled()
                    || !InputEventDispatcher.getInstance().getFocusState().isFocused()
                    || current.l$src$Z$1io4duf() || current.Y$src$Z$154rldp()
                    || current.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().v() != expectedSlot) return false;
            ItemStack held = current.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6().c(expectedSlot);
            EntityLivingBase hit = this.getCrosshairTarget();
            return held != null && held.isNotNull() && held.getObject() == expectedStack
                    && (!automatic || this.attack.getEffectiveValue().booleanValue() && this.isFalling(current))
                    && (!this.isMace(held) || !this.smashOnly.getEffectiveValue().booleanValue() || RotationUtil.u(current))
                    && hit != null && hit.getObject() == expectedTarget;
        } : null, pressed -> {
            if (this.attackGate.complete(ticket, pressed)) {
                AttackKeyController.cancelTrackedSyntheticAttacks(this);
                AttackKeyController.releaseTrackedAttackKey();
            }
        });
        // This means accepted for execution, not that the attack has fired.
        return true;
    }

    public boolean canHandleMaceAttack() {
        if (!this.stunSlam.getEffectiveValue().booleanValue()) {
            return false;
        }
        EntityPlayerSP player = Minecraft.thePlayer();
        return this.isHoldingAxe(player)
                || player.isNotNull()
                && this.findAxeSlot(player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6()) >= 0;
    }

    public boolean isSyntheticAttackInProgress() {
        return this.attackGate.isGuardedDispatch();
    }

    public boolean hasReadyMace() {
        return this.findBestMaceSlot(this.getCrosshairTarget(), true) >= 0;
    }

    private void abortWeaponSwap(EntityPlayerSP player) {
        boolean release = this.attackGate.cancel();
        AttackKeyController.cancelTrackedSyntheticAttacks(this);
        if (release) AttackKeyController.releaseTrackedAttackKey();
        this.queuedAttackTicks = 0;
        if (player.isNotNull() && player.getObject() == this.weaponPlayerObject && this.originalSlot != -1) {
            InventoryPlayer inventory = player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6();
            if (inventory.v() == this.weaponSlot && inventory.v() != this.originalSlot) {
                inventory.g(this.originalSlot);
            }
        }
        this.originalSlot = -1;
        this.clearWeaponSwapState();
        CombatSwapCoordinator.release(this);
    }

    private void clearWeaponSwapState() {
        this.weaponSwapTicks = 0;
        this.weaponSlot = -1;
        this.weaponPlayerObject = null;
        this.weaponWorldObject = null;
        this.stunSlamAxeObserved = false;
        this.stunSlamFollowupPending = false;
        this.stunClickRequiresOwner = false;
        this.stunSlamAutomatic = false;
        this.maceSlot = -1;
        this.originalAttackTick = -1;
        this.stunSlamTargetObject = null;
        // Publish the inactive state only after all swap fields are cleared.
        this.weaponSwapActive = false;
    }

    private void releaseRotation() {
        if (this.rotationController != null) {
            this.rotationController.clearTarget();
            if (RotationManager.INSTANCE.getActiveController() == this.rotationController) {
                RotationManager.INSTANCE.releaseController(this.rotationController);
            }
            this.rotationController = null;
        }
        this.rotationClaim.release(this);
    }

    @Override
    public void onDisable() {
        this.attackInputSinceTick.set(false);
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.isNotNull()) {
            this.restoreArmorSlot(player.V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6());
        }
        this.releaseRotation();
        this.movementSnapshot = null;
        this.abortWeaponSwap(player);
        this.resetElytraFlightState(true);
    }

    private enum ElytraFlightState {
        IDLE,
        WAITING_FOR_GLIDE_END,
        ABORTED_THIS_FLIGHT
    }

    private static final class FallSample {
        private final int tick;
        private final double x;
        private final double y;
        private final double z;
        private final float fallDistance;
        private final boolean onGround;
        private final boolean fallFlying;

        private FallSample(int tick, double x, double y, double z, float fallDistance,
                           boolean onGround, boolean fallFlying) {
            this.tick = tick;
            this.x = x;
            this.y = y;
            this.z = z;
            this.fallDistance = fallDistance;
            this.onGround = onGround;
            this.fallFlying = fallFlying;
        }
    }

    private static final class AimSelection {
        private final EntityLivingBase target;
        private final ImpactPrediction prediction;
        private final boolean directlyReachable;

        private AimSelection(EntityLivingBase target, ImpactPrediction prediction, boolean directlyReachable) {
            this.target = target;
            this.prediction = prediction;
            this.directlyReachable = directlyReachable;
        }
    }

    private static final class ImpactPrediction {
        private boolean valid;
        private int tick;
        private double sourceX;
        private double sourceY;
        private double sourceZ;
        private double aimX;
        private double aimY;
        private double aimZ;
    }

    private static final class ElytraTarget {
        private final int impactTick;

        private ElytraTarget(int impactTick) {
            this.impactTick = impactTick;
        }
    }
}
