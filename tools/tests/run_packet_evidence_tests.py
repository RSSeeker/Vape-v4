#!/usr/bin/env python3
"""Exercise real 26.2 packet evidence capture against a visitor-shaped fixture."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
FIXTURES = ROOT / "tools/tests/packet_evidence_fixtures"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--classpath", help="Javassist classpath for the optional bytecode rewrite test")
    args = parser.parse_args()
    sources = sorted(str(p) for p in FIXTURES.rglob("*.java"))
    sources += [str(ROOT / "src/main/java/gg/vape/module/render/packet/PacketEvidenceCapture.java"),
                str(ROOT / "tools/tests/PacketEvidenceCaptureTest.java")]
    with tempfile.TemporaryDirectory(prefix="vape-packet-evidence-") as temp:
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", temp] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", temp, "gg.vape.module.render.packet.PacketEvidenceCaptureTest"],
                       cwd=ROOT, check=True)
        if args.classpath:
            cp = os.pathsep.join([temp] + [str(Path(p).resolve()) for p in args.classpath.split(os.pathsep)])
            stub = Path(temp) / "mapping-stubs/gg/vape/mapping"
            stub.mkdir(parents=True)
            (stub / "MappingTask.java").write_text("package gg.vape.mapping; public interface MappingTask {}", encoding="utf-8")
            (stub / "JavassistMappingTask.java").write_text(
                "package gg.vape.mapping; import javassist.CtClass; public abstract class JavassistMappingTask "
                "implements MappingTask {public static CtClass target; public static boolean failPrepare,failSerialize; "
                "public static int commitCalls,commitResult,rollbackCalls; protected byte[] B; "
                "public JavassistMappingTask(Class<?> c){} public CtClass x(){return target;} "
                "public void prepare(){if(failPrepare)throw new IllegalStateException(\"fixture\");} "
                "public abstract void transform(); public void serialize(){if(failSerialize)throw new IllegalStateException(\"fixture\"); "
                "try{B=target.toBytecode();}catch(Exception e){throw new RuntimeException(e);}} "
                "public int commit(){commitCalls++;return commitResult;} public boolean isApplied(){return false;} "
                "public void rollback(){rollbackCalls++;}}", encoding="utf-8")
            other_stubs = {
                "gg/vape/Vape.java": "package gg.vape; public class Vape {public static void debugLog(String s){}}",
                "gg/vape/module/render/BaseFinder.java": "package gg.vape.module.render; public class BaseFinder {}",
                "gg/vape/asm/helper/DescUtils.java": """package gg.vape.asm.helper;
                    public class DescUtils {
                        private static String desc(Class<?> c) {
                            if(c==Void.TYPE)return \"V\"; if(c==Integer.TYPE)return \"I\";
                            if(c.isArray())return c.getName().replace('.','/');
                            return \"L\"+c.getName().replace('.','/')+\";\";
                        }
                        public static String getMethodDescriptor(boolean unused, Class<?> r, Class<?>...p) {
                            StringBuilder s=new StringBuilder(\"(\");for(Class<?> c:p)s.append(desc(c));
                            return s.append(')').append(desc(r)).toString();
                        }
                    }""",
            }
            mapping = [str(stub / "MappingTask.java"), str(stub / "JavassistMappingTask.java")]
            for name, text in other_stubs.items():
                path = Path(temp) / "mapping-stubs" / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding="utf-8")
                mapping.append(str(path))
            mapping += [str(ROOT / "src/main/java/gg/vape/mapping/PacketEvidenceMappingTask.java"),
                        str(ROOT / "tools/tests/PacketEvidenceMappingTest.java")]
            subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", cp,
                            "-d", temp] + mapping, cwd=ROOT, check=True)
            subprocess.run([args.java, "-cp", cp, "gg.vape.mapping.PacketEvidenceMappingTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
