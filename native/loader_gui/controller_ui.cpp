#include "controller_ui.h"

#include "loader_strings.h"
#include "resource_ids.h"
#include "ui/ui_fonts.h"
#include "ui/ui_renderer.h"

#include <windows.h>
#include <windowsx.h>
#include <dwmapi.h>

#include <algorithm>
#include <cfloat>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

#include <GL/gl.h>

#define GLFW_EXPOSE_NATIVE_WIN32
#include <GLFW/glfw3.h>
#include <GLFW/glfw3native.h>

#include "imgui.h"
#include "imgui_impl_glfw_gl2.h"

namespace {

constexpr int kWidth = 824;
constexpr int kHeight = 484;
// The whole launcher is enlarged without touching the authored layout: the
// window is created larger, while ImGui keeps the 824x484 logical canvas and
// RenderDrawData stretches it to the frame buffer through DisplayFramebufferScale.
constexpr float kWindowScale = 1.3f;
constexpr int kWindowWidth = static_cast<int>(static_cast<float>(kWidth) * kWindowScale);
constexpr int kWindowHeight = static_cast<int>(static_cast<float>(kHeight) * kWindowScale);
constexpr float kTransitionSeconds = 0.45f;

// ImGui packs colors as 0xAABBGGRR, not 0xAARRGGBB, so every literal goes
// through this helper; otherwise the greens and the blue auth card turn beige.
constexpr ImU32 rgba(int r, int g, int b, int a = 255) {
    return (static_cast<ImU32>(a) << 24) | (static_cast<ImU32>(b) << 16) |
        (static_cast<ImU32>(g) << 8) | static_cast<ImU32>(r);
}

constexpr ImU32 kText = rgba(230, 227, 231);
constexpr ImU32 kTextDim = rgba(154, 151, 156);
constexpr ImU32 kTextDark = rgba(27, 27, 28);
constexpr ImU32 kGreen = rgba(5, 133, 105);
constexpr ImU32 kGreenHover = rgba(30, 159, 130);
constexpr ImU32 kGreenHeld = rgba(18, 146, 118);
constexpr ImU32 kWhite = rgba(255, 255, 255);
constexpr ImU32 kGrey = rgba(125, 125, 125);

std::string narrow(const wchar_t* value) {
    if (value == nullptr) return {};
    const int size = WideCharToMultiByte(CP_UTF8, 0, value, -1, nullptr, 0,
        nullptr, nullptr);
    if (size <= 1) return {};
    std::string result(static_cast<std::size_t>(size - 1), '\0');
    WideCharToMultiByte(CP_UTF8, 0, value, -1, &result[0], size, nullptr, nullptr);
    return result;
}

std::string narrow(const std::wstring& value) {
    return narrow(value.c_str());
}

std::wstring widen(const char* value) {
    if (value == nullptr) return {};
    const int size = MultiByteToWideChar(CP_UTF8, 0, value, -1, nullptr, 0);
    if (size <= 1) return {};
    std::wstring result(static_cast<std::size_t>(size - 1), L'\0');
    MultiByteToWideChar(CP_UTF8, 0, value, -1, &result[0], size);
    return result;
}

std::size_t nextCodepoint(const std::string& text, std::size_t index) {
    ++index;
    while (index < text.size() &&
           (static_cast<unsigned char>(text[index]) & 0xC0) == 0x80) {
        ++index;
    }
    return index;
}

}  // namespace

ControllerUi::ControllerUi(HINSTANCE instance, ControllerModel& model)
    : instance_(instance), model_(model) {}

ControllerUi::~ControllerUi() {
    shutdown();
}

bool ControllerUi::createWindow(int showCommand) {
    if (!glfwInit()) return false;
    glfwInitialized_ = true;

    glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 2);
    glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 1);
    glfwWindowHint(GLFW_DECORATED, GLFW_FALSE);
    glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
    glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
    glfw_ = glfwCreateWindow(kWindowWidth, kWindowHeight, "Vape v4", nullptr, nullptr);
    if (glfw_ == nullptr) return false;
    glfwMakeContextCurrent(glfw_);
    glfwSwapInterval(1);
    window_ = glfwGetWin32Window(glfw_);
    if (window_ == nullptr) return false;

    LONG_PTR windowStyle = GetWindowLongPtrW(window_, GWL_STYLE);
    windowStyle &= ~static_cast<LONG_PTR>(WS_CAPTION | WS_THICKFRAME |
        WS_SYSMENU | WS_MAXIMIZEBOX | WS_POPUP);
    windowStyle |= WS_POPUP | WS_MINIMIZEBOX;
    SetWindowLongPtrW(window_, GWL_STYLE, windowStyle);

    // Per-pixel alpha through DWM instead of WS_EX_LAYERED: the OpenGL frame
    // buffer carries the alpha channel, so the rounded corners and the soft
    // shadow composite against the desktop exactly like the reference build.
    const MARGINS margins{-1, -1, -1, -1};
    DwmExtendFrameIntoClientArea(window_, &margins);
    DWM_BLURBEHIND blur{};
    blur.dwFlags = DWM_BB_ENABLE | DWM_BB_BLURREGION;
    blur.fEnable = TRUE;
    blur.hRgnBlur = CreateRectRgn(0, 0, -1, -1);
    DwmEnableBlurBehindWindow(window_, &blur);
    if (blur.hRgnBlur != nullptr) DeleteObject(blur.hRgnBlur);
    BOOL dark = TRUE;
    DwmSetWindowAttribute(window_, 20, &dark, sizeof(dark));

    SetWindowLongPtrW(window_, GWLP_USERDATA,
        reinterpret_cast<LONG_PTR>(this));
    previousProc_ = reinterpret_cast<WNDPROC>(SetWindowLongPtrW(window_,
        GWLP_WNDPROC, reinterpret_cast<LONG_PTR>(&ControllerUi::windowProc)));
    if (previousProc_ == nullptr) {
        // GLFW hosts its window procedure on the registered window class, so
        // the per-window GWLP_WNDPROC starts out empty. Fall back to the
        // class procedure to keep forwarding input messages to GLFW.
        previousProc_ = reinterpret_cast<WNDPROC>(GetClassLongPtrW(window_, GCLP_WNDPROC));
    }

    RECT workArea{};
    SystemParametersInfoW(SPI_GETWORKAREA, 0, &workArea, 0);
    const int windowX = workArea.left +
        ((workArea.right - workArea.left) - kWindowWidth) / 2;
    const int windowY = workArea.top +
        ((workArea.bottom - workArea.top) - kWindowHeight) / 2;
    SetWindowPos(window_, nullptr, windowX, windowY, kWindowWidth, kWindowHeight,
        SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED);
    glfwShowWindow(glfw_);
    glfwFocusWindow(glfw_);

    if (showCommand == SW_SHOWMINIMIZED) {
        glfwIconifyWindow(glfw_);
    } else if (showCommand != SW_SHOWMINNOACTIVE) {
        ShowWindow(window_, SW_SHOWNORMAL);
    }

    ImGui::CreateContext();
    imguiContext_ = ImGui::GetCurrentContext();
    if (imguiContext_ == nullptr) return false;
    ImGui_ImplGlfwGL2_Init(glfw_, true);
    imguiInitialized_ = true;

    ImGuiIO& io = ImGui::GetIO();
    io.IniFilename = nullptr;
    io.LogFilename = nullptr;
    ImGui::StyleColorsDark();
    ImGuiStyle& style = ImGui::GetStyle();
    style.WindowPadding = ImVec2(0.0f, 0.0f);
    style.WindowBorderSize = 0.0f;
    style.WindowRounding = 0.0f;
    style.ChildBorderSize = 0.0f;
    style.ChildRounding = 0.0f;
    style.FramePadding = ImVec2(14.0f, 9.0f);
    style.FrameRounding = 4.0f;
    style.FrameBorderSize = 0.0f;
    style.ItemSpacing = ImVec2(0.0f, 0.0f);
    style.Colors[ImGuiCol_WindowBg] = ImVec4(0.0f, 0.0f, 0.0f, 0.0f);
    style.Colors[ImGuiCol_FrameBg] = ImVec4(1.0f, 1.0f, 1.0f, 0.04f);
    style.Colors[ImGuiCol_FrameBgHovered] = ImVec4(1.0f, 1.0f, 1.0f, 0.06f);
    style.Colors[ImGuiCol_FrameBgActive] = ImVec4(1.0f, 1.0f, 1.0f, 0.08f);
    style.Colors[ImGuiCol_Text] = ImVec4(0.90f, 0.89f, 0.91f, 1.0f);
    style.Colors[ImGuiCol_TextDisabled] = ImVec4(0.60f, 0.59f, 0.61f, 1.0f);
    style.Colors[ImGuiCol_TextSelectedBg] = ImVec4(0.02f, 0.40f, 0.31f, 0.8f);

    if (!vape_ui::InitRenderer(instance_)) return false;
    rendererInitialized_ = true;

    fonts_ = std::make_unique<vape_ui::UiFonts>();
    if (!vape_ui::BuildFonts(instance_, *fonts_)) return false;

    logo_ = vape_ui::CreateTexture(instance_, IDR_ASSET_LOGO, &logoWidth_,
        &logoHeight_);
    maskTop_ = vape_ui::CreateTexture(instance_, IDR_ASSET_MASK_TOP, nullptr,
        nullptr);
    maskBottom_ = vape_ui::CreateTexture(instance_, IDR_ASSET_MASK_BOTTOM, nullptr,
        nullptr);
    maskLeft_ = vape_ui::CreateTexture(instance_, IDR_ASSET_MASK_LEFT, nullptr,
        nullptr);
    maskRight_ = vape_ui::CreateTexture(instance_, IDR_ASSET_MASK_RIGHT, nullptr,
        nullptr);
    roundedRect_ = vape_ui::CreateTexture(instance_, IDR_ASSET_ROUNDED_RECT,
        nullptr, nullptr);
    minimize_ = vape_ui::CreateTexture(instance_, IDR_ASSET_MINIMIZE, nullptr,
        nullptr);
    close_ = vape_ui::CreateTexture(instance_, IDR_ASSET_CLOSE, nullptr, nullptr);

    lastFrame_ = std::chrono::steady_clock::now();
    pageChanged_ = lastFrame_;
    lastPage_ = model_.page();
    syncInputs();
    return true;
}

void ControllerUi::shutdown() {
    if (imguiInitialized_) {
        ImGui_ImplGlfwGL2_Shutdown();
        imguiInitialized_ = false;
    }
    if (imguiContext_ != nullptr) {
        ImGui::SetCurrentContext(static_cast<ImGuiContext*>(imguiContext_));
        ImGui::DestroyContext();
        imguiContext_ = nullptr;
    }
    if (rendererInitialized_) {
        vape_ui::ShutdownRenderer();
        rendererInitialized_ = false;
    }
    if (glfw_ != nullptr) {
        glfwDestroyWindow(glfw_);
        glfw_ = nullptr;
        window_ = nullptr;
    }
    if (glfwInitialized_) {
        glfwTerminate();
        glfwInitialized_ = false;
    }
}

int ControllerUi::run(int showCommand) {
    if (!createWindow(showCommand)) {
        shutdown();
        return 1;
    }
    while (glfwWindowShouldClose(glfw_) == 0) {
        glfwPollEvents();
        renderFrame();
    }
    shutdown();
    return 0;
}

LRESULT CALLBACK ControllerUi::windowProc(HWND window, UINT message,
        WPARAM wParam, LPARAM lParam) {
    auto* self = reinterpret_cast<ControllerUi*>(
        GetWindowLongPtrW(window, GWLP_USERDATA));
    if (self != nullptr) {
        const LRESULT result = self->handleMessage(message, wParam, lParam);
        if (result != -1) return result;
        if (self->previousProc_ != nullptr) {
            return CallWindowProcW(self->previousProc_, window, message, wParam,
                lParam);
        }
    }
    return DefWindowProcW(window, message, wParam, lParam);
}

LRESULT ControllerUi::handleMessage(UINT message, WPARAM wParam,
        LPARAM lParam) {
    switch (message) {
    case WM_NCHITTEST: {
        // The window has no system frame, so dragging is done here: the whole
        // top strip acts as a caption, except the two chrome capsules, which
        // must stay clickable by ImGui.
        POINT point{GET_X_LPARAM(lParam), GET_Y_LPARAM(lParam)};
        ScreenToClient(window_, &point);
        RECT client{};
        GetClientRect(window_, &client);
        const float scaleX = client.right > 0
            ? static_cast<float>(client.right) / static_cast<float>(kWidth) : 1.0f;
        const float scaleY = client.bottom > 0
            ? static_cast<float>(client.bottom) / static_cast<float>(kHeight) : 1.0f;
        const float x = static_cast<float>(point.x) / scaleX;
        const float y = static_cast<float>(point.y) / scaleY;
        if (x >= 735.0f && x <= 797.0f && y >= 24.0f && y <= 48.0f) {
            return HTCLIENT;
        }
        if (y >= 0.0f && y < 52.0f) return HTCAPTION;
        return HTCLIENT;
    }
    case WM_ERASEBKGND:
        return 1;
    case WM_CLOSE:
        glfwSetWindowShouldClose(glfw_, GLFW_TRUE);
        return 0;
    case WM_DESTROY:
        PostQuitMessage(0);
        return 0;
    default:
        return -1;
    }
}

namespace {
void ApplyDeveloperPageOverrideImpl(ControllerModel& model) {
    char value[32]{};
    const DWORD length = GetEnvironmentVariableA("VAPE_LOADER_FORCE_PAGE",
        value, static_cast<DWORD>(sizeof(value)));
    if (length == 0 || length >= sizeof(value)) return;
    struct Entry { const char* name; ControllerPage page; };
    static const Entry entries[] = {
        {"login", ControllerPage::Login},
        {"browser", ControllerPage::BrowserAuth},
        {"selection", ControllerPage::MinecraftSelection},
        {"loading", ControllerPage::Loading},
        {"cache", ControllerPage::CachePrompt},
        {"complete", ControllerPage::LoadingComplete},
        {"outdated", ControllerPage::OutdatedLauncher},
        {"error", ControllerPage::Error},
    };
    for (const Entry& entry : entries) {
        if (std::strcmp(entry.name, value) == 0) {
            if (model.page() != entry.page) model.setPage(entry.page);
            return;
        }
    }
}
}  // namespace

void ControllerUi::applyDeveloperPageOverride() {
    ApplyDeveloperPageOverrideImpl(model_);
    static bool dumped = false;
    if (dumped) return;
    if (GetEnvironmentVariableA("VAPE_LOADER_DUMP_STATE", nullptr, 0) == 0)
        return;
    dumped = true;
    std::string report = "page=" + std::to_string(static_cast<int>(model_.page()));
    const std::wstring username = model_.username();
    const std::wstring password = model_.password();
    const std::wstring status = model_.status();
    for (const auto* value : {&username, &password, &status}) {
        const std::string utf8 = narrow(*value);
        report += " | " + std::to_string(value->size()) + ":" + utf8;
    }
    const std::string target =
        std::string(std::getenv("TEMP") ? std::getenv("TEMP") : ".") +
        "\\loader-state.txt";
    if (FILE* file = std::fopen(target.c_str(), "wb")) {
        std::fwrite(report.data(), 1, report.size(), file);
        std::fclose(file);
    }
}

void ControllerUi::renderFrame() {
    const auto now = std::chrono::steady_clock::now();
    const float delta = static_cast<float>(std::clamp(
        std::chrono::duration<double>(now - lastFrame_).count(), 0.0, 0.1));
    lastFrame_ = now;

    model_.tick();
    applyDeveloperPageOverride();
    updateAnimation(delta);

    // The layout is authored for the reference 824x484 canvas; the backend
    // keeps that logical size and stretches it into the larger window.
    ImGuiIO& io = ImGui::GetIO();
    io.DisplaySize = ImVec2(static_cast<float>(kWidth),
        static_cast<float>(kHeight));
    // ImGui_ImplGlfwGL2_NewFrame() already calls ImGui::NewFrame(); calling it a
    // second time reset the mouse-click edges and the hovered-window state.
    ImGui_ImplGlfwGL2_NewFrame();
    mouseX_ = io.MousePos.x;
    mouseY_ = io.MousePos.y;

    const ImGuiWindowFlags flags = ImGuiWindowFlags_NoTitleBar |
        ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoMove |
        ImGuiWindowFlags_NoScrollbar | ImGuiWindowFlags_NoScrollWithMouse |
        ImGuiWindowFlags_NoCollapse | ImGuiWindowFlags_NoSavedSettings |
        ImGuiWindowFlags_NoNavFocus;
    ImGui::SetNextWindowPos(ImVec2(0.0f, 0.0f));
    ImGui::SetNextWindowSize(ImVec2(static_cast<float>(kWidth),
        static_cast<float>(kHeight)));
    ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0.0f, 0.0f, 0.0f, 0.0f));
    ImGui::PushStyleVar(ImGuiStyleVar_WindowPadding, ImVec2(0.0f, 0.0f));
    ImGui::Begin("##vape_loader", nullptr, flags);
    ImDrawList* list = ImGui::GetWindowDrawList();
    if (maskLeft_ != 0) {
        list->AddImage(reinterpret_cast<ImTextureID>(static_cast<intptr_t>(maskLeft_)),
            ImVec2(14.0f, 14.0f), ImVec2(168.0f, 199.0f));
    }
    if (maskRight_ != 0) {
        list->AddImage(reinterpret_cast<ImTextureID>(static_cast<intptr_t>(maskRight_)),
            ImVec2(699.0f, 308.0f), ImVec2(810.0f, 470.0f));
    }
    drawLogo();
    drawPage();
    drawChrome();
    ImGui::End();
    ImGui::PopStyleVar();
    ImGui::PopStyleColor();

    ImGui::Render();
    int frameWidth = kWidth;
    int frameHeight = kHeight;
    glfwGetFramebufferSize(glfw_, &frameWidth, &frameHeight);
    const float scaleX = static_cast<float>(frameWidth) / static_cast<float>(kWidth);
    const float scaleY = static_cast<float>(frameHeight) / static_cast<float>(kHeight);
    glViewport(0, 0, frameWidth, frameHeight);
    glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
    glClear(GL_COLOR_BUFFER_BIT);
    vape_ui::DrawBackground(frameWidth, frameHeight, false,
        (scaleX + scaleY) * 0.5f);
    vape_ui::SetAlphaBlend();
    ImGui_ImplGlfwGL2_RenderDrawData(ImGui::GetDrawData());
    glfwSwapBuffers(glfw_);
}

void ControllerUi::updateAnimation(float delta) {
    const ControllerPage page = model_.page();
    const auto now = std::chrono::steady_clock::now();
    if (page != lastPage_) {
        lastPage_ = page;
        pageChanged_ = now;
        if (page == ControllerPage::Loading) {
            loadingProgress_ = 0.05f;
            previousLoadingStage_ = model_.loadingStage();
        }
    }

    dotClock_ += delta;

    float logoTarget = 0.0f;
    if (page == ControllerPage::Login ||
        (page == ControllerPage::MinecraftSelection &&
            !model_.minecraftProcesses().empty())) {
        logoTarget = 1.0f;
    }
    logoPosition_ += (logoTarget - logoPosition_) *
        (1.0f - std::exp(-8.0f * delta));

    if (page == ControllerPage::BrowserAuth) {
        spinnerAccumulator_ += delta;
        while (spinnerAccumulator_ >= 0.020) {
            spinnerAccumulator_ -= 0.020;
            for (int index = 0; index < 4; ++index) {
                spinnerAlpha_[index] += index == spinnerIndex_ ? 0.15f : -0.075f;
                spinnerAlpha_[index] = std::clamp(spinnerAlpha_[index], 0.0f, 1.0f);
            }
            if (spinnerAlpha_[spinnerIndex_] >= 1.0f) {
                spinnerIndex_ = (spinnerIndex_ + 1) % 4;
                spinnerAlpha_[spinnerIndex_] = 0.0f;
            }
        }
    }

    if (page == ControllerPage::Loading) {
        const int stage = model_.loadingStage();
        if (stage != previousLoadingStage_) previousLoadingStage_ = stage;
        const float target = std::max(static_cast<float>(stage) / 29.0f, 0.05f);
        if (loadingProgress_ < target) {
            loadingProgress_ += 0.01f * (1.0f - loadingProgress_ / target);
            loadingProgress_ = std::min(loadingProgress_, target);
        }
    }

}

ImFont* ControllerUi::font(int size, bool bold) const {
    if (fonts_ == nullptr) return nullptr;
    const int clamped = std::clamp(size, 0, 20);
    ImFont* face = bold ? fonts_->bold[clamped] : fonts_->regular[clamped];
    if (face != nullptr) return face;
    // Only certain weights exist per size; fall back to the nearest built one
    // instead of letting a null font reach ImGui's text renderer.
    for (int distance = 1; distance <= 20; ++distance) {
        for (int candidate : {clamped - distance, clamped + distance}) {
            if (candidate < 0 || candidate > 20) continue;
            face = bold ? fonts_->bold[candidate] : fonts_->regular[candidate];
            if (face == nullptr)
                face = bold ? fonts_->regular[candidate] : fonts_->bold[candidate];
            if (face != nullptr) return face;
        }
    }
    return nullptr;
}

void ControllerUi::text(ImFont* face, float x, float y, unsigned color,
        const std::string& value) {
    if (face == nullptr || value.empty()) return;
    ImGui::GetWindowDrawList()->AddText(face, face->FontSize, ImVec2(x, y),
        color, value.c_str());
}

void ControllerUi::textCentered(ImFont* face, float y, unsigned color,
        const std::string& value) {
    if (face == nullptr || value.empty()) return;
    const float width = face->CalcTextSizeA(face->FontSize, FLT_MAX, 0.0f,
        value.c_str()).x;
    text(face, (static_cast<float>(kWidth) - width) * 0.5f, y, color, value);
}

void ControllerUi::textWrapped(ImFont* face, float x, float y, float width,
        float lineHeight, unsigned color, const std::string& value,
        float maxHeight) {
    if (face == nullptr || value.empty()) return;
    std::vector<std::string> lines;
    std::size_t index = 0;
    std::string line;
    while (index < value.size()) {
        if (value[index] == '\r') { ++index; continue; }
        if (value[index] == '\n') {
            lines.push_back(line);
            line.clear();
            ++index;
            continue;
        }
        const std::size_t next = nextCodepoint(value, index);
        const std::string candidate = line + value.substr(index, next - index);
        if (!line.empty() &&
            face->CalcTextSizeA(face->FontSize, FLT_MAX, 0.0f,
                candidate.c_str()).x > width) {
            lines.push_back(line);
            line = value.substr(index, next - index);
        } else {
            line = candidate;
        }
        index = next;
    }
    if (!line.empty()) lines.push_back(line);
    for (std::size_t i = 0; i < lines.size(); ++i) {
        const float lineY = y + static_cast<float>(i) * lineHeight;
        if (maxHeight > 0.0f && lineY + lineHeight > y + maxHeight) break;
        text(face, x, lineY, color, lines[i]);
    }
}

void ControllerUi::panel(float x, float y, float width, float height,
        float radius, unsigned fill, unsigned border) {
    ImDrawList* list = ImGui::GetWindowDrawList();
    list->AddRectFilled(ImVec2(x, y), ImVec2(x + width, y + height), fill,
        radius);
    if (border != 0) {
        list->AddRect(ImVec2(x, y), ImVec2(x + width, y + height), border,
            radius, 15, 1.0f);
    }
}

bool ControllerUi::button(const char* id, float x, float y, float width,
        float height, const std::string& label, bool primary, bool enabled) {
    ImGui::SetCursorScreenPos(ImVec2(x, y));
    const bool pressed = ImGui::InvisibleButton(id, ImVec2(width, height));
    const bool hovered = enabled && ImGui::IsItemHovered();
    const bool held = enabled && ImGui::IsItemActive();
    ImDrawList* list = ImGui::GetWindowDrawList();
    if (primary) {
        const unsigned fill = !enabled ? 0xFF3C3B3D
            : held ? kGreenHeld : (hovered ? kGreenHover : kGreen);
        list->AddRectFilled(ImVec2(x, y), ImVec2(x + width, y + height), fill,
            4.0f);
        ImFont* face = font(12, true);
        const float textWidth = face->CalcTextSizeA(face->FontSize, FLT_MAX,
            0.0f, label.c_str()).x;
        text(face, x + (width - textWidth) * 0.5f,
            y + (height - face->FontSize) * 0.5f, 0xFFF6F6F6, label);
    } else {
        const unsigned fill = !enabled ? 0x08FFFFFF
            : held ? 0x14FFFFFF : (hovered ? 0x0EFFFFFF : 0x06FFFFFF);
        const unsigned borderCol = !enabled ? 0x10FFFFFF
            : (hovered ? 0x2EFFFFFF : 0x1CFFFFFF);
        list->AddRectFilled(ImVec2(x, y), ImVec2(x + width, y + height), fill,
            4.0f);
        list->AddRect(ImVec2(x, y), ImVec2(x + width, y + height), borderCol,
            4.0f, 15, 1.0f);
        ImFont* face = font(11, false);
        const float textWidth = face->CalcTextSizeA(face->FontSize, FLT_MAX,
            0.0f, label.c_str()).x;
        text(face, x + (width - textWidth) * 0.5f,
            y + (height - face->FontSize) * 0.5f, enabled ? kText : kTextDim,
            label);
    }
    return enabled && pressed;
}

bool ControllerUi::link(const char* id, float x, float y, float width,
        float height, const std::string& label, unsigned color, ImFont* face) {
    ImGui::SetCursorScreenPos(ImVec2(x, y));
    const bool pressed = ImGui::InvisibleButton(id, ImVec2(width, height));
    const bool hovered = ImGui::IsItemHovered();
    if (face == nullptr) return pressed;
    const float textWidth = face->CalcTextSizeA(face->FontSize, FLT_MAX, 0.0f,
        label.c_str()).x;
    text(face, x + (width - textWidth) * 0.5f,
        y + (height - face->FontSize) * 0.5f,
        hovered ? kText : color, label);
    return pressed;
}

void ControllerUi::image(unsigned textureId, float x, float y,
        float width, float height, unsigned tint) {
    if (textureId == 0) return;
    ImGui::GetWindowDrawList()->AddImage(
        reinterpret_cast<ImTextureID>(static_cast<intptr_t>(textureId)),
        ImVec2(x, y), ImVec2(x + width, y + height), ImVec2(0, 0),
        ImVec2(1, 1), tint);
}

void ControllerUi::centeredIn(ImFont* face, float left, float width, float y,
        unsigned color, const std::string& value) {
    if (face == nullptr || value.empty()) return;
    const float textWidth = face->CalcTextSizeA(face->FontSize, FLT_MAX, 0.0f,
        value.c_str()).x;
    text(face, left + (width - textWidth) * 0.5f, y, color, value);
}

bool ControllerUi::solidButton(const char* id, float x, float y, float width,
        float height, const std::string& label, bool enabled) {
    ImGui::SetCursorScreenPos(ImVec2(x, y));
    const bool pressed = ImGui::InvisibleButton(id, ImVec2(width, height));
    const bool hovered = enabled && ImGui::IsItemHovered();
    const bool held = enabled && ImGui::IsItemActive();
    ImDrawList* list = ImGui::GetWindowDrawList();
    const ImU32 fill = held ? kGreenHeld : (hovered ? kGreenHover : kGreen);
    list->AddRectFilled(ImVec2(x, y), ImVec2(x + width, y + height), fill,
        4.0f);
    ImFont* face = font(12, false);
    if (face != nullptr) {
        const float textWidth = face->CalcTextSizeA(face->FontSize, FLT_MAX,
            0.0f, label.c_str()).x;
        text(face, x + (width - textWidth) * 0.5f,
            y + (height - face->FontSize) * 0.5f, kWhite, label);
    }
    return enabled && pressed;
}

bool ControllerUi::quietButton(const char* id, float x, float y, float width,
        float height, const std::string& label, bool enabled) {
    ImGui::SetCursorScreenPos(ImVec2(x, y));
    const bool pressed = ImGui::InvisibleButton(id, ImVec2(width, height));
    const bool hovered = enabled && ImGui::IsItemHovered();
    const bool held = enabled && ImGui::IsItemActive();
    ImDrawList* list = ImGui::GetWindowDrawList();
    const ImU32 fill = held ? rgba(255, 255, 255, 0x10)
        : (hovered ? rgba(255, 255, 255, 0x0F) : rgba(255, 255, 255, 0x08));
    const ImU32 border = hovered ? rgba(255, 255, 255, 0x24)
        : rgba(255, 255, 255, 0x18);
    list->AddRectFilled(ImVec2(x, y), ImVec2(x + width, y + height), fill,
        4.0f);
    list->AddRect(ImVec2(x, y), ImVec2(x + width, y + height), border, 4.0f,
        15, 1.0f);
    ImFont* face = font(12, false);
    if (face != nullptr) {
        const float textWidth = face->CalcTextSizeA(face->FontSize, FLT_MAX,
            0.0f, label.c_str()).x;
        text(face, x + (width - textWidth) * 0.5f,
            y + (height - face->FontSize) * 0.5f, kText, label);
    }
    return enabled && pressed;
}

void ControllerUi::drawLogo() {
    if (logo_ == 0) return;
    // The reference keeps the mark on every page except the browser card, and
    // only the login / selection layouts slide it up.
    if (model_.page() == ControllerPage::BrowserAuth) return;
    const float slide = std::clamp(logoPosition_, 0.0f, 1.0f);
    const float x = (static_cast<float>(kWidth) -
        static_cast<float>(logoWidth_)) * 0.5f;
    image(logo_, x, 182.0f - 80.0f * slide,
        static_cast<float>(logoWidth_), static_cast<float>(logoHeight_));
}

void ControllerUi::drawPage() {
    switch (model_.page()) {
    case ControllerPage::Login: drawLogin(); break;
    case ControllerPage::BrowserAuth: drawBrowserAuth(); break;
    case ControllerPage::MinecraftSelection: drawMinecraftSelection(); break;
    case ControllerPage::Loading: drawLoading(); break;
    case ControllerPage::CachePrompt: drawCachePrompt(); break;
    case ControllerPage::LoadingComplete: drawLoadingComplete(); break;
    case ControllerPage::OutdatedLauncher: drawOutdated(); break;
    case ControllerPage::Error: drawError(); break;
    }
}

void ControllerUi::drawLogin() {
    syncInputs();
    // Credentials layout from the reference: a single centred column, the
    // title above it, and the buttons below.
    centeredIn(font(14, true), 278.0f, 268.0f, 198.0f, rgba(209, 217, 230),
        narrow(ls(Ls::Login)));

    ImGuiStyle& style = ImGui::GetStyle();
    const ImVec4 frameBg = style.Colors[ImGuiCol_FrameBg];
    const ImVec4 frameBgHovered = style.Colors[ImGuiCol_FrameBgHovered];
    const ImVec4 frameBgActive = style.Colors[ImGuiCol_FrameBgActive];
    const ImVec4 borderColor = style.Colors[ImGuiCol_Border];
    const ImVec4 textColor = style.Colors[ImGuiCol_Text];
    const ImVec2 framePadding = style.FramePadding;
    const float frameRounding = style.FrameRounding;
    const float frameBorder = style.FrameBorderSize;
    style.Colors[ImGuiCol_FrameBg] = ImVec4(1.0f, 1.0f, 1.0f, 0.02f);
    style.Colors[ImGuiCol_FrameBgHovered] = ImVec4(1.0f, 1.0f, 1.0f, 0.04f);
    style.Colors[ImGuiCol_FrameBgActive] = ImVec4(1.0f, 1.0f, 1.0f, 0.05f);
    style.Colors[ImGuiCol_Border] = ImVec4(1.0f, 1.0f, 1.0f, 0.07f);
    style.Colors[ImGuiCol_Text] = ImVec4(0.80f, 0.80f, 0.84f, 1.0f);
    style.FramePadding = ImVec2(16.0f, 10.0f);
    style.FrameRounding = 6.0f;
    style.FrameBorderSize = 1.0f;

    ImGui::PushFont(font(12, false));
    ImGui::PushItemWidth(268.0f);
    ImGui::SetCursorScreenPos(ImVec2(278.0f, 230.0f));
    if (ImGui::InputText("##username", usernameBuffer_,
            sizeof(usernameBuffer_), 0)) {
        model_.username() = widen(usernameBuffer_);
        syncedUsername_ = model_.username();
        focus_ = Focus::Username;
    }
    ImGui::SetCursorScreenPos(ImVec2(278.0f, 268.0f));
    if (ImGui::InputText("##password", passwordBuffer_,
            sizeof(passwordBuffer_), ImGuiInputTextFlags_Password)) {
        model_.password() = widen(passwordBuffer_);
        syncedPassword_ = model_.password();
        focus_ = Focus::Password;
    }
    ImGui::PopItemWidth();
    ImGui::PopFont();
    if (usernameBuffer_[0] == '\0') {
        text(font(12, false), 294.0f, 240.0f, kGrey,
            narrow(ls(Ls::UsernameEmail)));
    }
    if (passwordBuffer_[0] == '\0') {
        text(font(12, false), 294.0f, 278.0f, kGrey, narrow(ls(Ls::Password)));
    }
    style.Colors[ImGuiCol_FrameBg] = frameBg;
    style.Colors[ImGuiCol_FrameBgHovered] = frameBgHovered;
    style.Colors[ImGuiCol_FrameBgActive] = frameBgActive;
    style.Colors[ImGuiCol_Border] = borderColor;
    style.Colors[ImGuiCol_Text] = textColor;
    style.FramePadding = framePadding;
    style.FrameRounding = frameRounding;
    style.FrameBorderSize = frameBorder;

    if (solidButton("##login", 302.0f, 316.0f, 220.0f, 34.0f,
            narrow(ls(Ls::Login)), !model_.username().empty())) {
        model_.submitCredentialAuthentication();
    }

    ImDrawList* list = ImGui::GetWindowDrawList();
    const ImU32 lineColor = rgba(41, 42, 45);
    list->AddLine(ImVec2(302.0f, 368.0f), ImVec2(398.0f, 368.0f), lineColor);
    list->AddLine(ImVec2(426.0f, 368.0f), ImVec2(522.0f, 368.0f), lineColor);
    textCentered(font(12, false), 360.0f, kGrey, narrow(ls(Ls::Or)));

    if (quietButton("##browserlogin", 302.0f, 380.0f, 220.0f, 32.0f,
            narrow(ls(Ls::BrowserLogin)))) {
        model_.beginBrowserAuthentication(window_);
    }
}

void ControllerUi::drawBrowserAuth() {
    ImDrawList* list = ImGui::GetWindowDrawList();
    list->AddRectFilled(ImVec2(266.0f, 54.0f), ImVec2(534.0f, 406.0f),
        rgba(227, 237, 250), 6.0f);
    image(maskTop_, 276.0f, 54.0f, 268.0f, 210.0f);
    image(maskBottom_, 276.0f, 372.0f, 91.0f, 46.0f);
    centeredIn(font(16, true), 278.0f, 268.0f, 146.0f, rgba(20, 19, 23),
        narrow(ls(Ls::LoggingIn)));
    image(roundedRect_, 376.0f, 170.0f, 80.0f, 80.0f);

    const ImVec2 dots[4] = {
        ImVec2(400.0f, 194.0f), ImVec2(418.0f, 194.0f),
        ImVec2(418.0f, 212.0f), ImVec2(400.0f, 212.0f)};
    const double phase = std::fmod(dotClock_ / 0.14, 4.0);
    for (int index = 0; index < 4; ++index) {
        const double distance = std::fmod(static_cast<double>(index) - phase +
            4.0, 4.0);
        const float alpha = static_cast<float>(std::clamp(1.0 - distance * 0.28,
            0.18, 1.0));
        list->AddRectFilled(dots[index], ImVec2(dots[index].x + 12.0f,
            dots[index].y + 12.0f),
            rgba(28, 27, 31, static_cast<int>(alpha * 255.0f)), 2.0f);
    }

    centeredIn(font(12, true), 278.0f, 268.0f, 276.0f, kTextDark,
        narrow(ls(Ls::FollowBrowser)));
    if (link("##reopen", 344.0f, 316.0f, 76.0f, 20.0f,
            narrow(ls(Ls::Reopen)), rgba(46, 120, 227), font(12, false))) {
        model_.reopenBrowserAuthentication();
    }
    if (link("##cancel", 428.0f, 316.0f, 52.0f, 20.0f,
            narrow(ls(Ls::Cancel)), rgba(204, 0, 0), font(12, false))) {
        model_.cancelBrowserAuthentication();
    }
}

void ControllerUi::drawMinecraftSelection() {
    const auto processes = model_.minecraftProcesses();
    if (processes.empty()) {
        centeredIn(font(15, false), 292.0f, 240.0f, 242.0f, kGrey,
            narrow(ls(Ls::MinecraftNotFound)));
        centeredIn(font(15, false), 292.0f, 240.0f, 257.0f, kGrey,
            narrow(ls(Ls::OpenMinecraftFirst)));
        const std::wstring status = model_.status();
        if (!status.empty()) {
            centeredIn(font(10, false), 200.0f, 424.0f, 282.0f, kTextDim,
                narrow(status));
        }
        return;
    }

    centeredIn(font(15, false), 292.0f, 240.0f, 154.0f, kText,
        narrow(ls(Ls::SelectMinecraft)));
    centeredIn(font(12, false), 292.0f, 240.0f, 176.0f, kTextDim,
        narrow(ls(Ls::EnsureGameLoaded)));

    ImDrawList* list = ImGui::GetWindowDrawList();
    float rowY = 200.0f;
    int index = 0;
    for (const auto& process : processes) {
        if (rowY + 48.0f > 410.0f) break;
        const ImVec2 rowMin(252.0f, rowY);
        const ImVec2 rowMax(572.0f, rowY + 48.0f);
        ImGui::SetCursorScreenPos(rowMin);
        ImGui::PushID(index++);
        const bool pressed = ImGui::InvisibleButton("##row",
            ImVec2(320.0f, 48.0f));
        const bool hovered = ImGui::IsItemHovered() && !process.alreadyInjected;
        ImGui::PopID();
        list->AddRectFilled(rowMin, rowMax,
            process.alreadyInjected ? rgba(30, 30, 32)
                : (hovered ? rgba(56, 56, 60) : rgba(38, 38, 41)), 4.0f);
        list->AddRect(rowMin, rowMax,
            hovered ? rgba(92, 92, 98) : rgba(59, 59, 64), 4.0f, 15, 1.0f);
        text(font(15, false), 268.0f, rowY + 6.0f,
            process.alreadyInjected ? rgba(126, 122, 128) : kWhite,
            narrow(process.title));
        char pid[32]{};
        std::snprintf(pid, sizeof(pid), "PID %lu",
            static_cast<unsigned long>(process.pid));
        text(font(12, false), 268.0f, rowY + 27.0f,
            process.alreadyInjected ? rgba(126, 122, 128) : rgba(163, 163, 170),
            pid);
        if (process.alreadyInjected) {
            text(font(12, false), 500.0f, rowY + 17.0f, rgba(126, 122, 128),
                narrow(ls(Ls::Injected)));
        }
        if (pressed && !process.alreadyInjected) {
            model_.startInjection(process.pid);
            break;
        }
        rowY += 58.0f;
    }
}

void ControllerUi::drawLoading() {
    ImDrawList* list = ImGui::GetWindowDrawList();
    const float trackX = 292.0f;
    const float trackY = 265.0f;
    const float trackWidth = 240.0f;
    list->AddRectFilled(ImVec2(trackX, trackY),
        ImVec2(trackX + trackWidth, trackY + 6.0f), rgba(20, 20, 20), 3.0f);
    const float filled = trackWidth *
        std::clamp(loadingProgress_, 0.0f, 1.0f);
    if (filled > 0.0f) {
        list->AddRectFilled(ImVec2(trackX, trackY),
            ImVec2(trackX + filled, trackY + 6.0f), rgba(3, 102, 79), 3.0f);
    }
    if (model_.stageElapsedSeconds() > 5.0) {
        text(font(12, true), 41.0f, 362.0f, kWhite,
            narrow(ls(Ls::Stage)) + " " +
            std::to_string(model_.loadingStage()) + "/29");
    }
    if (model_.stageElapsedSeconds() > 10.0) {
        textWrapped(font(12, false), 41.0f, 380.0f, 700.0f, 15.0f,
            rgba(255, 255, 255, 102), narrow(ls(Ls::StageTakingLong)), 60.0f);
    }
}

void ControllerUi::drawCachePrompt() {
    centeredIn(font(12, true), 252.0f, 320.0f, 232.0f, kWhite,
        narrow(ls(Ls::CachePrompt)));
    centeredIn(font(12, false), 252.0f, 320.0f, 249.0f, rgba(204, 204, 204),
        narrow(ls(Ls::FilesStoredIn)));
    centeredIn(font(12, false), 252.0f, 320.0f, 266.0f, rgba(204, 204, 204),
        narrow(model_.cacheDirectory()));
    if (solidButton("##cacheyes", 354.0f, 298.0f, 56.0f, 30.0f,
            narrow(ls(Ls::Yes)))) {
        model_.persistCachePreference(true);
        model_.setPage(ControllerPage::LoadingComplete);
    }
    if (solidButton("##cacheno", 414.0f, 298.0f, 56.0f, 30.0f,
            narrow(ls(Ls::No)))) {
        model_.persistCachePreference(false);
        model_.setPage(ControllerPage::LoadingComplete);
    }
}

void ControllerUi::drawLoadingComplete() {
    centeredIn(font(14, false), 252.0f, 320.0f, 234.0f, rgba(204, 204, 204),
        narrow(ls(Ls::LoadedComplete)));
    centeredIn(font(14, false), 252.0f, 320.0f, 252.0f, rgba(204, 204, 204),
        narrow(ls(Ls::OpenGuiHint)));
    if (solidButton("##closewindow", 356.0f, 286.0f, 112.0f, 36.0f, narrow(ls(Ls::CloseWindow)))) {
        glfwSetWindowShouldClose(glfw_, GLFW_TRUE);
    }
}

void ControllerUi::drawOutdated() {
    centeredIn(font(12, true), 252.0f, 320.0f, 262.0f, rgba(204, 51, 51),
        narrow(ls(Ls::LauncherOutdated)));
    centeredIn(font(12, true), 252.0f, 320.0f, 278.0f, rgba(204, 51, 51),
        narrow(ls(Ls::RedownloadFromSite)));
}

void ControllerUi::drawError() {
    const std::wstring status = model_.status();
    textWrapped(font(12, true), 252.0f, 240.0f, 320.0f, 16.0f,
        rgba(204, 51, 51), narrow(status), 96.0f);
    if (solidButton("##copyerror", 356.0f, 284.0f, 112.0f, 36.0f, narrow(ls(Ls::CopyError)))) {
        copyErrorReport();
    }
    const std::wstring detail = model_.errorDetail();
    if (!detail.empty()) {
        textWrapped(font(9, false), 252.0f, 336.0f, 320.0f, 13.0f,
            rgba(122, 118, 124), narrow(detail), 60.0f);
    }
}

void ControllerUi::drawTransitionMasks() {
    const double elapsed = std::chrono::duration<double>(
        std::chrono::steady_clock::now() - pageChanged_).count();
    if (elapsed >= kTransitionSeconds || elapsed < 0.0) return;
    const float t = static_cast<float>(elapsed / kTransitionSeconds);
    const int alpha = static_cast<int>(255.0f * (1.0f - t));
    ImDrawList* list = ImGui::GetWindowDrawList();
    if (maskLeft_ != 0) {
        const float x = -154.0f * t;
        list->AddImage(reinterpret_cast<ImTextureID>(static_cast<intptr_t>(maskLeft_)),
            ImVec2(x, 149.0f), ImVec2(x + 154.0f, 334.0f), ImVec2(0, 0),
            ImVec2(1, 1), IM_COL32(255, 255, 255, alpha));
    }
    if (maskRight_ != 0) {
        const float x = 713.0f + 111.0f * t;
        list->AddImage(reinterpret_cast<ImTextureID>(static_cast<intptr_t>(maskRight_)),
            ImVec2(x, 161.0f), ImVec2(x + 111.0f, 323.0f), ImVec2(0, 0),
            ImVec2(1, 1), IM_COL32(255, 255, 255, alpha));
    }
}

void ControllerUi::drawChrome() {
    ImDrawList* list = ImGui::GetWindowDrawList();

    ImGui::SetCursorScreenPos(ImVec2(735.0f, 24.0f));
    const bool minimizePressed = ImGui::InvisibleButton("##minimize",
        ImVec2(30.0f, 24.0f));
    const bool minimizeHovered = ImGui::IsItemHovered();
    ImGui::SetCursorScreenPos(ImVec2(767.0f, 24.0f));
    const bool closePressed = ImGui::InvisibleButton("##close",
        ImVec2(30.0f, 24.0f));
    const bool closeHovered = ImGui::IsItemHovered();

    const ImU32 minimizeFill = minimizeHovered ? IM_COL32(255, 255, 255, 0x18)
        : IM_COL32(255, 255, 255, 0x04);
    const ImU32 closeFill = closeHovered ? IM_COL32(255, 255, 255, 0x18)
        : IM_COL32(255, 255, 255, 0x04);
    list->AddRectFilled(ImVec2(735.0f, 24.0f), ImVec2(765.0f, 48.0f),
        minimizeFill, 10.0f);
    list->AddRectFilled(ImVec2(767.0f, 24.0f), ImVec2(797.0f, 48.0f),
        closeFill, 10.0f);
    if (minimize_ != 0) {
        list->AddImage(reinterpret_cast<ImTextureID>(static_cast<intptr_t>(minimize_)),
            ImVec2(748.0f, 35.0f), ImVec2(756.0f, 37.0f), ImVec2(0, 0),
            ImVec2(1, 1), minimizeHovered ? IM_COL32_WHITE
                : IM_COL32(255, 255, 255, 0x99));
    }
    if (close_ != 0) {
        list->AddImage(reinterpret_cast<ImTextureID>(static_cast<intptr_t>(close_)),
            ImVec2(777.0f, 32.0f), ImVec2(785.0f, 40.0f), ImVec2(0, 0),
            ImVec2(1, 1), closeHovered ? IM_COL32_WHITE
                : IM_COL32(255, 255, 255, 0x99));
    }
    if (minimizePressed) {
        glfwIconifyWindow(glfw_);
    }
    if (closePressed) {
        glfwSetWindowShouldClose(glfw_, GLFW_TRUE);
    }
}

std::string ControllerUi::utf8(const wchar_t* value) const {
    return narrow(value);
}

std::string ControllerUi::utf8(const std::wstring& value) const {
    return narrow(value);
}

void ControllerUi::syncInputs() {
    if (model_.username() != syncedUsername_) {
        syncedUsername_ = model_.username();
        const std::string value = narrow(syncedUsername_);
        std::strncpy(usernameBuffer_, value.c_str(), sizeof(usernameBuffer_) - 1);
        usernameBuffer_[sizeof(usernameBuffer_) - 1] = '\0';
    }
    if (model_.password() != syncedPassword_) {
        syncedPassword_ = model_.password();
        const std::string value = narrow(syncedPassword_);
        std::strncpy(passwordBuffer_, value.c_str(), sizeof(passwordBuffer_) - 1);
        passwordBuffer_[sizeof(passwordBuffer_) - 1] = '\0';
    }
}

void ControllerUi::copyErrorReport() {
    int stage = model_.loadingStage();
    const std::wstring raw = model_.errorDetail();
    const std::wstring message = model_.status();
    std::wstring body = raw;
    if (!message.empty() && message != raw) {
        if (!body.empty()) body += L"\r\n";
        body += message;
    }
    const std::wstring text = ls(Ls::Stage) + std::to_wstring(stage) +
        L"\r\nError start\r\n====================\r\n" + body +
        L"\r\n====================\r\nError end";
    const SIZE_T bytes = (text.size() + 1) * sizeof(wchar_t);
    HGLOBAL memory = GlobalAlloc(GMEM_MOVEABLE, bytes);
    if (memory == nullptr) return;
    void* target = GlobalLock(memory);
    if (target != nullptr) {
        std::memcpy(target, text.c_str(), bytes);
        GlobalUnlock(memory);
    }
    if (OpenClipboard(window_)) {
        EmptyClipboard();
        SetClipboardData(CF_UNICODETEXT, memory);
        CloseClipboard();
        memory = nullptr;
    }
    if (memory != nullptr) GlobalFree(memory);
}
