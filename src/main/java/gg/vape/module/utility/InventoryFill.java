package gg.vape.module.utility;

import gg.vape.Vape;
import gg.vape.click.AutoClickerTimingState;
import gg.vape.event.EventHandler;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.input.KeyBindingInputState;
import gg.vape.input.KeyboardInput;
import gg.vape.input.MouseInput;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.TimerUtil;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.GuiContainer;
import gg.vape.wrapper.impl.GuiScreen;
import gg.vape.wrapper.impl.ItemStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.Slot;

public class InventoryFill
extends Mod {
    private final AutoClickerTimingState timingState;
    private int lastClickedSlot = -1;
    // One sampled delay belongs to one click interval, not one render frame.
    private long nextClickDelayMillis = -1L;
    private final TimerUtil clickTimer = new TimerUtil();
    private final NumberValue cpsValue = NumberValue.create(this, "CPS", "#.#", "", 1.0, 15.0, 20.0);

    private boolean rollChance(double chance) {
        double clampedChance = Math.max(Math.min(chance, 1.0), 0.0);
        return Math.random() <= clampedChance;
    }

    @EventHandler
    public final void onPreRenderTick(EventPreRenderTick eventPreRenderTick) {
        if (!KeyBindingInputState.isLeftButtonDown()
                || !(KeyboardInput.isKeyDown(160) || KeyboardInput.isKeyDown(161))) {
            return;
        }
        GuiScreen guiScreen = Minecraft.currentScreen();
        if (guiScreen == null || guiScreen.isNull() || !guiScreen.isInstance(MappedClasses.Ft)) {
            return;
        }
        if (this.nextClickDelayMillis < 0L) {
            double cps = this.cpsValue.getValue();
            this.timingState.configureCpsRange((int)(cps - 1.0), (int)(cps + 1.0));
            this.nextClickDelayMillis = this.timingState.getNextDelayMillis();
        }
        if (!this.clickTimer.hasTimeElapsed(this.nextClickDelayMillis)) {
            return;
        }
        this.clickHoveredSlot(new GuiContainer(guiScreen));
    }


    public InventoryFill() {
        super("InventoryFill", -12288, Category.INVENTORY, "Clicks items in inventory while holding shift");
        this.timingState = new AutoClickerTimingState(Vape.INSTANCE.getAccountTier());
        this.addValue(this.cpsValue);
    }

    public void clickHoveredSlot(GuiContainer guiContainer) {
        ItemStack heldItem;
        boolean outsideBounds;
        int hoveredSlotIndex = -1;
        int mouseX = MouseInput.getMouseX() * guiContainer.g() / Minecraft.J();
        int mouseY = guiContainer.k() - MouseInput.getInvertedMouseY() * guiContainer.k() / Minecraft.h() - 1;
        Slot slot = guiContainer.getSlotAtPosition(mouseX, mouseY);
        int guiLeft = guiContainer.p();
        int guiTop = guiContainer.v();
        boolean outside = outsideBounds = mouseX < guiLeft || mouseY < guiTop || mouseX >= guiLeft + guiContainer.x() || mouseY >= guiTop + guiContainer.b();
        if (slot.isNotNull()) {
            hoveredSlotIndex = slot.getSlotNumber();
        }
        if (outsideBounds) {
            hoveredSlotIndex = -1;
        }
        if (hoveredSlotIndex >= 0 && (heldItem = RotationUtil.Z()).isNull() && this.lastClickedSlot != hoveredSlotIndex) {
            KeyBindingInputState.sendLeftButtonDown();
            KeyBindingInputState.sendLeftButtonUp();
            if (this.rollChance(0.8)) {
                this.lastClickedSlot = hoveredSlotIndex;
            }
            this.clickTimer.reset();
            this.nextClickDelayMillis = -1L;
        }
    }
}

