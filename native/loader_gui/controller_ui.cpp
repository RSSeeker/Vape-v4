#include "controller_ui.h"
#include "resource_ids.h"
#include "loader_strings.h"
#include "brand_version.h"
#include "launcher_layout.h"

// GDI+ headers reference IStream/PROPID from objidl.h, which WIN32_LEAN_AND_MEAN
// strips from windows.h; include the COM headers explicitly before gdiplus.
#include <objidl.h>

#include <shellapi.h>
#include <shlwapi.h>
#include <windowsx.h>

#include <algorithm>
#include <cmath>
#include <cstring>

namespace {
constexpr float CanvasWidth = LauncherLayout::Width;
constexpr float CanvasHeight = LauncherLayout::Height;
constexpr UINT WM_CONTROLLER_STATE = WM_APP + 41;

struct ResourceView {
    const void* data{};
    DWORD size{};
};

ResourceView resourceView(HINSTANCE instance, int resourceId) {
    HRSRC resource = FindResourceW(instance, MAKEINTRESOURCEW(resourceId), RT_RCDATA);
    HGLOBAL loaded = resource == nullptr ? nullptr : LoadResource(instance, resource);
    return {loaded == nullptr ? nullptr : LockResource(loaded),
        resource == nullptr ? 0 : SizeofResource(instance, resource)};
}

void addRoundedPath(Gdiplus::GraphicsPath& path, float x, float y,
                    float width, float height, float radius) {
    const float diameter = radius * 2.0f;
    path.AddArc(x, y, diameter, diameter, 180.0f, 90.0f);
    path.AddArc(x + width - diameter, y, diameter, diameter, 270.0f, 90.0f);
    path.AddArc(x + width - diameter, y + height - diameter, diameter, diameter, 0.0f, 90.0f);
    path.AddArc(x, y + height - diameter, diameter, diameter, 90.0f, 90.0f);
    path.CloseFigure();
}
}

ControllerUi::ControllerUi(HINSTANCE instance, ControllerModel& model)
    : instance_(instance), model_(model) {
    Gdiplus::GdiplusStartupInput input;
    if (Gdiplus::GdiplusStartup(&gdiplusToken_, &input, nullptr) == Gdiplus::Ok) {
        fonts_ = std::make_unique<Gdiplus::PrivateFontCollection>();
        const ResourceView regular = resourceView(instance_, IDR_ASSET_PROXIMA_REGULAR);
        const ResourceView semibold = resourceView(instance_, IDR_ASSET_PROXIMA_SEMIBOLD);
        if (regular.data != nullptr && regular.size != 0) {
            fonts_->AddMemoryFont(regular.data, static_cast<INT>(regular.size));
        }
        if (semibold.data != nullptr && semibold.size != 0) {
            fonts_->AddMemoryFont(semibold.data, static_cast<INT>(semibold.size));
        }
    }
    logo_ = loadImage(IDR_ASSET_LOGO);
    eclipseBackground_ = loadImage(IDR_ASSET_ECLIPSE_BACKGROUND);
    inevitableWordmark_ = loadImage(IDR_ASSET_INEVITABLE_WORDMARK);
    maskTop_ = loadImage(IDR_ASSET_MASK_TOP);
    maskBottom_ = loadImage(IDR_ASSET_MASK_BOTTOM);
    maskLeft_ = loadImage(IDR_ASSET_MASK_LEFT);
    maskRight_ = loadImage(IDR_ASSET_MASK_RIGHT);
    roundedRect_ = loadImage(IDR_ASSET_ROUNDED_RECT);
}

ControllerUi::~ControllerUi() {
    logo_.reset();
    eclipseBackground_.reset();
    inevitableWordmark_.reset();
    maskTop_.reset();
    maskBottom_.reset();
    maskLeft_.reset();
    maskRight_.reset();
    roundedRect_.reset();
    for (IStream* stream : imageStreams_) stream->Release();
    imageStreams_.clear();
    fonts_.reset();
    if (gdiplusToken_) Gdiplus::GdiplusShutdown(gdiplusToken_);
}

std::unique_ptr<Gdiplus::Image> ControllerUi::loadImage(int resourceId) {
    const ResourceView resource = resourceView(instance_, resourceId);
    if (resource.data == nullptr || resource.size == 0) return {};
    IStream* stream = SHCreateMemStream(static_cast<const BYTE*>(resource.data), resource.size);
    if (stream == nullptr) return {};
    auto image = std::make_unique<Gdiplus::Image>(stream);
    if (image->GetLastStatus() != Gdiplus::Ok) {
        image.reset();
        stream->Release();
        return {};
    }
    imageStreams_.push_back(stream);
    return image;
}

int ControllerUi::run(int showCommand) {
    WNDCLASSEXW klass{sizeof(klass)};
    klass.style = CS_HREDRAW | CS_VREDRAW;
    klass.lpfnWndProc = windowProc;
    klass.hInstance = instance_;
    klass.hCursor = LoadCursorW(nullptr, IDC_ARROW);
    // Load the product icon embedded as resource ID 300 in the GUI resources;
    // fall back to the generic application icon if unavailable.
    klass.hIcon = LoadIconW(instance_, MAKEINTRESOURCEW(300));
    if (klass.hIcon == nullptr) {
        klass.hIcon = LoadIconW(nullptr, IDI_APPLICATION);
    }
    klass.hIconSm = klass.hIcon;
    klass.lpszClassName = L"InevitableClientController";
    RegisterClassExW(&klass);

    const UINT dpi = GetDpiForSystem();
    const int clientWidth = MulDiv(824, dpi, 96);
    const int clientHeight = MulDiv(484, dpi, 96);
    RECT bounds{0, 0, clientWidth, clientHeight};
    AdjustWindowRectExForDpi(&bounds, WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU |
        WS_MINIMIZEBOX, FALSE, 0, dpi);
    window_ = CreateWindowExW(0, klass.lpszClassName, INEVITABLE_TITLE_W,
        WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU | WS_MINIMIZEBOX,
        CW_USEDEFAULT, CW_USEDEFAULT, bounds.right - bounds.left,
        bounds.bottom - bounds.top, nullptr, nullptr, instance_, this);
    if (!window_) return 1;
    lastFrame_ = std::chrono::steady_clock::now();
    pageChanged_ = lastFrame_;
    lastPage_ = model_.page();
    SetTimer(window_, 1, 16, nullptr);
    ShowWindow(window_, showCommand);
    UpdateWindow(window_);

    MSG message{};
    while (GetMessageW(&message, nullptr, 0, 0) > 0) {
        TranslateMessage(&message);
        DispatchMessageW(&message);
    }
    return static_cast<int>(message.wParam);
}

LRESULT CALLBACK ControllerUi::windowProc(HWND window, UINT message,
                                          WPARAM wParam, LPARAM lParam) {
    ControllerUi* self = reinterpret_cast<ControllerUi*>(
        GetWindowLongPtrW(window, GWLP_USERDATA));
    if (message == WM_NCCREATE) {
        const auto* create = reinterpret_cast<CREATESTRUCTW*>(lParam);
        self = static_cast<ControllerUi*>(create->lpCreateParams);
        self->window_ = window;
        SetWindowLongPtrW(window, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(self));
    }
    return self ? self->handleMessage(message, wParam, lParam)
                : DefWindowProcW(window, message, wParam, lParam);
}

bool ControllerUi::hit(float logicalX, float logicalY, float x, float y,
                       float width, float height) const {
    return logicalX >= x && logicalX <= x + width &&
        logicalY >= y && logicalY <= y + height;
}

bool ControllerUi::pointerIn(float x, float y, float width, float height) const {
    return hit(mouseX_, mouseY_, x, y, width, height);
}

void ControllerUi::updateFrame() {
    const auto now = std::chrono::steady_clock::now();
    const double delta = std::clamp(std::chrono::duration<double>(now - lastFrame_).count(),
        0.0, 0.1);
    lastFrame_ = now;
    model_.tick();

    const ControllerPage page = model_.page();
    if (page != lastPage_) {
        lastPage_ = page;
        pageChanged_ = now;
        if (page == ControllerPage::Loading) {
            loadingProgress_ = 0.05f;
            previousLoadingStage_ = model_.loadingStage();
        }
    }

    float logoTarget = page == ControllerPage::Login ? 1.0f : 0.0f;
    if (page == ControllerPage::MinecraftSelection && !model_.minecraftProcesses().empty()) {
        logoTarget = 1.0f;
    }
    logoPosition_ += (logoTarget - logoPosition_) *
        static_cast<float>(1.0 - std::exp(-8.0 * delta));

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

    if (page == ControllerPage::MinecraftSelection) {
        // Process discovery runs every second; clamp if games disappear while
        // the user is on a later page. A PID is resolved again before Enter.
        selectionPage_ = LauncherLayout::clampPage(selectionPage_, model_.minecraftProcesses().size());
    }
    InvalidateRect(window_, nullptr, FALSE);
}

void ControllerUi::drawTransitionMasks(Gdiplus::Graphics& graphics) {
    const double elapsed = std::chrono::duration<double>(
        std::chrono::steady_clock::now() - pageChanged_).count();
    if (elapsed >= 0.45 || elapsed < 0.0) return;
    const float t = static_cast<float>(elapsed / 0.45);
    const float opacity = 1.0f - t;
    Gdiplus::ColorMatrix matrix{{
        {1, 0, 0, 0, 0}, {0, 1, 0, 0, 0}, {0, 0, 1, 0, 0},
        {0, 0, 0, opacity, 0}, {0, 0, 0, 0, 1}}};
    Gdiplus::ImageAttributes attributes;
    attributes.SetColorMatrix(&matrix);
    if (maskLeft_ && maskLeft_->GetLastStatus() == Gdiplus::Ok) {
        const float x = -154.0f * t;
        graphics.DrawImage(maskLeft_.get(), Gdiplus::RectF(x, 149, 154, 185),
            0, 0, 154, 185, Gdiplus::UnitPixel, &attributes);
    }
    if (maskRight_ && maskRight_->GetLastStatus() == Gdiplus::Ok) {
        const float x = 713.0f + 111.0f * t;
        graphics.DrawImage(maskRight_.get(), Gdiplus::RectF(x, 161, 111, 162),
            0, 0, 111, 162, Gdiplus::UnitPixel, &attributes);
    }
}

LRESULT ControllerUi::handleMessage(UINT message, WPARAM wParam, LPARAM lParam) {
    switch (message) {
    case WM_PAINT:
        paint();
        return 0;
    case WM_ERASEBKGND:
        return 1;
    case WM_CONTROLLER_STATE:
        InvalidateRect(window_, nullptr, FALSE);
        return 0;
    case WM_TIMER:
        if (wParam == 1) updateFrame();
        return 0;
    case WM_MOUSEMOVE: {
        mouseX_ = static_cast<float>(GET_X_LPARAM(lParam)) / scaleX_;
        mouseY_ = static_cast<float>(GET_Y_LPARAM(lParam)) / scaleY_;
        if (!trackingMouse_) {
            TRACKMOUSEEVENT tracking{sizeof(tracking), TME_LEAVE, window_, 0};
            TrackMouseEvent(&tracking);
            trackingMouse_ = true;
        }
        InvalidateRect(window_, nullptr, FALSE);
        return 0;
    }
    case WM_MOUSELEAVE:
        mouseX_ = mouseY_ = -1.0f;
        trackingMouse_ = false;
        InvalidateRect(window_, nullptr, FALSE);
        return 0;
    case WM_MOUSEWHEEL:
        if (model_.page() == ControllerPage::MinecraftSelection) {
            const auto count = model_.minecraftProcesses().size();
            selectionPage_ = LauncherLayout::clampPage(selectionPage_, count);
            if (GET_WHEEL_DELTA_WPARAM(wParam) < 0 && selectionPage_ + 1 < LauncherLayout::pageCount(count)) {
                ++selectionPage_;
            } else if (GET_WHEEL_DELTA_WPARAM(wParam) > 0 && selectionPage_ > 0) {
                --selectionPage_;
            }
            selectionFocus_ = SelectionFocus::None;
            InvalidateRect(window_, nullptr, FALSE);
        }
        return 0;
    case WM_LBUTTONDOWN: {
        const float x = static_cast<float>(GET_X_LPARAM(lParam)) / scaleX_;
        const float y = static_cast<float>(GET_Y_LPARAM(lParam)) / scaleY_;
        const auto page = model_.page();
        if (page == ControllerPage::Login) {
            if (hit(x, y, 278, 183, 268, 36)) focus_ = Focus::Username;
            else if (hit(x, y, 278, 231, 268, 36)) focus_ = Focus::Password;
            else if (hit(x, y, 328, 399, 160, 28))
                model_.beginBrowserAuthentication(window_);
            else if (hit(x, y, 352, 302.4f, 112.8f, 36) &&
                     !model_.username().empty()) {
                model_.submitCredentialAuthentication();
            }
            else focus_ = Focus::None;
        } else if (page == ControllerPage::BrowserAuth) {
            if (hit(x, y, 363, 306, 50, 25)) model_.reopenBrowserAuthentication();
            else if (hit(x, y, 420, 306, 50, 25)) model_.cancelBrowserAuthentication();
        } else if (page == ControllerPage::MinecraftSelection) {
            const auto processes = model_.minecraftProcesses();
            selectionPage_ = LauncherLayout::clampPage(selectionPage_, processes.size());
            const auto target = LauncherLayout::selectionHit(x, y, processes.size(), selectionPage_);
            switch (target.action) {
            case LauncherLayout::Action::Refresh:
                selectionFocus_ = SelectionFocus::Refresh;
                model_.refreshMinecraftProcesses();
                break;
            case LauncherLayout::Action::ToggleAuto:
                selectionFocus_ = SelectionFocus::AutoInject;
                model_.setAutoInjectEnabled(!model_.autoInjectEnabled());
                break;
            case LauncherLayout::Action::PreviousPage:
                --selectionPage_;
                selectionFocus_ = SelectionFocus::None;
                break;
            case LauncherLayout::Action::NextPage:
                ++selectionPage_;
                selectionFocus_ = SelectionFocus::None;
                break;
            case LauncherLayout::Action::Inject:
                selectionFocus_ = SelectionFocus::Process;
                selectedProcessId_ = processes[target.processIndex].pid;
                if (!processes[target.processIndex].alreadyInjected) {
                    // Injection is asynchronous; never block the UI thread.
                    model_.startInjection(selectedProcessId_);
                }
                break;
            case LauncherLayout::Action::None: break;
            }
        } else if (page == ControllerPage::LoadingComplete && hit(x, y, 356, 348, 112, 36)) {
            DestroyWindow(window_);
        } else if (page == ControllerPage::Error) {
            if (hit(x, y, 356, 410, 112, 36)) {
                // status() already carries the raw technical line above the
                // localized explanation, so it is what support needs.
                const std::wstring detail = model_.status();
                const auto text = ls(Ls::Stage) + std::to_wstring(model_.loadingStage()) +
                    L"\r\nError start\r\n====================\r\n" + detail +
                    L"\r\n====================\r\nError end";
                const SIZE_T bytes = (text.size() + 1) * sizeof(wchar_t);
                HGLOBAL memory = GlobalAlloc(GMEM_MOVEABLE, bytes);
                if (memory) {
                    void* target = GlobalLock(memory);
                    memcpy(target, text.c_str(), bytes);
                    GlobalUnlock(memory);
                    if (OpenClipboard(window_)) {
                        EmptyClipboard();
                        SetClipboardData(CF_UNICODETEXT, memory);
                        CloseClipboard();
                        memory = nullptr;
                    }
                    if (memory) GlobalFree(memory);
                }
            }
        }
        SetFocus(window_);
        InvalidateRect(window_, nullptr, FALSE);
        return 0;
    }
    case WM_CHAR: {
        if (model_.page() != ControllerPage::Login) return 0;
        std::wstring* field = focus_ == Focus::Username ? &model_.username()
            : focus_ == Focus::Password ? &model_.password() : nullptr;
        if (!field) return 0;
        if (wParam == VK_BACK) {
            if (!field->empty()) field->pop_back();
        } else if (wParam >= 32 && wParam != 127 &&
                   field->size() < (focus_ == Focus::Username ? 49u : 255u)) {
            field->push_back(static_cast<wchar_t>(wParam));
        }
        InvalidateRect(window_, nullptr, FALSE);
        return 0;
    }
    case WM_KEYDOWN:
        if (model_.page() == ControllerPage::Login) {
            if (wParam == VK_TAB) {
                focus_ = focus_ == Focus::Username ? Focus::Password : Focus::Username;
            } else if (wParam == VK_RETURN && !model_.username().empty()) {
                model_.submitCredentialAuthentication();
            } else if (wParam == 'V' && (GetKeyState(VK_CONTROL) & 0x8000) != 0 &&
                       focus_ != Focus::None && OpenClipboard(window_)) {
                const HANDLE data = GetClipboardData(CF_UNICODETEXT);
                if (data) {
                    const auto* value = static_cast<const wchar_t*>(GlobalLock(data));
                    if (value) {
                        auto& target = focus_ == Focus::Username ? model_.username() : model_.password();
                        const std::size_t limit = focus_ == Focus::Username ? 49u : 255u;
                        target.append(value, std::min<std::size_t>(wcslen(value), limit - target.size()));
                        GlobalUnlock(data);
                    }
                }
                CloseClipboard();
            }
            InvalidateRect(window_, nullptr, FALSE);
        } else if (model_.page() == ControllerPage::MinecraftSelection) {
            // A held Enter/Space must not repeatedly toggle auto injection.
            if ((wParam != VK_RETURN && wParam != VK_SPACE) || (lParam & (1L << 30)) == 0) {
                selectionKey(wParam);
                InvalidateRect(window_, nullptr, FALSE);
            }
        }
        return 0;
    case WM_DPICHANGED: {
        const auto* suggested = reinterpret_cast<RECT*>(lParam);
        SetWindowPos(window_, nullptr, suggested->left, suggested->top,
            suggested->right - suggested->left, suggested->bottom - suggested->top,
            SWP_NOACTIVATE | SWP_NOZORDER);
        return 0;
    }
    case WM_DESTROY:
        KillTimer(window_, 1);
        model_.cancelBrowserAuthentication();
        PostQuitMessage(0);
        return 0;
    default:
        return DefWindowProcW(window_, message, wParam, lParam);
    }
}

void ControllerUi::selectionKey(WPARAM key) {
    const auto processes = model_.minecraftProcesses();
    const std::size_t count = processes.size();
    selectionPage_ = LauncherLayout::clampPage(selectionPage_, count);
    auto current = std::find_if(processes.begin(), processes.end(), [this](const MinecraftProcess& process) {
        return process.pid == selectedProcessId_;
    });
    const auto focusVisibleProcess = [&]() {
        const std::size_t first = selectionPage_ * LauncherLayout::RowsPerPage;
        if (first < count) selectedProcessId_ = processes[first].pid;
    };

    if (key == VK_F5) {
        selectionFocus_ = SelectionFocus::Refresh;
        model_.refreshMinecraftProcesses();
    } else if (key == VK_TAB) {
        const bool backwards = (GetKeyState(VK_SHIFT) & 0x8000) != 0;
        if (!backwards) {
            if (selectionFocus_ == SelectionFocus::Refresh)
                selectionFocus_ = count ? SelectionFocus::Process : SelectionFocus::AutoInject;
            else if (selectionFocus_ == SelectionFocus::Process)
                selectionFocus_ = SelectionFocus::AutoInject;
            else selectionFocus_ = SelectionFocus::Refresh;
        } else {
            if (selectionFocus_ == SelectionFocus::AutoInject)
                selectionFocus_ = count ? SelectionFocus::Process : SelectionFocus::Refresh;
            else if (selectionFocus_ == SelectionFocus::Process)
                selectionFocus_ = SelectionFocus::Refresh;
            else selectionFocus_ = SelectionFocus::AutoInject;
        }
        if (selectionFocus_ == SelectionFocus::Process) {
            const std::size_t first = selectionPage_ * LauncherLayout::RowsPerPage;
            const std::size_t last = std::min(count, first + LauncherLayout::RowsPerPage);
            const auto visible = std::find_if(processes.begin() + first, processes.begin() + last,
                [this](const MinecraftProcess& process) { return process.pid == selectedProcessId_; });
            if (visible == processes.begin() + last) focusVisibleProcess();
        }
    } else if ((key == VK_UP || key == VK_DOWN) && count) {
        std::size_t index = selectionPage_ * LauncherLayout::RowsPerPage;
        if (selectionFocus_ == SelectionFocus::Process && current != processes.end()) {
            index = static_cast<std::size_t>(current - processes.begin());
            if (key == VK_UP && index > 0) --index;
            else if (key == VK_DOWN && index + 1 < count) ++index;
        }
        selectedProcessId_ = processes[index].pid;
        selectionPage_ = index / LauncherLayout::RowsPerPage;
        selectionFocus_ = SelectionFocus::Process;
    } else if (key == VK_PRIOR || key == VK_NEXT) {
        if (key == VK_PRIOR && selectionPage_ > 0) --selectionPage_;
        if (key == VK_NEXT && selectionPage_ + 1 < LauncherLayout::pageCount(count)) ++selectionPage_;
        if (count) {
            focusVisibleProcess();
            selectionFocus_ = SelectionFocus::Process;
        }
    } else if (key == VK_RETURN || key == VK_SPACE) {
        if (selectionFocus_ == SelectionFocus::Refresh) model_.refreshMinecraftProcesses();
        else if (selectionFocus_ == SelectionFocus::AutoInject)
            model_.setAutoInjectEnabled(!model_.autoInjectEnabled());
        else if (selectionFocus_ == SelectionFocus::Process && current != processes.end()
                && !current->alreadyInjected) model_.startInjection(current->pid);
    }
}

void ControllerUi::paint() {
    PAINTSTRUCT paint{};
    HDC target = BeginPaint(window_, &paint);
    RECT client{};
    GetClientRect(window_, &client);
    const int width = client.right - client.left;
    const int height = client.bottom - client.top;
    HDC bufferDc = CreateCompatibleDC(target);
    HBITMAP buffer = CreateCompatibleBitmap(target, width, height);
    const auto previous = SelectObject(bufferDc, buffer);
    {
        Gdiplus::Graphics graphics(bufferDc);
        graphics.SetSmoothingMode(Gdiplus::SmoothingModeAntiAlias);
        graphics.SetInterpolationMode(Gdiplus::InterpolationModeHighQualityBicubic);
        graphics.SetTextRenderingHint(Gdiplus::TextRenderingHintAntiAliasGridFit);
        scaleX_ = static_cast<float>(width) / CanvasWidth;
        scaleY_ = static_cast<float>(height) / CanvasHeight;
        graphics.ScaleTransform(scaleX_, scaleY_);
        Gdiplus::SolidBrush background(Gdiplus::Color(255, 13, 10, 22));
        graphics.FillRectangle(&background, 0.0f, 0.0f, CanvasWidth, CanvasHeight);
        Gdiplus::SolidBrush accent(Gdiplus::Color(255, 142, 92, 192));
        graphics.FillRectangle(&accent, 0.0f, 0.0f, CanvasWidth, 3.0f);
        Gdiplus::Pen frame(Gdiplus::Color(255, 51, 39, 65), 1.0f);
        graphics.DrawRectangle(&frame, 12.0f, 14.0f, CanvasWidth - 24.0f, CanvasHeight - 28.0f);

        switch (model_.page()) {
        case ControllerPage::Login: drawLogin(graphics); break;
        case ControllerPage::BrowserAuth: drawBrowserAuth(graphics); break;
        case ControllerPage::MinecraftSelection: drawMinecraftSelection(graphics); break;
        case ControllerPage::Loading: drawLoading(graphics); break;
        case ControllerPage::CachePrompt: drawCachePrompt(graphics); break;
        case ControllerPage::LoadingComplete: drawLoadingComplete(graphics); break;
        case ControllerPage::OutdatedLauncher: drawOutdated(graphics); break;
        case ControllerPage::Error: drawError(graphics); break;
        }
        // The remade starting screen supplies its own artwork and controls.
        if (model_.page() != ControllerPage::MinecraftSelection) drawTransitionMasks(graphics);
    } // Flush and release GDI+ before copying or deleting its backing DC.

    BitBlt(target, 0, 0, width, height, bufferDc, 0, 0, SRCCOPY);
    SelectObject(bufferDc, previous);
    DeleteObject(buffer);
    DeleteDC(bufferDc);
    EndPaint(window_, &paint);
}

void ControllerUi::drawRoundedRect(Gdiplus::Graphics& graphics, float x, float y,
                                   float width, float height, float radius,
                                   Gdiplus::Color fill, Gdiplus::Color border) {
    Gdiplus::GraphicsPath path;
    addRoundedPath(path, x, y, width, height, radius);
    Gdiplus::SolidBrush brush(fill);
    graphics.FillPath(&brush, &path);
    if (border.GetA() != 0) {
        Gdiplus::Pen pen(border, 1.0f);
        graphics.DrawPath(&pen, &path);
    }
}

// Truncates a string to fit the given pixel width, appending an ellipsis.
// Uses GDI+ MeasureString with binary search so CJK/wide glyphs are measured
// correctly (a per-character estimate under-cuts wide characters and the
// ellipsis gets clipped by the draw box).
std::wstring ControllerUi::ellipsize(Gdiplus::Graphics& graphics,
                                     const std::wstring& text, float fontSize,
                                     float maxWidth) const {
    if (text.empty() || maxWidth <= 0.0f) return text;
    Gdiplus::FontFamily loaded[4];
    int found = 0;
    if (fonts_) fonts_->GetFamilies(4, loaded, &found);
    const Gdiplus::FontFamily* family = Gdiplus::FontFamily::GenericSansSerif();
    for (int index = 0; index < found; ++index) {
        wchar_t familyName[LF_FACESIZE]{};
        loaded[index].GetFamilyName(familyName);
        if (std::wstring(familyName).find(L"Semi") != std::wstring::npos) {
            family = &loaded[index];
            break;
        }
    }
    Gdiplus::Font font(family, fontSize, Gdiplus::FontStyleRegular,
        Gdiplus::UnitPixel);
    Gdiplus::StringFormat format;
    format.SetFormatFlags(Gdiplus::StringFormatFlagsNoWrap);
    const Gdiplus::RectF layout(0, 0, 100000.0f, 100.0f);

    Gdiplus::RectF measuredFull;
    if (graphics.MeasureString(text.c_str(), static_cast<INT>(text.size()),
            &font, layout, &format, &measuredFull) != Gdiplus::Ok
            || measuredFull.Width <= maxWidth) {
        return text;
    }

    // Leave a small safety margin so the ellipsis is never clipped by the
    // draw box (measurement and rendering can differ by a pixel or two).
    const float safeWidth = maxWidth - 4.0f;
    // Binary search the longest prefix that fits together with the ellipsis.
    const std::wstring ellipsis = L"\u2026";
    size_t low = 0;
    size_t high = text.size();
    while (low < high) {
        const size_t mid = low + (high - low + 1) / 2;
        const std::wstring candidate = text.substr(0, mid) + ellipsis;
        Gdiplus::RectF measured;
        if (graphics.MeasureString(candidate.c_str(),
                static_cast<INT>(candidate.size()), &font, layout, &format,
                &measured) == Gdiplus::Ok && measured.Width <= safeWidth) {
            low = mid;
        } else {
            high = mid - 1;
        }
    }
    if (low == 0) return ellipsis;
    return text.substr(0, low) + ellipsis;
}

std::vector<std::wstring> ControllerUi::wrapLines(Gdiplus::Graphics& graphics,
        const std::wstring& text, const Gdiplus::Font& font, float maxWidth) const {
    std::vector<std::wstring> lines;
    if (text.empty() || maxWidth <= 0.0f) {
        lines.push_back(text);
        return lines;
    }

    // Measure one string with the same font used for drawing.
    const auto measure = [&](const std::wstring& value) {
        Gdiplus::RectF bounds(0.0f, 0.0f, 0.0f, 0.0f);
        graphics.MeasureString(value.c_str(), static_cast<INT>(value.size()),
            &font, Gdiplus::PointF(0.0f, 0.0f), &bounds);
        return bounds.Width;
    };

    // Characters that end a segment: CJK sentence punctuation, a few closing
    // brackets, ASCII punctuation and whitespace. A break is only allowed right
    // after one of them, so a sentence is never split in the middle of a word
    // or phrase. Opening brackets/quotes are deliberately excluded so a line
    // never ends right before the text they introduce.
    const std::wstring breakChars = L"，。！？；：、）】》」』…—,.!?;: \t";
    // When a line is broken at punctuation the trailing punctuation is dropped
    // so the line does not end with a dangling ， 。 etc.
    const std::wstring trimChars = L"，。！？；：、…—,.!?;: \t";
    const auto trimLine = [&](std::wstring& value) {
        while (!value.empty() && trimChars.find(value.back()) != std::wstring::npos) {
            value.pop_back();
        }
    };

    std::vector<std::wstring> paragraphs;
    std::wstring current;
    for (const wchar_t character : text) {
        if (character == L'\r') continue;
        if (character == L'\n') {
            paragraphs.push_back(current);
            current.clear();
        } else {
            current.push_back(character);
        }
    }
    paragraphs.push_back(current);

    for (const std::wstring& paragraph : paragraphs) {
        if (paragraph.empty()) {
            lines.push_back(std::wstring());
            continue;
        }
        // Split into breakable segments first.
        std::vector<std::wstring> segments;
        std::wstring segment;
        for (const wchar_t character : paragraph) {
            segment.push_back(character);
            if (breakChars.find(character) != std::wstring::npos) {
                segments.push_back(segment);
                segment.clear();
            }
        }
        if (!segment.empty()) segments.push_back(segment);

        std::wstring line;
        for (const std::wstring& piece : segments) {
            const std::wstring candidate = line + piece;
            if (!line.empty() && measure(candidate) > maxWidth) {
                trimLine(line);
                if (!line.empty()) lines.push_back(line);
                line = piece;
            } else {
                line = candidate;
            }
            // A single segment may still be wider than the line; fall back to
            // breaking it character by character.
            while (measure(line) > maxWidth && line.size() > 1) {
                std::size_t fit = line.size() - 1;
                while (fit > 1 && measure(line.substr(0, fit)) > maxWidth) --fit;
                std::wstring head = line.substr(0, fit);
                trimLine(head);
                if (!head.empty()) lines.push_back(head);
                line = line.substr(fit);
            }
        }
        if (!line.empty()) lines.push_back(line);
    }
    if (lines.empty()) lines.push_back(std::wstring());
    return lines;
}

void ControllerUi::drawText(Gdiplus::Graphics& graphics, const std::wstring& text,
                            float x, float y, float width, float height, float size,
                            Gdiplus::Color color, bool semibold,
                            Gdiplus::StringAlignment alignment, bool wrap) {
    Gdiplus::FontFamily loaded[4];
    int found = 0;
    if (fonts_) fonts_->GetFamilies(4, loaded, &found);
    const Gdiplus::FontFamily* family = Gdiplus::FontFamily::GenericSansSerif();
    for (int index = 0; index < found; ++index) {
        wchar_t familyName[LF_FACESIZE]{};
        loaded[index].GetFamilyName(familyName);
        const std::wstring name(familyName);
        const bool isSemibold = name.find(L"Lt") != std::wstring::npos ||
            name.find(L"Semi") != std::wstring::npos;
        if (isSemibold == semibold) {
            family = &loaded[index];
            break;
        }
    }
    Gdiplus::Font font(family, size, Gdiplus::FontStyleRegular,
        Gdiplus::UnitPixel);
    Gdiplus::SolidBrush brush(color);
    Gdiplus::StringFormat format;
    format.SetAlignment(alignment);
    format.SetLineAlignment(Gdiplus::StringAlignmentCenter);
    format.SetFormatFlags(Gdiplus::StringFormatFlagsNoWrap);
    if (!wrap) {
        const Gdiplus::RectF box(x, y, width, height);
        graphics.DrawString(text.c_str(), static_cast<INT>(text.size()), &font, box, &format, &brush);
        return;
    }

    const std::vector<std::wstring> lines = wrapLines(graphics, text, font, width);
    const float lineHeight = size * 1.45f;
    const float totalHeight = lineHeight * static_cast<float>(lines.size());
    float lineY = y + (height - totalHeight) * 0.5f;
    for (const std::wstring& line : lines) {
        const Gdiplus::RectF box(x, lineY, width, lineHeight);
        graphics.DrawString(line.c_str(), static_cast<INT>(line.size()), &font, box, &format, &brush);
        lineY += lineHeight;
    }
}

void ControllerUi::drawLogo(Gdiplus::Graphics& graphics, float y) {
    if (logo_ && logo_->GetLastStatus() == Gdiplus::Ok) {
        graphics.DrawImage(logo_.get(), 294.0f, y + 2.0f, 200.0f, 40.0f);
    }
    drawText(graphics, L"V" INEVITABLE_VERSION_W, 501.0f, y + 11.0f, 62.0f, 22.0f, 12.0f,
        Gdiplus::Color(255, 210, 210, 210), true);
}

void ControllerUi::drawLogin(Gdiplus::Graphics& graphics) {
    drawLogo(graphics, 182.0f - 80.0f * logoPosition_);
    const auto input = [&](float y, const std::wstring& placeholder,
                           const std::wstring& value, bool password, bool focused) {
        drawRoundedRect(graphics, 278, y, 268, 36, 6,
            Gdiplus::Color(255, 20, 20, 20),
            focused ? Gdiplus::Color(255, 47, 47, 47)
                    : Gdiplus::Color(255, 33, 33, 33));
        std::wstring shown = password && !value.empty() ? std::wstring(value.size(), L'*') : value;
        if (shown.empty()) shown = placeholder;
        drawText(graphics, shown, 294, y, 236, 36, 13,
            value.empty() ? Gdiplus::Color(255, 103, 103, 103)
                          : Gdiplus::Color(255, 193, 193, 193));
        const auto blink = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count() / 500;
        if (focused && (blink & 1) == 0) {
            const float caretX = 294.0f + std::min(224.0f,
                static_cast<float>(shown.empty() ? 0 : shown.size()) * 6.8f);
            Gdiplus::Pen caret(Gdiplus::Color(255, 194, 194, 194), 1.0f);
            graphics.DrawLine(&caret, caretX, y + 10, caretX, y + 26);
        }
    };
    input(183, ls(Ls::UsernameEmail), model_.username(), false, focus_ == Focus::Username);
    input(231, ls(Ls::Password), model_.password(), true, focus_ == Focus::Password);
    const bool enabled = !model_.username().empty();
    const bool loginHover = enabled && pointerIn(352, 302.4f, 112.8f, 36);
    drawRoundedRect(graphics, 352, 302.4f, 112.8f, 36, 3,
        enabled ? (loginHover ? Gdiplus::Color(255, 138, 138, 138)
                              : Gdiplus::Color(255, 101, 101, 101))
                : Gdiplus::Color(255, 51, 51, 51));
    drawText(graphics, ls(Ls::Login), 352, 302.4f, 112.8f, 36, 13,
        enabled ? Gdiplus::Color(255, 224, 224, 224) : Gdiplus::Color(255, 114, 114, 114), true,
        Gdiplus::StringAlignmentCenter);

    Gdiplus::Pen line(Gdiplus::Color(255, 33, 33, 33), 1.0f);
    graphics.DrawLine(&line, 278.0f, 374.0f, 392.0f, 374.0f);
    graphics.DrawLine(&line, 432.0f, 374.0f, 546.0f, 374.0f);
    drawText(graphics, ls(Ls::Or), 392, 362, 40, 24, 12,
        Gdiplus::Color(255, 190, 190, 190), true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::BrowserLogin), 328, 399, 160, 28, 12,
        pointerIn(328, 399, 160, 28) ? Gdiplus::Color(255, 139, 139, 139)
                                    : Gdiplus::Color(255, 112, 112, 112),
        true, Gdiplus::StringAlignmentCenter);
    const auto status = model_.status();
    if (!status.empty()) drawText(graphics, status, 250, 438, 324, 24, 12,
        Gdiplus::Color(255, 96, 96, 96), false, Gdiplus::StringAlignmentCenter);
}

void ControllerUi::drawBrowserAuth(Gdiplus::Graphics& graphics) {
    Gdiplus::GraphicsPath cardClip;
    addRoundedPath(cardClip, 278, 66, 268, 352, 6);
    Gdiplus::Region previousClip;
    graphics.GetClip(&previousClip);
    graphics.SetClip(&cardClip, Gdiplus::CombineModeReplace);
    Gdiplus::SolidBrush panel(Gdiplus::Color(255, 236, 236, 236));
    graphics.FillRectangle(&panel, 278.0f, 66.0f, 268.0f, 352.0f);
    if (maskTop_ && maskTop_->GetLastStatus() == Gdiplus::Ok)
        graphics.DrawImage(maskTop_.get(), 276.0f, 54.0f, 268.0f, 210.0f);
    if (maskBottom_ && maskBottom_->GetLastStatus() == Gdiplus::Ok)
        graphics.DrawImage(maskBottom_.get(), 276.0f, 372.0f, 91.0f, 46.0f);
    graphics.SetClip(&previousClip, Gdiplus::CombineModeReplace);

    drawText(graphics, ls(Ls::LoggingIn), 278, 103, 268, 40, 18,
        Gdiplus::Color(255, 20, 20, 20), true, Gdiplus::StringAlignmentCenter);
    if (roundedRect_ && roundedRect_->GetLastStatus() == Gdiplus::Ok)
        graphics.DrawImage(roundedRect_.get(), 376.0f, 170.0f, 80.0f, 80.0f);
    constexpr float spinnerX[4]{400, 418, 418, 400};
    constexpr float spinnerY[4]{194, 194, 212, 212};
    for (int index = 0; index < 4; ++index) {
        const BYTE shade = static_cast<BYTE>(214.0f * (1.0f - spinnerAlpha_[index]));
        Gdiplus::SolidBrush square(Gdiplus::Color(255, shade, shade, shade));
        graphics.FillRectangle(&square, spinnerX[index], spinnerY[index], 12.0f, 12.0f);
    }

    drawText(graphics, ls(Ls::FollowBrowser), 300, 272, 224, 40, 13,
        Gdiplus::Color(255, 20, 20, 20), true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::Reopen), 363, 306, 50, 25, 13,
        pointerIn(363, 306, 50, 25) ? Gdiplus::Color(255, 104, 104, 104)
                                    : Gdiplus::Color(255, 133, 133, 133),
        true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::Cancel), 420, 306, 50, 25, 13,
        pointerIn(420, 306, 50, 25) ? Gdiplus::Color(255, 68, 68, 68)
                                    : Gdiplus::Color(255, 85, 85, 85),
        true, Gdiplus::StringAlignmentCenter);
    const auto status = model_.status();
    if (!status.empty()) drawText(graphics, status, 300, 340, 224, 24, 11,
        Gdiplus::Color(255, 96, 96, 96), false, Gdiplus::StringAlignmentCenter);
}

void ControllerUi::drawMinecraftSelection(Gdiplus::Graphics& graphics) {
    using namespace LauncherLayout;
    const auto processes = model_.minecraftProcesses();
    const std::size_t page = clampPage(selectionPage_, processes.size());

    // A single embedded, offline image establishes the lunar artwork on the
    // page the user actually sees at startup. No network request is needed.
    if (eclipseBackground_ && eclipseBackground_->GetLastStatus() == Gdiplus::Ok) {
        graphics.DrawImage(eclipseBackground_.get(), Gdiplus::RectF(0, 0, Width, Height),
            0.0f, 0.0f, static_cast<float>(eclipseBackground_->GetWidth()),
            static_cast<float>(eclipseBackground_->GetHeight()), Gdiplus::UnitPixel);
    } else {
        Gdiplus::SolidBrush fallback(Gdiplus::Color(255, 13, 9, 25));
        graphics.FillRectangle(&fallback, 0.0f, 0.0f, Width, Height);
    }
    Gdiplus::LinearGradientBrush sideShade(Gdiplus::PointF(300, 0), Gdiplus::PointF(824, 0),
        Gdiplus::Color(0, 7, 4, 15), Gdiplus::Color(220, 7, 4, 15));
    graphics.FillRectangle(&sideShade, 300.0f, 0.0f, 524.0f, Height);
    Gdiplus::LinearGradientBrush bottomShade(Gdiplus::PointF(0, 285), Gdiplus::PointF(0, 484),
        Gdiplus::Color(0, 7, 4, 15), Gdiplus::Color(225, 7, 4, 15));
    graphics.FillRectangle(&bottomShade, 0.0f, 285.0f, 415.0f, 199.0f);

    // Soft halo behind the supplied purple wordmark, keeping its dark edges
    // legible over the moon without modifying the artwork itself.
    Gdiplus::GraphicsPath haloPath;
    haloPath.AddEllipse(30.0f, 14.0f, 316.0f, 150.0f);
    Gdiplus::PathGradientBrush halo(&haloPath);
    halo.SetCenterColor(Gdiplus::Color(105, 187, 151, 224));
    Gdiplus::Color haloEdge(0, 187, 151, 224);
    INT haloColors = 1;
    halo.SetSurroundColors(&haloEdge, &haloColors);
    graphics.FillPath(&halo, &haloPath);
    if (inevitableWordmark_ && inevitableWordmark_->GetLastStatus() == Gdiplus::Ok) {
        graphics.DrawImage(inevitableWordmark_.get(), 48.0f, 38.0f, 270.0f, 101.6f);
    } else {
        drawText(graphics, L"INEVITABLE", 48, 52, 280, 64, 32,
            Gdiplus::Color(255, 226, 209, 249), true);
    }
    drawRoundedRect(graphics, 48, 335, 133, 24, 12,
        Gdiplus::Color(150, 41, 29, 59), Gdiplus::Color(150, 137, 101, 174));
    drawText(graphics, ls(Ls::LauncherEyebrow), 57, 335, 115, 24, 9,
        Gdiplus::Color(255, 220, 201, 240), true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::LauncherHeroTitle), 47, 369, 348, 35, 23,
        Gdiplus::Color(255, 248, 243, 255), true);
    drawText(graphics, ls(Ls::LauncherHeroDetail), 48, 408, 338, 23, 12,
        Gdiplus::Color(255, 191, 181, 206));
    drawText(graphics, L"V" INEVITABLE_VERSION_W, 48, 445, 86, 18, 10,
        Gdiplus::Color(255, 151, 132, 172), true);

    // Rounded translucent card, with a restrained border and a clear
    // separation between choosing a process and automatic injection.
    drawRoundedRect(graphics, Card.x + 1, Card.y + 5, Card.width, Card.height, 16,
        Gdiplus::Color(100, 0, 0, 0));
    drawRoundedRect(graphics, Card.x, Card.y, Card.width, Card.height, 16,
        Gdiplus::Color(236, 15, 12, 24), Gdiplus::Color(190, 93, 69, 116));
    Gdiplus::SolidBrush dot(Gdiplus::Color(255, 175, 126, 234));
    graphics.FillEllipse(&dot, 440.0f, 48.0f, 6.0f, 6.0f);
    drawText(graphics, ls(Ls::LauncherEyebrow), 452, 42, 215, 18, 10,
        Gdiplus::Color(255, 175, 153, 199), true);
    drawRoundedRect(graphics, 711, 39, 65, 23, 11,
        Gdiplus::Color(255, 39, 29, 52), Gdiplus::Color(255, 71, 53, 88));
    drawText(graphics, L"V" INEVITABLE_VERSION_W, 711, 39, 65, 23, 10,
        Gdiplus::Color(255, 210, 187, 234), true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::LauncherHeading), 439, 75, 337, 30, 22,
        Gdiplus::Color(255, 247, 242, 253), true);
    drawText(graphics, ls(Ls::LauncherIntro), 439, 108, 337, 19, 12,
        Gdiplus::Color(255, 166, 154, 181));
    drawText(graphics, ls(Ls::LauncherWorldHint), 439, 128, 337, 18, 10,
        Gdiplus::Color(255, 183, 151, 208));
    drawText(graphics, ls(Ls::LauncherRunningGames), 439, 153, 240, 21, 10,
        Gdiplus::Color(255, 173, 156, 191), true);
    const bool refreshHover = pointerIn(Refresh.x, Refresh.y, Refresh.width, Refresh.height);
    drawRoundedRect(graphics, Refresh.x, Refresh.y, Refresh.width, Refresh.height, 7,
        refreshHover ? Gdiplus::Color(255, 63, 45, 78) : Gdiplus::Color(255, 42, 32, 53),
        selectionFocus_ == SelectionFocus::Refresh ? Gdiplus::Color(255, 199, 155, 244)
                                                   : Gdiplus::Color(255, 79, 59, 94));
    drawText(graphics, ls(Ls::LauncherRefresh), Refresh.x, Refresh.y, Refresh.width, Refresh.height,
        11, Gdiplus::Color(255, 225, 211, 239), true, Gdiplus::StringAlignmentCenter);

    if (processes.empty()) {
        Gdiplus::Pen circle(Gdiplus::Color(255, 91, 71, 112), 1.5f);
        graphics.DrawEllipse(&circle, 586.0f, 206.0f, 44.0f, 44.0f);
        Gdiplus::Pen center(Gdiplus::Color(255, 187, 153, 221), 1.5f);
        graphics.DrawLine(&center, 598.0f, 228.0f, 618.0f, 228.0f);
        graphics.DrawLine(&center, 608.0f, 218.0f, 608.0f, 238.0f);
        const bool waiting = model_.autoInjectArmed();
        drawText(graphics, ls(waiting ? Ls::AutoInjectWaitingTitle : Ls::LauncherNoGames),
            439, 260, 337, 25, 14, Gdiplus::Color(255, 232, 223, 242), true,
            Gdiplus::StringAlignmentCenter);
        drawText(graphics, ls(waiting ? Ls::AutoInjectWaitingDetail : Ls::LauncherNoGamesDetail),
            439, 288, 337, 30, 11, Gdiplus::Color(255, 158, 145, 173), false,
            Gdiplus::StringAlignmentCenter, true);
    } else {
        const std::size_t first = page * RowsPerPage;
        for (std::size_t row = 0; row < RowsPerPage && first + row < processes.size(); ++row) {
            const MinecraftProcess& process = processes[first + row];
            const Rect box = processRow(row);
            const bool hovered = !process.alreadyInjected && pointerIn(box.x, box.y, box.width, box.height);
            const bool focused = selectionFocus_ == SelectionFocus::Process && selectedProcessId_ == process.pid;
            drawRoundedRect(graphics, box.x, box.y, box.width, box.height, 8,
                process.alreadyInjected ? Gdiplus::Color(255, 24, 20, 31)
                    : hovered ? Gdiplus::Color(255, 48, 34, 61) : Gdiplus::Color(255, 32, 25, 41),
                focused ? Gdiplus::Color(255, 199, 155, 244) : Gdiplus::Color(255, 67, 51, 79));
            Gdiplus::SolidBrush processDot(process.alreadyInjected ? Gdiplus::Color(255, 102, 89, 114)
                                                                   : Gdiplus::Color(255, 172, 121, 224));
            graphics.FillEllipse(&processDot, box.x + 12, box.y + 20, 7.0f, 7.0f);
            const float titleWidth = 218.0f;
            drawText(graphics, ellipsize(graphics, process.title, 12.0f, titleWidth),
                box.x + 26, box.y + 5, titleWidth, 20, 12,
                Gdiplus::Color(255, 235, 228, 243), true);
            drawText(graphics, L"PID " + std::to_wstring(process.pid), box.x + 26, box.y + 24,
                titleWidth, 17, 10, Gdiplus::Color(255, 146, 132, 161));
            drawText(graphics, ls(process.alreadyInjected ? Ls::LauncherLoaded : Ls::LauncherInject),
                box.x + 252, box.y + 4, 75, 40, 9,
                process.alreadyInjected ? Gdiplus::Color(255, 125, 113, 138)
                                        : Gdiplus::Color(255, 211, 176, 244),
                true, Gdiplus::StringAlignmentCenter);
        }
        if (pageCount(processes.size()) > 1) {
            drawText(graphics, std::to_wstring(page + 1) + L" / " + std::to_wstring(pageCount(processes.size())),
                648, 347, 48, 24, 10, Gdiplus::Color(255, 159, 144, 174), false,
                Gdiplus::StringAlignmentCenter);
            const auto pager = [&](const Rect& box, bool enabled, bool next) {
                const bool hovered = enabled && pointerIn(box.x, box.y, box.width, box.height);
                drawRoundedRect(graphics, box.x, box.y, box.width, box.height, 6,
                    hovered ? Gdiplus::Color(255, 62, 44, 75) : Gdiplus::Color(255, 36, 28, 45),
                    Gdiplus::Color(255, 67, 51, 79));
                Gdiplus::Pen chevron(enabled ? Gdiplus::Color(255, 225, 211, 239)
                                             : Gdiplus::Color(255, 90, 77, 102), 1.5f);
                const float centerX = box.x + box.width / 2.0f;
                const float centerY = box.y + box.height / 2.0f;
                const float direction = next ? 1.0f : -1.0f;
                graphics.DrawLine(&chevron, centerX - direction * 2, centerY - 4, centerX + direction * 2, centerY);
                graphics.DrawLine(&chevron, centerX + direction * 2, centerY, centerX - direction * 2, centerY + 4);
            };
            pager(Previous, page > 0, false);
            pager(Next, page + 1 < pageCount(processes.size()), true);
        }
    }

    Gdiplus::Pen divider(Gdiplus::Color(255, 53, 40, 64), 1.0f);
    graphics.DrawLine(&divider, 439.0f, 374.0f, 776.0f, 374.0f);
    const bool autoEnabled = model_.autoInjectEnabled();
    const bool autoHover = pointerIn(AutoInject.x, AutoInject.y, AutoInject.width, AutoInject.height);
    drawRoundedRect(graphics, AutoInject.x, AutoInject.y, AutoInject.width, AutoInject.height, 8,
        autoHover ? Gdiplus::Color(255, 43, 32, 54) : Gdiplus::Color(255, 29, 23, 37),
        selectionFocus_ == SelectionFocus::AutoInject ? Gdiplus::Color(255, 199, 155, 244)
                                                     : Gdiplus::Color(255, 61, 47, 72));
    drawText(graphics, ls(Ls::AutoInjectLabel), 451, 387, 230, 20, 12,
        Gdiplus::Color(255, 231, 220, 241), true);
    const std::wstring status = model_.status();
    const std::wstring autoDetail = !status.empty() && status != ls(Ls::AutoInjectWaiting)
        ? ellipsize(graphics, status, 10, 235) : std::wstring(ls(Ls::LauncherAutoNewOnly));
    drawText(graphics, autoDetail, 451, 407, 235, 16, 10, Gdiplus::Color(255, 155, 140, 170));
    drawRoundedRect(graphics, 721, 394, 44, 24, 12,
        autoEnabled ? Gdiplus::Color(255, 147, 93, 199) : Gdiplus::Color(255, 70, 59, 80));
    Gdiplus::SolidBrush knob(Gdiplus::Color(255, 246, 239, 252));
    graphics.FillEllipse(&knob, autoEnabled ? 743.0f : 724.0f, 397.0f, 18.0f, 18.0f);
    drawText(graphics, ls(autoEnabled ? Ls::LauncherOn : Ls::LauncherOff),
        autoEnabled ? 723.0f : 744.0f, 395, 19, 22, 8,
        Gdiplus::Color(255, 239, 225, 249), true, Gdiplus::StringAlignmentCenter);

    // Preserve the full auto-injection explanation/error even when the short
    // status line is ellipsized. The tooltip never covers the toggle itself.
    if (autoHover) {
        const std::wstring detail = !status.empty() && status != ls(Ls::AutoInjectWaiting)
            ? status : std::wstring(ls(Ls::AutoInjectHint));
        drawRoundedRect(graphics, 493, 278, 270, 96, 8,
            Gdiplus::Color(247, 27, 21, 36), Gdiplus::Color(255, 103, 78, 122));
        drawText(graphics, detail, 505, 288, 246, 76, 10,
            Gdiplus::Color(255, 221, 208, 233), false,
            Gdiplus::StringAlignmentNear, true);
    }
}

#ifdef INEVITABLE_LAUNCHER_RENDER_TEST
bool ControllerUi::renderSelectionPreview(const wchar_t* outputPath) {
    if (!outputPath || !fonts_ || !eclipseBackground_ || !inevitableWordmark_ ||
            eclipseBackground_->GetLastStatus() != Gdiplus::Ok ||
            inevitableWordmark_->GetLastStatus() != Gdiplus::Ok) return false;
    Gdiplus::FontFamily families[4];
    INT familyCount = 0;
    if (fonts_->GetFamilies(4, families, &familyCount) != Gdiplus::Ok || familyCount == 0) return false;
    Gdiplus::Bitmap bitmap(static_cast<INT>(CanvasWidth), static_cast<INT>(CanvasHeight), PixelFormat32bppARGB);
    if (bitmap.GetLastStatus() != Gdiplus::Ok) return false;
    {
        Gdiplus::Graphics graphics(&bitmap);
        graphics.SetSmoothingMode(Gdiplus::SmoothingModeAntiAlias);
        graphics.SetInterpolationMode(Gdiplus::InterpolationModeHighQualityBicubic);
        graphics.SetTextRenderingHint(Gdiplus::TextRenderingHintAntiAliasGridFit);
        drawMinecraftSelection(graphics);
    }
    UINT count = 0, bytes = 0;
    if (Gdiplus::GetImageEncodersSize(&count, &bytes) != Gdiplus::Ok || !count || !bytes) return false;
    std::vector<BYTE> storage(bytes);
    auto* encoders = reinterpret_cast<Gdiplus::ImageCodecInfo*>(storage.data());
    if (Gdiplus::GetImageEncoders(count, bytes, encoders) != Gdiplus::Ok) return false;
    for (UINT index = 0; index < count; ++index) {
        if (encoders[index].MimeType && std::wstring(encoders[index].MimeType) == L"image/png") {
            return bitmap.Save(outputPath, &encoders[index].Clsid, nullptr) == Gdiplus::Ok;
        }
    }
    return false;
}
#endif

void ControllerUi::drawLoading(Gdiplus::Graphics& graphics) {
    drawLogo(graphics, 179.0f - 80.0f * logoPosition_);
    const float trackX = 292.0f;
    const float trackY = 265.0f;
    const float trackWidth = 240.0f;
    drawRoundedRect(graphics, trackX, trackY, trackWidth, 6, 3,
        Gdiplus::Color(255, 32, 32, 32));
    drawRoundedRect(graphics, trackX, trackY,
        std::max(6.0f, trackWidth * std::clamp(loadingProgress_, 0.0f, 1.0f)), 6, 3,
        Gdiplus::Color(255, 118, 118, 118));

    const double stageElapsed = model_.stageElapsedSeconds();
    if (stageElapsed >= 15.0) {
        drawText(graphics, ls(Ls::Stage) + std::to_wstring(model_.loadingStage()) + L"/30",
            300, 286, 224, 24, 12, Gdiplus::Color(255, 137, 137, 137), false,
            Gdiplus::StringAlignmentCenter);
    }
    if (stageElapsed >= 20.0) {
        drawText(graphics,
            ls(Ls::StageTakingLong),
            180, 310, 464, 60, 12, Gdiplus::Color(255, 95, 95, 95), false,
            Gdiplus::StringAlignmentCenter);
    }
}

void ControllerUi::drawCachePrompt(Gdiplus::Graphics& graphics) {
    drawLogo(graphics, 179.0f - 80.0f * logoPosition_);
    drawText(graphics, ls(Ls::CachePrompt),
        180, 232, 464, 48, 15, Gdiplus::Color(255, 208, 208, 208), true,
        Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::FilesStoredIn), 250, 245, 324, 22, 12,
        Gdiplus::Color(255, 110, 110, 110), false, Gdiplus::StringAlignmentCenter);
    drawText(graphics, model_.cacheDirectory(), 150, 267, 524, 24, 12,
        Gdiplus::Color(255, 149, 149, 149), false, Gdiplus::StringAlignmentCenter);
    drawRoundedRect(graphics, 290, 330, 112, 36, 3,
        pointerIn(290, 330, 112, 36) ? Gdiplus::Color(255, 138, 138, 138)
                                     : Gdiplus::Color(255, 101, 101, 101));
    drawRoundedRect(graphics, 422, 330, 112, 36, 3,
        pointerIn(422, 330, 112, 36) ? Gdiplus::Color(255, 64, 64, 64)
                                     : Gdiplus::Color(255, 51, 51, 51));
    drawText(graphics, ls(Ls::Yes), 290, 330, 112, 36, 13, Gdiplus::Color(255, 227, 227, 227), true,
        Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::No), 422, 330, 112, 36, 13, Gdiplus::Color(255, 172, 172, 172), true,
        Gdiplus::StringAlignmentCenter);
}

void ControllerUi::drawLoadingComplete(Gdiplus::Graphics& graphics) {
    drawLogo(graphics, 179.0f - 80.0f * logoPosition_);
    drawText(graphics, ls(Ls::LoadedComplete), 220, 232, 384, 30, 13,
        Gdiplus::Color(255, 216, 216, 216), true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::OpenGuiHint), 140, 254, 544, 24,
        12, Gdiplus::Color(255, 114, 114, 114), false, Gdiplus::StringAlignmentCenter);
    drawRoundedRect(graphics, 356, 348, 112, 36, 3,
        pointerIn(356, 348, 112, 36) ? Gdiplus::Color(255, 64, 64, 64)
                                     : Gdiplus::Color(255, 51, 51, 51));
    drawText(graphics, ls(Ls::CloseWindow), 356, 348, 112, 36, 13,
        Gdiplus::Color(255, 172, 172, 172), true, Gdiplus::StringAlignmentCenter);
}

void ControllerUi::drawOutdated(Gdiplus::Graphics& graphics) {
    drawLogo(graphics, 179);
    const Gdiplus::Color red(255, 204, 51, 51);
    drawText(graphics, ls(Ls::LauncherOutdated), 240, 253, 320, 24, 13,
        red, true, Gdiplus::StringAlignmentCenter);
    drawText(graphics, ls(Ls::RedownloadFromSite), 240, 270, 320, 24, 13,
        red, true, Gdiplus::StringAlignmentCenter);
}

void ControllerUi::drawError(Gdiplus::Graphics& graphics) {
    drawLogo(graphics, 179);
    drawText(graphics, model_.status().empty() ? ls(Ls::LoadErrorStage0) : model_.status(),
        150, 150, 504, 220, 13, Gdiplus::Color(255, 201, 201, 201), false,
        Gdiplus::StringAlignmentCenter, true);
    drawRoundedRect(graphics, 356, 410, 112, 36, 3, Gdiplus::Color(255, 51, 51, 51));
    drawText(graphics, ls(Ls::CopyError), 356, 410, 112, 36, 13,
        Gdiplus::Color(255, 172, 172, 172), true, Gdiplus::StringAlignmentCenter);
}
