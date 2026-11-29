package gg.vape.event.impl;

import gg.vape.event.impl.EventRenderTickBase;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.utils.render.shader.ShaderProgram;
import gg.vape.wrapper.impl.DeltaTracker;
import gg.vape.wrapper.impl.Minecraft;

public class EventPreRenderTick
extends EventRenderTickBase {
    @Override
    public boolean fire() {
        // This callback comes from the actual game renderer, unlike the tick
        // polling executor used by some clients. It also runs when the HUD is
        // not drawn. Never execute queued mutations inside a nested offscreen
        // pass while the camera and player are temporarily repositioned.
        if (!OffscreenRenderContext.isRenderingOffscreen()) {
            Minecraft.markGameThread();
            Minecraft.runPendingGameThreadTasks();
        }
        ShaderProgram.setCurrentProgramId(-1);
        return super.fire();
    }

    public EventPreRenderTick(Object deltaTrackerHandle) {
        super(new DeltaTracker(deltaTrackerHandle));
    }

    public EventPreRenderTick(float f) {
        super(f);
    }
}
