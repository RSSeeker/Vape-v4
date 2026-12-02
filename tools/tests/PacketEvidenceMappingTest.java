package gg.vape.mapping;

import fixture.SyntheticChunkListener;
import gg.vape.module.render.packet.PacketEvidenceCapture;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import javassist.ClassPath;
import javassist.ClassPool;
import javassist.CtClass;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.block.entity.BlockEntityTypes;

/** Executes real Javassist-rewritten code against a modeled client listener. */
public final class PacketEvidenceMappingTest {
    private static int checks;
    private static void check(boolean value, String message) {
        ++checks;
        if (!value) throw new AssertionError(message);
    }
    public static class UnknownListener { public Object getLevel() { return null; } }
    /** Models Windows resolving render/basefinder.class as sibling BaseFinder.class. */
    private static final class CaseCollisionPath implements ClassPath {
        private int probes;
        @Override public InputStream openClassfile(String name) {
            if (!"gg.vape.module.render.basefinder".equals(name)) return null;
            ++probes;
            return getClass().getClassLoader().getResourceAsStream("gg/vape/module/render/BaseFinder.class");
        }
        @Override public URL find(String name) {
            if (!"gg.vape.module.render.basefinder".equals(name)) return null;
            ++probes;
            return getClass().getClassLoader().getResource("gg/vape/module/render/BaseFinder.class");
        }
    }
    private static final class PatchedLoader extends ClassLoader {
        private final byte[] bytes;
        private final boolean denyBridge;
        PatchedLoader(byte[] bytes, boolean denyBridge) {
            super(PacketEvidenceMappingTest.class.getClassLoader()); this.bytes = bytes; this.denyBridge = denyBridge;
        }
        @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (denyBridge && name.equals("gg.vape.module.render.packet.PacketEvidenceCapture")) throw new ClassNotFoundException(name);
            if (!"fixture.SyntheticChunkListener".equals(name)) return super.loadClass(name, resolve);
            Class<?> existing = findLoadedClass(name);
            if (existing == null) existing = defineClass(name, bytes, 0, bytes.length);
            if (resolve) resolveClass(existing);
            return existing;
        }
    }
    public static void main(String[] args) throws Exception {
        List<MappingTask> tasks = new ArrayList<MappingTask>();
        PacketEvidenceMappingTask.register(tasks, SyntheticChunkListener.class, Object.class);
        check(tasks.size() == 1 && PacketEvidenceCapture.diagnosticsSummary().contains("packetHook=registered"),
                "exact listener shape registers a callback");
        PacketEvidenceMappingTask.register(tasks, UnknownListener.class, Object.class);
        check(tasks.size() == 1 && PacketEvidenceCapture.diagnosticsSummary().contains("packetHook=unsupported"),
                "unknown shape is skipped without breaking other tasks");
        PacketEvidenceMappingTask.register(tasks, SyntheticChunkListener.class, Object.class);
        check(tasks.size() == 2, "known layout can register again");

        CaseCollisionPath collision = new CaseCollisionPath();
        ClassPool collisionPool = new ClassPool(false);
        collisionPool.insertClassPath(collision);
        boolean rejected = false;
        try { collisionPool.get("gg.vape.module.render.basefinder").getDeclaredMethods(); }
        catch (RuntimeException expected) { rejected = expected.getMessage().contains("BaseFinder found"); }
        check(rejected && collision.probes > 0, "fixture models Windows' BaseFinder/basefinder collision");
        ClassPool pool = ClassPool.getDefault();
        CaseCollisionPath guard = new CaseCollisionPath(); pool.insertClassPath(guard);
        CtClass code = pool.get("fixture.SyntheticChunkListener");
        JavassistMappingTask.target = code;
        PacketEvidenceMappingTask successful = (PacketEvidenceMappingTask)tasks.get(0);
        successful.prepare(); successful.transform(); successful.serialize();
        check(successful.commit() == 0 && successful.isApplied()
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetHook=installed"),
                "successful lifecycle records installation without claiming a callback ran");
        check(guard.probes == 0, "injected callback avoids the colliding package on Windows");
        byte[] rewritten = code.toBytecode();
        Class<?> listener = new PatchedLoader(rewritten, false).loadClass("fixture.SyntheticChunkListener");
        Object world = new Object(), wrongWorld = new Object();
        Object instance = listener.getConstructor(Object.class).newInstance(world);
        Method apply = listener.getMethod("apply", Integer.TYPE, Integer.TYPE, ClientboundLevelChunkPacketData.class);
        ClientboundLevelChunkPacketData data = new ClientboundLevelChunkPacketData().add(2, -33, 3, BlockEntityTypes.CHEST);
        PacketEvidenceCapture.setActive(world, true);
        apply.invoke(instance, 0, 0, data);
        check(listener.getField("calls").getInt(instance) == 1, "original chunk update still executes exactly once");
        check(PacketEvidenceCapture.snapshot(world).size() == 1
                && PacketEvidenceCapture.snapshot(world).get(0).y == -33, "callback sees the received packet after update");
        listener.getField("fail").setBoolean(instance, true);
        try {
            apply.invoke(instance, 0, 0, new ClientboundLevelChunkPacketData());
            throw new AssertionError("original exception missing");
        } catch (InvocationTargetException expected) {
            check(expected.getCause() instanceof IllegalStateException, "original exception propagates unchanged");
        }
        check(PacketEvidenceCapture.snapshot(world).size() == 1, "failed original update does not run callback");
        listener.getField("fail").setBoolean(instance, false);
        ClientboundLevelChunkPacketData bad = new ClientboundLevelChunkPacketData(); bad.failVisit = true;
        apply.invoke(instance, 0, 0, bad);
        check(PacketEvidenceCapture.snapshot(world).isEmpty()
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetErrors=1"),
                "capture failures are isolated and clear stale chunk hints");
        Object otherListener = listener.getConstructor(Object.class).newInstance(wrongWorld);
        apply.invoke(otherListener, 0, 0, data);
        check(PacketEvidenceCapture.snapshot(world).isEmpty(), "another world cannot write to the active capture");
        Class<?> isolated = new PatchedLoader(rewritten, true).loadClass("fixture.SyntheticChunkListener");
        Object missingBridge = isolated.getConstructor(Object.class).newInstance(world);
        isolated.getMethod("apply", Integer.TYPE, Integer.TYPE, ClientboundLevelChunkPacketData.class)
                .invoke(missingBridge, 0, 0, data);
        check(isolated.getField("calls").getInt(missingBridge) == 1,
                "an invisible optional bridge does not break the original chunk update");

        PacketEvidenceMappingTask optional = (PacketEvidenceMappingTask)tasks.get(1);
        int commits = JavassistMappingTask.commitCalls;
        JavassistMappingTask.failPrepare = true;
        optional.prepare(); optional.transform(); optional.serialize(); optional.commit(); optional.rollback();
        check(optional.isApplied() && JavassistMappingTask.commitCalls == commits
                && JavassistMappingTask.rollbackCalls == 0
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetHook=unsupported"),
                "prepare failure skips commit and rollback without stopping other mappings");
        JavassistMappingTask.failPrepare = false;
        JavassistMappingTask.target = pool.get("gg.vape.mapping.PacketEvidenceMappingTest$UnknownListener");
        optional.prepare(); optional.transform(); optional.serialize(); optional.commit();
        check(optional.isApplied() && JavassistMappingTask.commitCalls == commits,
                "missing update method cannot serialize or commit a partial edit");
        JavassistMappingTask.target = new ClassPool(true).get("fixture.SyntheticChunkListener");
        JavassistMappingTask.failSerialize = true;
        optional.prepare(); optional.transform(); optional.serialize(); optional.commit();
        check(optional.isApplied() && JavassistMappingTask.commitCalls == commits,
                "serialization failure cannot commit a partial edit");
        JavassistMappingTask.failSerialize = false;
        JavassistMappingTask.target = new ClassPool(true).get("fixture.SyntheticChunkListener");
        JavassistMappingTask.commitResult = 9;
        optional.prepare(); optional.transform(); optional.serialize();
        check(optional.commit() == 0 && optional.isApplied() && JavassistMappingTask.commitCalls == commits + 1
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetHook=unsupported"),
                "optional commit failure is reported without aborting other mappings");
        optional.rollback();
        check(JavassistMappingTask.rollbackCalls == 0, "an uncommitted edit does not roll back game bytecode");
        JavassistMappingTask.commitResult = 0;
        successful.rollback();
        check(JavassistMappingTask.rollbackCalls == 1 && !successful.isApplied(),
                "a committed edit can be rolled back and reapplied");
        PacketEvidenceCapture.setActive(null, false);
        System.out.println("Packet mapping rewrite: " + checks + " assertions passed");
    }
}
