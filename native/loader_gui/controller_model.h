#pragma once

#include <atomic>
#include <chrono>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "local_controller_service.h"
#include "launcher_preferences.h"

enum class ControllerPage {
    Login,
    BrowserAuth,
    MinecraftSelection,
    Loading,
    CachePrompt,
    LoadingComplete,
    OutdatedLauncher,
    Error
};

struct MinecraftProcess {
    std::uint32_t pid{};
    std::wstring title;
    bool alreadyInjected{};
};

class ControllerModel {
public:
    ControllerModel();
    ~ControllerModel();

    ControllerPage page() const;
    void setPage(ControllerPage value);
    std::wstring status() const;
    void setStatus(std::wstring value);
    // Raw, untranslated failure text reported by the native bootstrap (for
    // example "Native bootstrap failed with code 7"). The UI shows only the
    // localized explanation, but the copy button still includes this line so
    // support reports keep the technical detail.
    std::wstring errorDetail() const;

    std::wstring& username();
    std::wstring& password();
    std::vector<MinecraftProcess> minecraftProcesses() const;

    void refreshMinecraftProcesses();
    bool injectMinecraft(std::uint32_t processId, bool reportFailure = true);
    // Runs injectMinecraft on a worker thread and returns as soon as the job is
    // queued. Manual map injection polls the target for up to ~40 seconds (hijack
    // rendezvous + loader stages), which used to run on the window thread and made
    // Windows mark the loader "Not Responding" before anything happened.
    bool startInjection(std::uint32_t processId, bool reportFailure = true);
    bool injectionRunning() const;
    // Auto injection is off for new installations. When enabled, it watches
    // newly started games; existing Java processes remain manual selections.
    // A saved choice is restored on the next launch.
    bool autoInjectEnabled() const;
    void setAutoInjectEnabled(bool enabled);
    bool autoInjectArmed() const;
    // Browser-based authentication was removed together with its remote
    // www.vape.gg endpoints. These entry points are kept so the UI keeps
    // compiling; none of them issues a network request. The begin call reports a
    // local failure and returns to ControllerPage::Login.
    void beginBrowserAuthentication(void* windowHandle);
    void reopenBrowserAuthentication();
    void cancelBrowserAuthentication();
    void persistCachePreference(bool enabled);
    bool cachePreference() const;
    std::wstring cacheDirectory() const;
    void tick();
    int loadingStage() const;
    double loadingElapsedSeconds() const;
    double stageElapsedSeconds() const;
    void submitCredentialAuthentication();
    void autoLoginToService();
    bool loginToService();

private:
    static std::string httpPost(const wchar_t* host, const wchar_t* path,
        const std::string& body);
    static std::string httpPostJson(const std::wstring& baseUrl,
        const wchar_t* path, const std::string& body);
    static std::string jsonString(const std::string& json, const char* key);
    void initializeAutoInject();
    void tickAutoInject();
    void resetAutoInjectTarget();
    void persistAutoInjectPreference(bool enabled);
    static std::size_t countJavaProcesses();
    static std::vector<std::uint32_t> listJavaProcessIds();

    mutable std::mutex mutex_;
    ControllerPage page_{ControllerPage::Login};
    std::wstring status_;
    std::wstring errorDetail_;
    std::wstring username_;
    std::wstring password_;
    std::vector<MinecraftProcess> minecraftProcesses_;
    std::vector<std::uint32_t> injectedProcesses_;
    std::string accessToken_;
    std::wstring serviceHttpBase_;
    LocalControllerService service_;
    bool cachePreference_{};
    int loadingStage_{};
    std::chrono::steady_clock::time_point loadingStarted_{};
    std::chrono::steady_clock::time_point stageStarted_{};
    std::chrono::steady_clock::time_point lastMinecraftRefresh_{};

    bool autoInjectEnabled_{LauncherPreferences::AutoInjectDefault};
    bool autoInjectArmed_{};
    bool autoInjectDone_{};
    std::uint32_t autoInjectTarget_{};
    int autoInjectAttempts_{};
    std::chrono::steady_clock::time_point autoInjectArmedAt_{};
    std::chrono::steady_clock::time_point lastAutoInjectTick_{};
    std::chrono::steady_clock::time_point lastAutoInjectAttempt_{};
    std::wstring autoInjectError_{};
    // Java processes that already existed when the watchdog armed. They are
    // never injected automatically: switching auto inject on while a game is
    // already running must not attach to that live session, only to a game
    // started afterwards.
    std::vector<std::uint32_t> autoInjectIgnoreIds_{};
    std::thread injectionThread_;
    std::atomic<bool> injectionRunning_{false};
    std::atomic<bool> injectionSucceeded_{false};
};
