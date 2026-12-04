#pragma once

#include <windows.h>

#include <cstdint>

namespace vape_ui {

// Loads the panel/border/shadow shader programs used for the rounded loader
// panel. Requires a current OpenGL 2.1 context.
bool InitRenderer(HINSTANCE instance);
void ShutdownRenderer();

// Draws the shaded rounded panel and leaves the pixels outside it translucent
// so the DWM composition shows the desktop through the window corners.
void DrawBackground(int width, int height, bool nativeFrame = false,
                     float dpiScale = 1.0f);

// Premultiplied-alpha blending for the layered window; alpha must use ONE or
// the legacy fixed-pipeline backend punches holes into opaque text.
void SetAlphaBlend();

void Rounded(double x, double y, double w, double h, std::uint32_t color,
             bool shadow, float radius, float feather, float spread,
             std::uint32_t shadowColor);

// Decodes a PNG resource (32bpp RGBA) and uploads it as an OpenGL texture.
// Returns 0 when the resource is missing or cannot be decoded.
unsigned CreateTexture(HINSTANCE instance, int resourceId, int* width,
                       int* height);

}  // namespace vape_ui
