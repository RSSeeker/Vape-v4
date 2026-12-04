package gg.vape.module.render;

import gg.vape.Vape;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.render.entity.RenderEntityContext;
import gg.vape.module.render.entity.RenderEntityContextCache;
import gg.vape.module.render.esp.ESP2D;
import gg.vape.module.render.esp.ESP3D;
import gg.vape.module.render.esp.ESPOutline;
import gg.vape.module.render.esp.ESPSkeleton;
import gg.vape.module.blatant.HitBoxes;
import gg.vape.module.render.esp.ESPSimple;
import gg.vape.utils.render.RenderUtil;
import gg.vape.wrapper.impl.AxisAlignedBB;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.unmap.ModeOption;
import gg.vape.utils.MutableColor;
import gg.vape.value.BooleanValue;
import gg.vape.value.ColorValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RenderManager;
import java.awt.Color;

public class ESP
extends Mod {
    public final BooleanValue healthBar;
    private final ModeOption outlineMode;
    public final BooleanValue showInvisibles;
    public final BooleanValue showNameBackground;
    public final BooleanValue enemyListOnly;
    public final BooleanValue enemyOnly;
    public final BooleanValue priorityOnly;
    private final ESPOutline outlineRenderer;
    public final ModeValue mode;
    public final BooleanValue useDisplayName;
    public final RenderManager renderManager;
    public final ModeOption threeDimensionalMode = new ESP3D(this, "3D").getSelectionValue();
    private final ModeOption skeletonMode;
    public final BooleanValue showName;
    public final ColorValue playerColor;
    public final BooleanValue hideBots;
    private final ModeOption twoDimensionalMode;
    public final BooleanValue showExpandedHitbox;
    public final BooleanValue showNormalHitbox;
    public final BooleanValue showBoundingBox;
    public final ModeOption simpleMode = new ESPSimple(this, "3D+").getSelectionValue();
    public final BooleanValue players;
    public final BooleanValue passive;
    public final BooleanValue neutral;
    public final BooleanValue hostile;
    public final ColorValue passiveColor;
    public final ColorValue neutralColor;
    public final ColorValue hostileColor;
    public final BooleanValue simpleFill;
    public final BooleanValue simpleJitter;
    public final NumberValue simpleRange;
    public final NumberValue simpleMaxBoxes;
    public final BooleanValue simpleHitbox;
    public final BooleanValue simpleNormalHitbox;
    private HitBoxes hitBoxes;

    public ESP() {
        super("ESP", -16711936, Category.RENDER, "Extra Sensory Perception\nRenders an ESP on players.");
        ESP2D esp2D = new ESP2D(this, "2D");
        this.twoDimensionalMode = esp2D.getSelectionValue();
        this.outlineRenderer = new ESPOutline(this, "Outline");
        this.outlineMode = this.outlineRenderer.getSelectionValue();
        this.skeletonMode = new ESPSkeleton(this, "Skeleton").getSelectionValue();
        this.playerColor = ColorValue.create(this, "Player Color", new Color(-14368924));
        this.players = BooleanValue.create(this, "Players", true, "Render players.");
        this.passive = BooleanValue.create(this, "Passive", true, "Render passive mobs.");
        this.neutral = BooleanValue.create(this, "Neutral", true, "Render neutral mobs.");
        this.hostile = BooleanValue.create(this, "Hostile", true, "Render hostile mobs.");
        this.passiveColor = ColorValue.create(this, "Passive Color", new Color(140, 225, 185));
        this.neutralColor = ColorValue.create(this, "Neutral Color", new Color(255, 200, 105));
        this.hostileColor = ColorValue.create(this, "Hostile Color", new Color(255, 55, 55));
        this.simpleFill = BooleanValue.create(this, "Fill", true, "Fill the box with a translucent color.");
        this.simpleJitter = BooleanValue.create(this, "Alpha Jitter", true, "Slightly randomize alpha every frame to break pixel patterns.");
        this.simpleRange = NumberValue.create(this, "Range", "#", " blocks", 16.0, 128.0, 512.0);
        this.simpleMaxBoxes = NumberValue.create(this, "Max Boxes", "#", "", 16.0, 160.0, 512.0);
        this.simpleHitbox = BooleanValue.create(this, "Show Hitbox", false, "Shows the current entity hitbox size.\n(HitBoxes expansion visible)\n(3D+ Only)");
        this.simpleNormalHitbox = BooleanValue.create(this, "Show Normal Hitbox", false, "Shows the true entity hitbox size.\n(3D+ Only)");
        this.showInvisibles = BooleanValue.create(this, "Invisibles", false, "Show invisibles.");
        this.enemyOnly = BooleanValue.create(this, "Enemy Only", false, "Only render enemies.");
        this.priorityOnly = BooleanValue.create(this, "Priority Only", false, "Only shows the ESP box on friends/enemies.");
        this.enemyListOnly = BooleanValue.create(this, "Enemies List Only", false);
        this.hideBots = BooleanValue.create(this, "Hide Bots", false);
        this.showExpandedHitbox = BooleanValue.create(this, "Hitbox", false, "Shows the current entity hitbox size.\n(HitBoxes expansion visible)\n(3D Only)");
        this.showNormalHitbox = BooleanValue.create(this, "Show Normal", false, "Shows the true entity hitbox size.\n(3D Only)");
        this.showBoundingBox = BooleanValue.create(this, "Bounding Box", true, "Shows an ESP box that wraps around the players BoundingBox.");
        this.healthBar = BooleanValue.create(this, "Health Bar", false, "Shows a healthbar next to the ESP box");
        this.showName = BooleanValue.create(this, "Name", false, "Shows a nametag above the ESP box");
        this.useDisplayName = BooleanValue.create(this, "Use Displayname", false, "Shows the tab list display name.");
        this.showNameBackground = BooleanValue.create(this, "Show Background", false, "Renders a box behind the text.");
        this.renderManager = Minecraft.D();
        this.mode = ForgeVersion.MC_1_17.d() ? ModeValue.create((Object)this, "Mode", this.threeDimensionalMode, this.threeDimensionalMode, this.twoDimensionalMode, this.simpleMode) : (ForgeVersion.MC_1_12_2.d() ? ModeValue.create((Object)this, "Mode", this.threeDimensionalMode, this.threeDimensionalMode, this.twoDimensionalMode, this.skeletonMode, this.simpleMode) : ModeValue.create((Object)this, "Mode", this.threeDimensionalMode, this.threeDimensionalMode, this.twoDimensionalMode, this.skeletonMode, this.outlineMode, this.simpleMode));
        this.showExpandedHitbox.addDependentValues(this.showNormalHitbox);
        this.simpleHitbox.addDependentValues(this.simpleNormalHitbox);
        this.showBoundingBox.addDependentValues(this.priorityOnly);
        this.showName.addDependentValues(this.useDisplayName, this.showNameBackground);
        this.mode.whenEqualTo(this.twoDimensionalMode).applyTo(this.showBoundingBox, this.priorityOnly, this.healthBar, this.showName, this.useDisplayName, this.showNameBackground);
        this.mode.whenEqualTo(this.threeDimensionalMode).applyTo(this.showExpandedHitbox, this.showNormalHitbox);
        this.mode.whenEqualTo(this.simpleMode).applyTo(this.players, this.passive, this.neutral, this.hostile, this.simpleFill, this.simpleJitter, this.simpleRange, this.simpleMaxBoxes, this.passiveColor, this.neutralColor, this.hostileColor, this.simpleHitbox, this.simpleNormalHitbox);
        this.addValue(this.mode, this.playerColor, this.showExpandedHitbox, this.showNormalHitbox, this.showBoundingBox, this.priorityOnly, this.healthBar, this.showName, this.useDisplayName, this.showNameBackground, this.showInvisibles, this.hideBots, this.players, this.passive, this.neutral, this.hostile, this.simpleFill, this.simpleJitter, this.simpleRange, this.simpleMaxBoxes, this.passiveColor, this.neutralColor, this.hostileColor, this.simpleHitbox, this.simpleNormalHitbox);
    }


    public void renderHitbox(Entity entity, double renderX, double renderY, double renderZ,
                             double cameraX, double cameraY, double cameraZ, Color color,
                             boolean showExpanded, boolean showNormal) {
        if (entity == null || color == null) {
            return;
        }
        if (this.hitBoxes == null) {
            this.hitBoxes = Vape.INSTANCE.getModManager().getMod(HitBoxes.class);
        }
        AxisAlignedBB baseBounds = entity.R$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$r19dfl();
        if (baseBounds == null) {
            return;
        }
        float expansion = entity.b() + (showExpanded && this.hitBoxes != null ? this.hitBoxes.getExpansionAmount() : 0.0f);
        AxisAlignedBB expandedBounds = baseBounds.expand(expansion, expansion, expansion);
        RenderUtil.u(renderX - (expandedBounds.getMinX() - expandedBounds.getMaxX()) / 2.0,
                renderY + (expandedBounds.getMinY() - entity.N()),
                renderZ - (expandedBounds.getMinZ() - expandedBounds.getMaxZ()) / 2.0,
                expandedBounds.getMinZ() - expandedBounds.getMaxZ(),
                expandedBounds.getMaxY() - expandedBounds.getMinY(),
                expandedBounds.getMinX() - expandedBounds.getMaxX(),
                0.1, color, null, cameraX, cameraY, cameraZ);
        if (!showExpanded || !showNormal || this.hitBoxes == null || !(this.hitBoxes.getExpansionAmount() > 0.0f)) {
            return;
        }
        AxisAlignedBB normalBounds = baseBounds.expand(entity.b(), entity.b(), entity.b());
        Color inverseColor = new Color(255 - color.getRed(), 255 - color.getGreen(), 255 - color.getBlue(), 70);
        RenderUtil.u(renderX - (normalBounds.getMinX() - normalBounds.getMaxX()) / 2.0,
                renderY - (normalBounds.getMinY() - entity.N()),
                renderZ - (normalBounds.getMinZ() - normalBounds.getMaxZ()) / 2.0,
                normalBounds.getMinZ() - normalBounds.getMaxZ(),
                normalBounds.getMaxY() - normalBounds.getMinY(),
                normalBounds.getMinX() - normalBounds.getMaxX(),
                0.1, inverseColor, null, cameraX, cameraY, cameraZ);
    }

    public MutableColor resolveEntityColor(EntityPlayerSP viewer, Object entityHandle) {
        if (OffscreenRenderContext.isRenderingOffscreen()) {
            return null;
        }
        if (entityHandle == null) {
            return null;
        }
        Entity entity = new Entity(entityHandle);
        if (!entity.isInstance(MappedClasses.zm)) {
            return null;
        }
        if (entityHandle.equals(viewer)) {
            return null;
        }
        EntityLivingBase entityLivingBase = new EntityLivingBase(entityHandle);
        RenderEntityContext renderEntityContext = RenderEntityContextCache.getOrCreate(entityLivingBase, viewer);
        if (renderEntityContext.isSyntheticEntity()) {
            return null;
        }
        if (this.hideBots.getEffectiveValue().booleanValue() && renderEntityContext.isBot()) {
            return null;
        }
        if (!this.showInvisibles.getEffectiveValue().booleanValue() && renderEntityContext.isInvisibleWithoutEquipment()) {
            return null;
        }
        if (entityLivingBase.isInstance(MappedClasses.lG)) {
            MutableColor mutableColor = Vape.INSTANCE.getClientSettings().resolveEntityColor(renderEntityContext);
            if (mutableColor == null) {
                mutableColor = this.playerColor.getMutableColor();
            }
            return new MutableColor(((Color)mutableColor).getRGB(), ((Color)mutableColor).getAlpha());
        }
        return null;
    }

    public boolean isOutlineModeActive() {
        return this.mode.getValue() == this.outlineMode && this.outlineRenderer.isRenderingOutline();
    }
}

