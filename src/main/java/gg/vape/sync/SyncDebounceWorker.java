package gg.vape.sync;

import gg.vape.Vape;
import gg.vape.module.none.ClientSettings;
import gg.vape.utils.SleepUtil;

public class SyncDebounceWorker
implements Runnable {
    @Override
    public void run() {
        while (!Vape.INSTANCE.isEnabled()) {
            try {
                SleepUtil.sleep(250L);
                SyncThread sync = Vape.INSTANCE.getSyncThread();
                long now = System.nanoTime();
                sync.saveLocalIfDue(now);
                if (Vape.INSTANCE.getPublicProfileSettings().autoSave.getEffectiveValue()
                        && (ClientSettings.INSTANCE.isMainGuiStack() || ClientSettings.INSTANCE.inputEnabled)) {
                    sync.queueCloudSaveIfDue(now);
                }
            } catch (Exception failure) {
                Vape.logThrowable(failure);
            }
        }
        // The client can unload without terminating the Minecraft JVM.
        Vape.INSTANCE.getSyncThread().saveLocalSnapshot();
    }
}
