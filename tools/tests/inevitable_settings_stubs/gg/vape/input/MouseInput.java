package gg.vape.input;

import gg.vape.utils.render.RenderUtils;

public class MouseInput {
    public static boolean down;
    public static boolean isButtonDown(int button) { return down && button == 0; }
    public static int getMouseX() { return RenderUtils.mouse.O; }
    public static int getInvertedMouseY() { return RenderUtils.mouse.H; }
}
