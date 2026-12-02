// Render the *production* GDI+ selection page against an inert controller.
// No processes, networking, or injection are performed by this fixture.
#include "controller_ui.h"
#include "launcher_layout.h"
#include "loader_strings.h"

#include <cstdio>
#include <fstream>
#include <vector>

namespace {
std::vector<MinecraftProcess> fixtureProcesses;
ControllerPage fixturePage = ControllerPage::MinecraftSelection;
bool fixtureAutoEnabled = false;
bool fixtureAutoArmed = false;
int fixtureRefreshes = 0, fixtureInjectionCalls = 0;
std::uint32_t fixtureLastPid = 0;

bool pngLooksValid(const char* path, unsigned width = 960, unsigned height = 540) {
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    if (!input || input.tellg() < 8192) return false;
    input.seekg(0);
    unsigned char actual[24]{};
    input.read(reinterpret_cast<char*>(actual), sizeof(actual));
    if (!input) return false;
    const unsigned char expected[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    for (int i = 0; i < 8; ++i) if (actual[i] != expected[i]) return false;
    if (actual[12] != 'I' || actual[13] != 'H' || actual[14] != 'D' || actual[15] != 'R') return false;
    const auto number = [&](int offset) {
        return (static_cast<unsigned>(actual[offset]) << 24) | (static_cast<unsigned>(actual[offset + 1]) << 16)
            | (static_cast<unsigned>(actual[offset + 2]) << 8) | static_cast<unsigned>(actual[offset + 3]);
    };
    return number(16) == width && number(20) == height;
}

bool toggleRendersBothStates() {
    Gdiplus::Bitmap off(L"launcher-start-processes.png");
    Gdiplus::Bitmap on(L"launcher-start-auto-on.png");
    if (off.GetLastStatus() != Gdiplus::Ok || on.GetLastStatus() != Gdiplus::Ok) return false;
    for (int y = 453; y < 477; ++y) {
        for (int x = 850; x < 898; ++x) {
            Gdiplus::Color offPixel, onPixel;
            if (off.GetPixel(x, y, &offPixel) != Gdiplus::Ok || on.GetPixel(x, y, &onPixel) != Gdiplus::Ok) return false;
            if (offPixel.GetValue() != onPixel.GetValue()) return true;
        }
    }
    return false;
}
}

// Only methods referenced by ControllerUi are needed. The real application
// links the production ControllerModel, never these test doubles.
LocalControllerService::~LocalControllerService() = default;
ControllerModel::ControllerModel() = default;
ControllerModel::~ControllerModel() = default;
ControllerPage ControllerModel::page() const { return fixturePage; }
std::wstring ControllerModel::status() const { return {}; }
std::wstring& ControllerModel::username() { return username_; }
std::wstring& ControllerModel::password() { return password_; }
std::vector<MinecraftProcess> ControllerModel::minecraftProcesses() const { return fixtureProcesses; }
void ControllerModel::refreshMinecraftProcesses() { ++fixtureRefreshes; }
bool ControllerModel::startInjection(std::uint32_t pid, bool) {
    ++fixtureInjectionCalls;
    fixtureLastPid = pid;
    return true;
}
bool ControllerModel::autoInjectEnabled() const { return fixtureAutoEnabled; }
bool ControllerModel::autoInjectArmed() const { return fixtureAutoArmed; }
void ControllerModel::setAutoInjectEnabled(bool enabled) { fixtureAutoEnabled = enabled; }
void ControllerModel::beginBrowserAuthentication(void*) {}
void ControllerModel::reopenBrowserAuthentication() {}
void ControllerModel::cancelBrowserAuthentication() {}
void ControllerModel::persistCachePreference(bool) {}
std::wstring ControllerModel::cacheDirectory() const { return {}; }
void ControllerModel::tick() {}
int ControllerModel::loadingStage() const { return 0; }
double ControllerModel::stageElapsedSeconds() const { return 0; }
void ControllerModel::submitCredentialAuthentication() {}

int main() {
    loaderStringsInitialize(L"");
    ControllerModel model;
    ControllerUi ui(GetModuleHandleW(nullptr), model);
    bool ok = ui.renderSelectionPreview(L"launcher-start-empty.png") && pngLooksValid("launcher-start-empty.png");
    fixtureProcesses = {
        {1234, L"Minecraft 26.2 - Fabric + Sodium", false},
        {5678, L"Minecraft 1.21.11", true},
        {9012, L"Minecraft - another game instance", false},
        {3456, L"Minecraft - second page", false}
    };
    ok = ui.renderSelectionPreview(L"launcher-start-processes.png") && pngLooksValid("launcher-start-processes.png") && ok;
    ok = ui.renderSelectionPreview(L"launcher-start-processes-2x.png", 2)
        && pngLooksValid("launcher-start-processes-2x.png", 1920, 1080) && ok;
    fixtureAutoEnabled = fixtureAutoArmed = true;
    ok = ui.renderSelectionPreview(L"launcher-start-auto-on.png") && pngLooksValid("launcher-start-auto-on.png") && ok;
    ok = toggleRendersBothStates() && ok;

    // Dispatch the production window messages against the inert model. No
    // game processes are inspected or injected by these test doubles.
    HWND window = CreateWindowExW(0, L"STATIC", L"", WS_POPUP, 0, 0, 960, 540,
        nullptr, nullptr, GetModuleHandleW(nullptr), nullptr);
    if (!window) {
        std::printf("FAIL: could not create a hidden launcher test window\n");
        ok = false;
    } else {
        ui.attachTestWindow(window);
        fixtureAutoEnabled = fixtureAutoArmed = false;
        const auto expect = [&](bool condition, const char* message) {
            if (!condition) { std::printf("FAIL: %s\n", message); ok = false; }
        };
        const auto click = [&](int x, int y) {
            ui.dispatchTestMessage(WM_LBUTTONDOWN, 0, MAKELPARAM(x, y));
        };
        click(880, 465);
        expect(fixtureAutoEnabled, "toggle enables auto injection");
        click(880, 465);
        expect(!fixtureAutoEnabled, "toggle disables auto injection");
        click(875, 172);
        expect(fixtureRefreshes == 1, "refresh button dispatches");
        click(540, 275);
        expect(fixtureInjectionCalls == 0, "loaded row cannot inject again");
        click(865, 224);
        expect(fixtureInjectionCalls == 1 && fixtureLastPid == 1234, "first action injects the chosen PID");
        click(890, 400);
        click(540, 210);
        expect(fixtureInjectionCalls == 2 && fixtureLastPid == 3456, "pagination selects the second page PID");
        ui.dispatchTestMessage(WM_MOUSEWHEEL, MAKEWPARAM(0, WHEEL_DELTA), 0);
        click(540, 340);
        expect(fixtureInjectionCalls == 3 && fixtureLastPid == 9012, "mouse wheel returns to the first page");

        expect(SetWindowPos(window, nullptr, 0, 0, 1200, 675,
            SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE) != 0, "resize the test window");
        click(1094, 215); // Refresh at 125% scale.
        expect(fixtureRefreshes == 2, "refresh remains clickable after DPI scaling");
        click(1062, 425); // Third action at 125% scale.
        expect(fixtureInjectionCalls == 4 && fixtureLastPid == 9012, "row remains clickable after DPI scaling");
        expect(SetWindowPos(window, nullptr, 0, 0, 1200, 700,
            SWP_NOMOVE | SWP_NOZORDER | SWP_NOACTIVATE) != 0, "resize to a letterboxed client");
        click(1094, 227); // Refresh with 12.5px of vertical letterboxing.
        expect(fixtureRefreshes == 3, "refresh remains clickable with letterboxing");
        click(1062, 437);
        expect(fixtureInjectionCalls == 5 && fixtureLastPid == 9012, "row remains clickable with letterboxing");
        ui.dispatchTestMessage(WM_KEYDOWN, VK_UP, 0);
        ui.dispatchTestMessage(WM_KEYDOWN, VK_RETURN, 0);
        expect(fixtureInjectionCalls == 5, "keyboard does not inject a loaded row");
        ui.dispatchTestMessage(WM_KEYDOWN, VK_UP, 0);
        ui.dispatchTestMessage(WM_KEYDOWN, VK_RETURN, 0);
        expect(fixtureInjectionCalls == 6 && fixtureLastPid == 1234, "keyboard selects and injects a new row");
        ui.dispatchTestMessage(WM_KEYDOWN, VK_F5, 0);
        expect(fixtureRefreshes == 4, "F5 refreshes the process list");
        fixturePage = ControllerPage::LoadingComplete;
        const auto legacy = LauncherLayout::viewport(1200, 700, false);
        click(static_cast<int>(legacy.offsetX + 412 * legacy.scale),
            static_cast<int>(legacy.offsetY + 366 * legacy.scale)); // Center of legacy close button.
        expect(!IsWindow(window), "legacy completion button keeps its hit target after resizing");
        if (IsWindow(window)) DestroyWindow(window);
        ui.attachTestWindow(nullptr);
    }
    std::printf("%s: 16:9 production page, assets, toggle states and inert-window controls\n", ok ? "PASS" : "FAIL");
    return ok ? 0 : 1;
}
