package gg.vape.module.render.camera;

import gg.vape.Vape;
import gg.vape.module.render.Freecam;
import gg.vape.render.OffscreenRenderContext;
import java.util.Map;
import java.util.WeakHashMap;

/** Small callbacks used by the version-specific terrain and options hooks. */
public final class FreecamTerrainHooks {
    private static final Map<Object, Boolean> LAST_CULL = new WeakHashMap<Object, Boolean>();
    private static final Map<Object, Boolean> LAST_SODIUM_CULL = new WeakHashMap<Object, Boolean>();
    private static volatile boolean failureLogged;
    private static volatile boolean diagnosticsEnabled;
    private static volatile long cameraSnapshots, cameraForcedOff, sodiumSetups, sodiumRebuilds, sodiumLegacyDecisions;
    private static volatile boolean cameraLastOriginal, cameraLastEffective;
    private static volatile boolean sodiumLastOriginal, sodiumLastEffective;
    private static volatile boolean sodiumLegacyLastOriginal, sodiumLegacyLastEffective;

    private FreecamTerrainHooks() {}

    /** Counters are opt-in and contain no coordinates or player/server identifiers.
     * They are approximate if multiple render threads update them concurrently. */
    public static synchronized void setDiagnosticsEnabled(boolean enabled) {
        if (enabled && !diagnosticsEnabled) {
            cameraSnapshots = cameraForcedOff = sodiumSetups = sodiumRebuilds = sodiumLegacyDecisions = 0L;
            cameraLastOriginal = cameraLastEffective = false;
            sodiumLastOriginal = sodiumLastEffective = false;
            sodiumLegacyLastOriginal = sodiumLegacyLastEffective = false;
        }
        diagnosticsEnabled = enabled;
    }

    public static String diagnosticsSummary() {
        return "freecamActive=" + (activeFreecam() != null)
                + " cameraSnapshots=" + cameraSnapshots + " cameraForcedOff=" + cameraForcedOff
                + (cameraSnapshots == 0 ? "" : " cameraLast=" + cameraLastOriginal + "->" + cameraLastEffective)
                + " sodiumSetups=" + sodiumSetups + " sodiumRebuildRequests=" + sodiumRebuilds
                + (sodiumSetups == 0 ? "" : " sodiumGraphMode=" + sodiumLastOriginal + "->" + sodiumLastEffective)
                + " sodiumLegacyDecisions=" + sodiumLegacyDecisions
                + (sodiumLegacyDecisions == 0 ? "" : " sodiumLegacyLast=" + sodiumLegacyLastOriginal + "->" + sodiumLegacyLastEffective);
    }

    private static Freecam activeFreecam() {
        try {
            if (OffscreenRenderContext.isRenderingOffscreen() || Vape.INSTANCE == null
                    || Vape.INSTANCE.getModManager() == null) return null;
            Freecam freecam = Vape.INSTANCE.getModManager().getMod(Freecam.class);
            return freecam != null && freecam.isModernCameraActive() ? freecam : null;
        } catch (Throwable failure) {
            // These callbacks run inside Minecraft's renderer: an unavailable
            // mapping must never prevent the game from drawing its own world.
            if (!failureLogged) {
                failureLogged = true;
                Vape.logThrowable(failure);
            }
            return null;
        }
    }

    public static boolean effectiveCull(boolean original) {
        return original && activeFreecam() == null;
    }

    public static boolean cameraCull(boolean original) {
        boolean effective = effectiveCull(original);
        if (diagnosticsEnabled) {
            ++cameraSnapshots;
            if (original && !effective) ++cameraForcedOff;
            cameraLastOriginal = original;
            cameraLastEffective = effective;
        }
        return effective;
    }

    public static boolean sodiumLegacyCull(boolean original) {
        boolean effective = effectiveCull(original);
        if (diagnosticsEnabled) {
            ++sodiumLegacyDecisions;
            sodiumLegacyLastOriginal = original;
            sodiumLegacyLastEffective = effective;
        }
        return effective;
    }

    /**
     * 1.21.11's graph does not notice changes to the culling argument by
     * itself. Return bit 0 = effective cull and bit 1 = graph needs a full
     * update. Weak keys do not keep old worlds/graphs alive after disconnect.
     */
    public static int graphCullFlags(Object graph, boolean original) {
        if (graph == null) return original ? 1 : 0;
        // Offscreen rendering may use the very same graph as the main view.
        // Preserve its original culling mode, but track the transition so that
        // both the offscreen pass and the subsequent main pass rebuild it.
        boolean effective = effectiveCull(original);
        boolean changed;
        synchronized (LAST_CULL) {
            Boolean previous = LAST_CULL.put(graph, effective);
            changed = previous == null ? effective != original : previous.booleanValue() != effective;
        }
        return (effective ? 1 : 0) | (changed ? 2 : 0);
    }

    /**
     * Sodium 26.2 maintains a separate asynchronous graph and does not notice
     * a change in smartCull by itself. Return the same bit layout as
     * graphCullFlags. On the first observed frame, an active Freecam also
     * invalidates: Camera.extractRenderState may already have set original to
     * false before Sodium gets the snapshot.
     *
     * Sodium 0.9.0 passes a spectator flag, not a culling flag. For that
     * layout call this with true only to track Freecam/offscreen transitions;
     * its actual culling result is adjusted separately.
     */
    public static int sodiumCullFlags(Object renderer, boolean original) {
        boolean active = activeFreecam() != null;
        boolean effective = original && !active;
        if (renderer == null) return effective ? 1 : 0;
        boolean changed;
        synchronized (LAST_SODIUM_CULL) {
            Boolean previous = LAST_SODIUM_CULL.put(renderer, effective);
            changed = previous == null ? active : previous.booleanValue() != effective;
        }
        if (diagnosticsEnabled) {
            ++sodiumSetups;
            if (changed) ++sodiumRebuilds;
            sodiumLastOriginal = original;
            sodiumLastEffective = effective;
        }
        return (effective ? 1 : 0) | (changed ? 2 : 0);
    }

    /** 26.2 snapshots options for a frame; never change the user's option. */
    public static boolean effectiveViewBobbing(boolean original) {
        Freecam freecam = activeFreecam();
        return original && (freecam == null || !freecam.shouldSuppressModernViewBobbing());
    }
}
