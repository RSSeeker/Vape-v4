package gg.vape.mapping;

import gg.vape.Vape;
import gg.vape.asm.helper.DescUtils;
import gg.vape.module.render.packet.PacketEvidenceCapture;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import javassist.CtBehavior;

/** Optional 26.2 hook after a full chunk has been applied on the client thread. */
public final class PacketEvidenceMappingTask extends JavassistMappingTask {
    private static final String DATA = "net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData";
    private final Method update;
    private boolean prepared, transformed, completed, committed;

    private PacketEvidenceMappingTask(Method update) {
        super(update.getDeclaringClass());
        this.update = update;
    }

    public static void register(List<MappingTask> tasks, Class<?> listener, Class<?> clientWorld) {
        if (tasks == null || listener == null || clientWorld == null || listener.getClassLoader() == null) {
            PacketEvidenceCapture.setMappingStatus("unavailable");
            return;
        }
        try {
            Class<?> data = Class.forName(DATA, false, listener.getClassLoader());
            Method update = listener.getDeclaredMethod("updateLevelChunk", Integer.TYPE, Integer.TYPE, data);
            Method level = listener.getMethod("getLevel");
            if (update.getReturnType() != Void.TYPE || Modifier.isStatic(update.getModifiers())
                    || level.getReturnType() != clientWorld || Modifier.isStatic(level.getModifiers())) {
                throw new IllegalStateException("unexpected packet listener layout");
            }
            tasks.add(new PacketEvidenceMappingTask(update));
            PacketEvidenceCapture.setMappingStatus("registered");
            Vape.debugLog("BaseFinder packet evidence: registered optional 26.2 chunk callback");
        } catch (Throwable failure) {
            if (failure instanceof VirtualMachineError) throw (VirtualMachineError)failure;
            if (failure instanceof ThreadDeath) throw (ThreadDeath)failure;
            PacketEvidenceCapture.setMappingStatus("unsupported");
            Vape.debugLog("BaseFinder packet evidence: unsupported listener layout; callback skipped");
        }
    }

    /** Public for synthetic bytecode tests; no packet or world mutation. */
    public static void inject(CtBehavior update) throws Exception {
        // The game's class loader may be unable to resolve the optional bridge.
        // Contain linkage/runtime failures at the call site, after the game's
        // own update has succeeded; do not swallow fatal VM errors.
        update.insertAfter("{ try { " + PacketEvidenceCapture.class.getName()
                + ".onChunk($0.getLevel(), $1, $2, $3); }"
                + " catch (java.lang.LinkageError ignored) {}"
                + " catch (java.lang.Exception ignored) {} }");
    }

    private static void skip(Throwable failure, String phase) {
        if (failure instanceof VirtualMachineError) throw (VirtualMachineError)failure;
        if (failure instanceof ThreadDeath) throw (ThreadDeath)failure;
        PacketEvidenceCapture.setMappingStatus("unsupported");
        Vape.debugLog("BaseFinder packet evidence: optional callback skipped during " + phase);
    }

    @Override public void prepare() {
        this.prepared = this.transformed = this.completed = this.committed = false;
        this.B = null;
        try {
            super.prepare();
            this.prepared = true;
        } catch (Throwable failure) {
            skip(failure, "prepare");
        }
    }

    @Override public void transform() {
        if (!this.prepared) return;
        try {
            String descriptor = DescUtils.getMethodDescriptor(false, this.update.getReturnType(), this.update.getParameterTypes());
            inject(this.x().getMethod(this.update.getName(), descriptor));
            this.transformed = true;
        } catch (Throwable failure) {
            // Never serialize or commit a partially edited optional hook.
            skip(failure, "transform");
        }
    }

    @Override public void serialize() {
        if (!this.transformed) return;
        try {
            super.serialize();
            if (this.B == null) PacketEvidenceCapture.setMappingStatus("unsupported");
        } catch (Throwable failure) {
            this.B = null;
            skip(failure, "serialize");
        }
    }

    @Override public int commit() {
        this.completed = true; // don't repeatedly retry an unsupported layout
        if (!this.transformed || this.B == null) {
            PacketEvidenceCapture.setMappingStatus("unsupported");
            return 0;
        }
        try {
            int result = super.commit();
            if (result == 0) {
                this.committed = true;
                PacketEvidenceCapture.setMappingStatus("installed");
            } else {
                PacketEvidenceCapture.setMappingStatus("unsupported");
                Vape.debugLog("BaseFinder packet evidence: optional commit failed (" + result + ")");
            }
        } catch (Throwable failure) {
            skip(failure, "commit");
        }
        // This observer is optional; its failure must not abort other mappings.
        return 0;
    }

    @Override public boolean isApplied() { return this.completed; }

    @Override public void rollback() {
        if (!this.committed) return;
        try { super.rollback(); PacketEvidenceCapture.setMappingStatus("unavailable"); }
        catch (Throwable failure) { skip(failure, "rollback"); }
        finally { this.committed = false; this.completed = false; }
    }
}
