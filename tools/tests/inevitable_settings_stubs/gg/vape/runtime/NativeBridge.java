package gg.vape.runtime;

import java.nio.charset.StandardCharsets;

/** Minimal native boundary for the headless production-component test only. */
public class NativeBridge {
    public static byte[] gfb(String name) {
        return "language.native=English\n".getBytes(StandardCharsets.UTF_8);
    }
    public static int gmv() { return 15; }
    public static void trs(int state) {}
    public static boolean isForgeAbsent() { return true; }
}
