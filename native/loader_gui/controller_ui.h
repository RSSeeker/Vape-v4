#pragma once

#include "controller_model.h"

#include <windows.h>

#include <chrono>
#include <memory>
#include <string>

struct GLFWwindow;
struct ImFont;

namespace vape_ui {
struct UiFonts;
}

// ImGui based loader window.
//
// The loader used to paint a GDI+ bitmap into a layered window. It now owns a
// GLFW/OpenGL 2.1 window and renders the same design with ImGui 1.61, which is
// what the reference launcher does: a transparent rounded panel composited by
// DWM, the same fonts (Latin + merged Han atlas), the same page layout and the
// same caption buttons. Page flow and every user action still go through
// ControllerModel, so the injection pipeline is untouched.
class ControllerUi {
public:
    ControllerUi(HINSTANCE instance, ControllerModel& model);
    ~ControllerUi();

    int run(int showCommand);

private:
    enum class Focus { None, Username, Password };

    static LRESULT CALLBACK windowProc(HWND window, UINT message,
        WPARAM wParam, LPARAM lParam);
    LRESULT handleMessage(UINT message, WPARAM wParam, LPARAM lParam);

    bool createWindow(int showCommand);
    void shutdown();
    void renderFrame();
    void applyDeveloperPageOverride();

    void updateAnimation(float delta);

    void drawPage();
    void drawLogin();
    void drawBrowserAuth();
    void drawMinecraftSelection();
    void drawLoading();
    void drawCachePrompt();
    void drawLoadingComplete();
    void drawOutdated();
    void drawError();
    void drawTransitionMasks();
    void drawChrome();
    void drawLogo();

    ImFont* font(int size, bool bold) const;
    void text(ImFont* face, float x, float y, unsigned color,
        const std::string& value);
    void textCentered(ImFont* face, float y, unsigned color,
        const std::string& value);
    void textWrapped(ImFont* face, float x, float y, float width,
        float lineHeight, unsigned color, const std::string& value,
        float maxHeight = 0.0f);
    // Draws a flat rounded button and reports a click. Returns false when the
    // control is disabled (it still paints, so the layout stays stable).
    bool button(const char* id, float x, float y, float width, float height,
        const std::string& label, bool primary, bool enabled = true);
    bool link(const char* id, float x, float y, float width, float height,
        const std::string& label, unsigned color, ImFont* face);
    // Reference-layout helpers: absolute image draw, centring inside a column,
    // and the two button skins used by the launcher pages.
    void image(unsigned textureId, float x, float y, float width, float height,
        unsigned tint = 0xFFFFFFFF);
    void centeredIn(ImFont* face, float left, float width, float y,
        unsigned color, const std::string& value);
    bool solidButton(const char* id, float x, float y, float width,
        float height, const std::string& label, bool enabled = true);
    bool quietButton(const char* id, float x, float y, float width,
        float height, const std::string& label, bool enabled = true);
    void panel(float x, float y, float width, float height, float radius,
        unsigned fill, unsigned border);

    std::string utf8(const wchar_t* value) const;
    std::string utf8(const std::wstring& value) const;
    void syncInputs();
    void copyErrorReport();

    HINSTANCE instance_{};
    HWND window_{};
    GLFWwindow* glfw_{};
    WNDPROC previousProc_{};
    ControllerModel& model_;
    bool glfwInitialized_{};
    bool imguiInitialized_{};
    bool rendererInitialized_{};
    void* imguiContext_{};

    std::unique_ptr<vape_ui::UiFonts> fonts_;
    unsigned logo_{};
    unsigned maskTop_{};
    unsigned maskBottom_{};
    unsigned maskLeft_{};
    unsigned maskRight_{};
    unsigned roundedRect_{};
    unsigned minimize_{};
    unsigned close_{};
    int logoWidth_{111};
    int logoHeight_{22};

    Focus focus_{Focus::None};
    char usernameBuffer_[64]{};
    char passwordBuffer_[64]{};
    std::wstring syncedUsername_;
    std::wstring syncedPassword_;

    float mouseX_{-1.0f};
    float mouseY_{-1.0f};
    ControllerPage lastPage_{ControllerPage::Login};
    std::chrono::steady_clock::time_point lastFrame_{};
    std::chrono::steady_clock::time_point pageChanged_{};
    double spinnerAccumulator_{};
    double dotClock_{};
    int spinnerIndex_{};
    float spinnerAlpha_[4]{1.0f, 0.55f, 0.1f, 0.0f};
    float logoPosition_{};
    float loadingProgress_{0.05f};
    int previousLoadingStage_{};
};
