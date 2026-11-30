package gg.vape.utils.render;

import gg.vape.utils.render.GlImageTexture;
import gg.vape.utils.render.PotionEffectIconRenderBackend;
import gg.vape.utils.render.RenderBatchBuilder;
import gg.vape.utils.render.RenderBatchManager;
import gg.vape.utils.render.VertexCoordinateMode;
import gg.vape.wrapper.Wrapper;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Holder;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.PotionEffect;
import gg.vape.wrapper.impl.ResourceLocation;
import gg.vape.wrapper.impl.ResourceLocationConstantPair;
import gg.vape.wrapper.impl.Screen;
import gg.vape.wrapper.impl.StatusEffectSpriteUploader;
import gg.vape.wrapper.impl.TextureAtlas;
import gg.vape.wrapper.impl.TextureAtlasSprite;
import gg.vape.wrapper.impl.TextureManager;
import gg.vape.wrapper.impl.TextureObject;
import java.awt.Color;

/**
 * 现代版本（&gt;= 1.16.11 批次渲染）的药水图标。
 *
 * <p>旧实现把图标精灵画进一张 18x18 的帧缓冲，再用 {@code glReadPixels} 读回判断是否画成功。
 * 这个读回在 1.21.11 + NVIDIA 驱动上会直接触发原生崩溃
 * （hs_err：{@code EXCEPTION_ACCESS_VIOLATION} 于 {@code nvoglv64.dll}，
 * Java 栈 {@code GL11C.nglReadPixels} ← {@code PotionEffectIconTexture.capture}）。
 * 帧缓冲是否完整、是否有 pack 缓冲绑定都由当时的渲染管线决定，本端无法保证，
 * 因此这里不再做任何离屏截图：直接记录精灵所在图集的纹理 id 与 UV，
 * 绘制时用图集纹理 + UV 取样。视觉效果与截图后整张 18x18 贴图等价，
 * 但不再有任何 {@code glReadPixels} 调用。</p>
 */
public class PotionEffectIconTexture
implements PotionEffectIconRenderBackend {
    private int textureId = -1;
    private float minU;
    private float minV;
    private float maxU;
    private float maxV;
    private boolean ready;

    /** 解析到图集纹理与 UV 后即视为可用（不再需要检查帧缓冲）。 */
    public boolean hasContent() {
        return this.ready && this.textureId > 0;
    }

    @Override
    public void renderQueued(float x, float y, int width, int height, float opacity, boolean worldSpace) {
        if (!this.hasContent()) {
            return;
        }
        RenderBatchBuilder batchBuilder = new RenderBatchBuilder(VertexCoordinateMode.DEFAULT, worldSpace)
                .setTexture(new GlImageTexture(this.textureId))
                .addTexturedRect(x, y, width, height, 18.0f, 18.0f,
                        this.minU, this.minV, this.maxU, this.maxV,
                        new Color(1.0f, 1.0f, 1.0f, opacity));
        if (worldSpace) {
            RenderBatchManager.getInstance().queueWorldBatch(batchBuilder);
        } else {
            RenderBatchManager.getInstance().queueGuiBatch(batchBuilder);
        }
    }

    private TextureAtlasSprite resolveEffectSprite(PotionEffect effect) {
        TextureAtlasSprite sprite;
        Holder effectHolder = effect.t();
        if (ForgeVersion.MC_1_21_10.d()) {
            TextureAtlas textureAtlas = Minecraft.x().getAtlas(ResourceLocationConstantPair.getGui());
            sprite = textureAtlas.getSprite(Screen.getMobEffectSprite(effectHolder));
        } else if (ForgeVersion.MC_1_21_6.d()) {
            sprite = Minecraft.T().getSprite(Screen.getMobEffectSprite(effectHolder));
        } else {
            StatusEffectSpriteUploader spriteUploader = StatusEffectSpriteUploader.getPotionSprites();
            sprite = spriteUploader.getSprite(effectHolder);
        }
        return sprite;
    }

    private static TextureObject getSpriteTexture(TextureAtlasSprite sprite) {
        try {
            Wrapper textureManager;
            ResourceLocation textureLocation;
            if (ForgeVersion.MC_1_20_6.d()) {
                textureLocation = sprite.getAtlasLocation();
            } else {
                // Pre-1.20.6 (1.16.5, 1.20.1): the atlas underneath the sprite can be
                // unresolvable (the legacy field no longer resolves on 1.20.1). Let the
                // caller's null-check skip the icon instead of throwing a per-frame NPE.
                Wrapper textureAtlas = new TextureAtlas(sprite.getContentsOrAtlasTexture());
                textureLocation = ((TextureAtlas)textureAtlas).getTextureLocation();
            }
            textureManager = Minecraft.getTextureManager();
            return ((TextureManager)textureManager).getTexture(textureLocation);
        }
        catch (Throwable throwable) {
            return null;
        }
    }

    @Override
    public void dispose() {
        // 这里只持有外部图集的纹理 id，不拥有任何 GL 资源，清空引用即可。
        this.ready = false;
        this.textureId = -1;
    }

    @Override
    public void render(float x, float y, int width, int height, float opacity) {
        this.renderQueued(x, y, width, height, opacity, false);
    }

    @Override
    public void capture(PotionEffect effect) {
        this.ready = false;
        this.textureId = -1;
        TextureAtlasSprite effectSprite = this.resolveEffectSprite(effect);
        if (effectSprite == null) {
            return;
        }
        TextureObject texture = PotionEffectIconTexture.getSpriteTexture(effectSprite);
        float[] textureCoordinates = effectSprite.getTextureCoordinates();
        if (texture == null || textureCoordinates == null || textureCoordinates.length < 4) {
            return;
        }
        int id = texture.getId();
        if (id <= 0) {
            return;
        }
        // getTextureCoordinates() 返回的顺序是 {u0, u1, v0, v1}，不是 {u0, v0, u1, v1}。
        this.textureId = id;
        this.minU = textureCoordinates[0];
        this.minV = textureCoordinates[2];
        this.maxU = textureCoordinates[1];
        this.maxV = textureCoordinates[3];
        this.ready = true;
    }
}
