#include "ui_renderer.h"

#include "resource_ids.h"

// GLFW includes the legacy OpenGL headers we need (glBegin/glColor4ub...).
#include <GLFW/glfw3.h>
#include <objidl.h>
#include <gdiplus.h>

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

namespace vape_ui {
namespace {

using CreateShaderT = GLuint(APIENTRY*)(GLenum);
using ShaderSourceT = void(APIENTRY*)(GLuint, GLsizei, const char* const*,
                                      const GLint*);
using ShaderOpT = void(APIENTRY*)(GLuint);
using GetStatusT = void(APIENTRY*)(GLuint, GLenum, GLint*);
using GetLogT = void(APIENTRY*)(GLuint, GLsizei, GLsizei*, char*);
using CreateProgramT = GLuint(APIENTRY*)();
using AttachT = void(APIENTRY*)(GLuint, GLuint);
using U1T = void(APIENTRY*)(GLint, GLfloat);
using U3T = void(APIENTRY*)(GLint, GLfloat, GLfloat, GLfloat);
using U4T = void(APIENTRY*)(GLint, GLfloat, GLfloat, GLfloat, GLfloat);
using BlendT = void(APIENTRY*)(GLenum, GLenum, GLenum, GLenum);

CreateShaderT createShader = nullptr;
ShaderSourceT shaderSource = nullptr;
ShaderOpT compileShader = nullptr, linkProgram = nullptr, useProgram = nullptr,
    deleteShader = nullptr, deleteProgram = nullptr;
GetStatusT getShader = nullptr, getProgram = nullptr;
GetLogT shaderLog = nullptr, programLog = nullptr;
CreateProgramT createProgram = nullptr;
AttachT attach = nullptr;
U1T u1 = nullptr;
U3T u3 = nullptr;
U4T u4 = nullptr;
BlendT blendSeparate = nullptr;

GLuint roundedProgram = 0, strokeProgram = 0, shadowProgram = 0;
ULONG_PTR gdiplusToken = 0;

template <class T>
bool Load(T& p, const char* name) {
    p = reinterpret_cast<T>(glfwGetProcAddress(name));
    return p != nullptr;
}

std::string LoadResourceText(HINSTANCE instance, int resourceId) {
    HRSRC resource = FindResourceW(instance, MAKEINTRESOURCEW(resourceId),
                                   MAKEINTRESOURCEW(10));
    if (resource == nullptr) return {};
    const DWORD bytes = SizeofResource(instance, resource);
    auto* data = static_cast<const char*>(LockResource(
        LoadResource(instance, resource)));
    if (data == nullptr || bytes == 0) return {};
    return std::string(data, bytes);
}

GLuint Shader(GLenum type, const std::string& source) {
    GLuint shader = createShader(type);
    const char* text = source.c_str();
    shaderSource(shader, 1, &text, nullptr);
    compileShader(shader);
    GLint ok = 0;
    getShader(shader, 0x8B81, &ok);
    if (!ok) {
        char log[4096] = {};
        shaderLog(shader, sizeof(log), nullptr, log);
        std::fprintf(stderr, "Loader shader: %s\n", log);
        deleteShader(shader);
        return 0;
    }
    return shader;
}

GLuint Program(const std::string& vertex, const std::string& fragment) {
    const GLuint v = Shader(0x8B31, vertex);
    const GLuint f = Shader(0x8B30, fragment);
    if (!v || !f) return 0;
    GLuint program = createProgram();
    attach(program, v);
    attach(program, f);
    linkProgram(program);
    deleteShader(v);
    deleteShader(f);
    GLint ok = 0;
    getProgram(program, 0x8B82, &ok);
    if (!ok) {
        char log[4096] = {};
        programLog(program, sizeof(log), nullptr, log);
        std::fprintf(stderr, "Loader program: %s\n", log);
        deleteProgram(program);
        return 0;
    }
    return program;
}

void Color(std::uint32_t c) {
    glColor4ub(c & 255, (c >> 8) & 255, (c >> 16) & 255, (c >> 24) & 255);
}

void Quad(float x, float y, float r, float b) {
    glBegin(GL_QUADS);
    glVertex2f(x, y);
    glVertex2f(r, y);
    glVertex2f(r, b);
    glVertex2f(x, b);
    glEnd();
}

void Shadow(double x, double y, double w, double h, float spread,
            std::uint32_t color) {
    useProgram(shadowProgram);
    u4(0, float(x), float(y), float(w), float(h));
    u1(1, spread);
    u4(2, (color & 255) / 255.f, ((color >> 8) & 255) / 255.f,
       ((color >> 16) & 255) / 255.f, ((color >> 24) & 255) / 255.f);
    Quad(float(x) - spread, float(y) - spread, float(x + w + spread),
         float(y + h + spread));
    glColor4d(1, 1, 1, 1);
    useProgram(0);
}

void Stroke(double x, double y, double w, double h, std::uint32_t color,
            float radius, float width, float feather) {
    x -= feather - .5;
    y -= feather;
    h += feather * 1.5;
    w += feather;
    useProgram(strokeProgram);
    u4(1, float(x) + radius + width, float(y) + radius + width,
       float(x + w) - (radius + width), float(y + h) - (radius + width));
    u3(0, radius, feather, width);
    Color(color);
    Quad(float(x) + .5f, float(y) + .5f, float(x + w - .5), float(y + h - .5));
    glColor4d(1, 1, 1, 1);
    useProgram(0);
}

}  // namespace

bool InitRenderer(HINSTANCE instance) {
    Gdiplus::GdiplusStartupInput input;
    if (Gdiplus::GdiplusStartup(&gdiplusToken, &input, nullptr) != Gdiplus::Ok)
        return false;
    const bool ok =
        Load(createShader, "glCreateShader") &&
        Load(shaderSource, "glShaderSource") &&
        Load(compileShader, "glCompileShader") &&
        Load(getShader, "glGetShaderiv") &&
        Load(shaderLog, "glGetShaderInfoLog") &&
        Load(createProgram, "glCreateProgram") &&
        Load(attach, "glAttachShader") &&
        Load(linkProgram, "glLinkProgram") &&
        Load(getProgram, "glGetProgramiv") &&
        Load(programLog, "glGetProgramInfoLog") &&
        Load(useProgram, "glUseProgram") &&
        Load(deleteShader, "glDeleteShader") &&
        Load(deleteProgram, "glDeleteProgram") &&
        Load(u1, "glUniform1f") && Load(u3, "glUniform3f") &&
        Load(u4, "glUniform4f") && Load(blendSeparate, "glBlendFuncSeparate");
    if (!ok) return false;
    const std::string vertex = LoadResourceText(instance, IDR_SHADER_VERTEX);
    const auto shader = [&](int id) {
        return LoadResourceText(instance, id);
    };
    if (vertex.empty()) return false;
    roundedProgram = Program(vertex, shader(IDR_SHADER_ROUNDED));
    strokeProgram = Program(vertex, shader(IDR_SHADER_STROKE));
    shadowProgram = Program(vertex, shader(IDR_SHADER_SHADOW));
    return roundedProgram && strokeProgram && shadowProgram;
}

void Rounded(double x, double y, double w, double h, std::uint32_t color,
             bool shadow, float radius, float feather, float spread,
             std::uint32_t shadowColor) {
    if (w == 0 || h == 0) return;
    if (shadow) Shadow(x, y + .5, w, h - .5, spread, shadowColor);
    const float half = radius == 0 ? 0 : .5f;
    const float expanded = radius + half * 2;
    const float inner = std::max(0.f, expanded - feather);
    if (expanded != 0) {
        x -= feather - .5;
        y -= feather;
        h += feather * 1.5;
        w += feather;
    }
    useProgram(roundedProgram);
    u1(0, inner);
    u4(1, float(x) + expanded, float(y) + expanded, float(x + w) - expanded,
       float(y + h) - expanded);
    u1(2, feather);
    Color(color);
    Quad(float(x) + half, float(y) + half, float(x + w - half),
         float(y + h - half));
    glColor4d(1, 1, 1, 1);
    useProgram(0);
}

void DrawBackground(int width, int height, bool nativeFrame, float dpiScale) {
    const float s = dpiScale > 0.0f ? dpiScale : 1.0f;
    glDisable(GL_TEXTURE_2D);
    glDisable(GL_SCISSOR_TEST);
    glAlphaFunc(GL_GREATER, 0);
    glEnable(GL_ALPHA_TEST);
    glMatrixMode(GL_PROJECTION);
    glLoadIdentity();
    glOrtho(0, width, height, 0, -1, 1);
    glMatrixMode(GL_MODELVIEW);
    glLoadIdentity();
    glEnable(GL_BLEND);
    SetAlphaBlend();
    if (nativeFrame) {
        Color(0xFF1A191A);
        Quad(0, 0, float(width), float(height));
        return;
    }
    // Keep the soft panel shadow, without a rectangular shadow over the whole
    // HWND: pixels beyond the panel/shadow stay fully transparent.
    Rounded(13 * s, 13 * s, width - 25 * s, height - 25 * s, 0xFF1A191A, true,
            8.f * s, 1 * s, 8 * s, 0x50000000);
    Stroke(11 * s, 11 * s, width - 21 * s, height - 21 * s, 0xFF222222,
           8 * s, 2 * s, 1 * s);
}

void SetAlphaBlend() {
    blendSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE,
                  GL_ONE_MINUS_SRC_ALPHA);
}

unsigned CreateTexture(HINSTANCE instance, int resourceId, int* width,
                       int* height) {
    HRSRC resource = FindResourceW(instance, MAKEINTRESOURCEW(resourceId),
                                   MAKEINTRESOURCEW(10));
    if (resource == nullptr) return 0;
    const DWORD bytes = SizeofResource(instance, resource);
    auto* data = static_cast<const char*>(LockResource(
        LoadResource(instance, resource)));
    if (data == nullptr || bytes == 0) return 0;
    HGLOBAL memory = GlobalAlloc(GMEM_MOVEABLE, bytes);
    if (memory == nullptr) return 0;
    void* target = GlobalLock(memory);
    std::memcpy(target, data, bytes);
    GlobalUnlock(memory);
    IStream* stream = nullptr;
    if (CreateStreamOnHGlobal(memory, TRUE, &stream) != S_OK) {
        GlobalFree(memory);
        return 0;
    }
    unsigned texture = 0;
    {
        Gdiplus::Bitmap bitmap(stream);
        if (bitmap.GetLastStatus() == Gdiplus::Ok) {
            const int w = static_cast<int>(bitmap.GetWidth());
            const int h = static_cast<int>(bitmap.GetHeight());
            std::vector<std::uint8_t> pixels(
                static_cast<std::size_t>(w) * h * 4);
            Gdiplus::BitmapData locked{};
            Gdiplus::Rect rect(0, 0, w, h);
            if (bitmap.LockBits(&rect, Gdiplus::ImageLockModeRead,
                                PixelFormat32bppARGB, &locked) == Gdiplus::Ok) {
                for (int y = 0; y < h; ++y) {
                    const auto* source =
                        static_cast<const std::uint8_t*>(locked.Scan0) +
                        static_cast<std::ptrdiff_t>(y) * locked.Stride;
                    std::memcpy(&pixels[static_cast<std::size_t>(y) * w * 4],
                                source, static_cast<std::size_t>(w) * 4);
                }
                bitmap.UnlockBits(&locked);
                // GDI+ hands back straight alpha; GL blending expects
                // premultiplied bytes for the layered window.
                for (std::size_t i = 0; i < pixels.size(); i += 4) {
                    const unsigned a = pixels[i + 3];
                    for (int c = 0; c < 3; ++c)
                        pixels[i + c] = static_cast<std::uint8_t>(
                            (pixels[i + c] * a + 127) / 255);
                }
                glGenTextures(1, &texture);
                glBindTexture(GL_TEXTURE_2D, texture);
                glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER,
                                GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER,
                                GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, 0x812F);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, 0x812F);
                // GDI+ PixelFormat32bppARGB hands back BGRA byte order, so
                // upload the channel order it actually provides; using GL_RGBA
                // here turned the logo accent from green into olive.
                constexpr unsigned kGlBgra = 0x80E1u;
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, kGlBgra,
                             GL_UNSIGNED_BYTE, pixels.data());
                glBindTexture(GL_TEXTURE_2D, 0);
                if (width) *width = w;
                if (height) *height = h;
            }
        }
    }
    stream->Release();
    return texture;
}

void ShutdownRenderer() {
    if (roundedProgram) deleteProgram(roundedProgram);
    if (strokeProgram) deleteProgram(strokeProgram);
    if (shadowProgram) deleteProgram(shadowProgram);
    roundedProgram = strokeProgram = shadowProgram = 0;
    if (gdiplusToken) {
        Gdiplus::GdiplusShutdown(gdiplusToken);
        gdiplusToken = 0;
    }
}

}  // namespace vape_ui
