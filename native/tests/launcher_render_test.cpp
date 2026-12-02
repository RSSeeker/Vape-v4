// Render the *production* GDI+ selection page against an inert controller.
// No processes, networking, or injection are performed by this fixture.
#include "controller_ui.h"
#include "loader_strings.h"

#include <cstdio>
#include <fstream>
#include <vector>

namespace {
std::vector<MinecraftProcess> fixtureProcesses;
bool fixtureAutoEnabled = true;
bool fixtureAutoArmed = true;

bool pngLooksValid(const char* path) {
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    if (!input || input.tellg() < 8192) return false;
    input.seekg(0);
    unsigned char actual[8]{};
    input.read(reinterpret_cast<char*>(actual), sizeof(actual));
    const unsigned char expected[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    for (int i = 0; i < 8; ++i) if (actual[i] != expected[i]) return false;
    return true;
}
}

// Only methods referenced by ControllerUi are needed. The real application
// links the production ControllerModel, never these test doubles.
LocalControllerService::~LocalControllerService() = default;
ControllerModel::ControllerModel() = default;
ControllerModel::~ControllerModel() = default;
ControllerPage ControllerModel::page() const { return ControllerPage::MinecraftSelection; }
std::wstring ControllerModel::status() const { return {}; }
std::wstring& ControllerModel::username() { return username_; }
std::wstring& ControllerModel::password() { return password_; }
std::vector<MinecraftProcess> ControllerModel::minecraftProcesses() const { return fixtureProcesses; }
void ControllerModel::refreshMinecraftProcesses() {}
bool ControllerModel::startInjection(std::uint32_t, bool) { return false; }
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
    fixtureAutoEnabled = fixtureAutoArmed = false;
    ok = ui.renderSelectionPreview(L"launcher-start-processes.png") && pngLooksValid("launcher-start-processes.png") && ok;
    std::printf("%s: offscreen production start page, embedded assets and fonts\n", ok ? "PASS" : "FAIL");
    return ok ? 0 : 1;
}
