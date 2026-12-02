#include "launcher_layout.h"
#include "launcher_preferences.h"

#include <cmath>
#include <cstdio>
#include <cstddef>
#include <initializer_list>
#include <sstream>

namespace {
int failures = 0;
void check(bool condition, const char* label) {
    if (!condition) {
        std::printf("FAIL %s\n", label);
        ++failures;
    }
}
void action(float x, float y, std::size_t count, std::size_t page,
            LauncherLayout::Action expected, std::size_t index, const char* label) {
    const auto hit = LauncherLayout::selectionHit(x, y, count, page);
    check(hit.action == expected && (expected != LauncherLayout::Action::Inject || hit.processIndex == index), label);
}
bool inside(const LauncherLayout::Rect& outer, const LauncherLayout::Rect& inner) {
    return inner.x >= outer.x && inner.y >= outer.y
        && inner.x + inner.width <= outer.x + outer.width
        && inner.y + inner.height <= outer.y + outer.height;
}
}

int main() {
    using namespace LauncherLayout;
    check(Width * 9 == Height * 16, "start page uses a 16:9 client area");
    check(pageWidth(true) == Width && pageHeight(true) == Height
            && pageWidth(false) == LegacyWidth && pageHeight(false) == LegacyHeight,
        "selection and legacy pages use their own logical canvases");
    check(inside(Card, Refresh) && inside(Card, AutoInject) && inside(Card, Previous) && inside(Card, Next),
        "controls remain inside the glass panel");
    for (std::size_t row = 0; row < RowsPerPage; ++row) {
        const Rect box = processRow(row);
        check(inside(Card, box) && inside(box, processButton(row)), "row and action button fit the panel");
        if (row > 0) check(processRow(row - 1).y + processRow(row - 1).height <= box.y,
            "game rows do not overlap");
    }
    check(processRow(2).y + processRow(2).height <= Previous.y
            && Previous.y + Previous.height < AutoInject.y,
        "rows, pagination and toggle occupy separate bands");
    check(pageCount(0) == 1 && pageCount(1) == 1 && pageCount(3) == 1, "first page counts");
    check(pageCount(4) == 2 && pageCount(7) == 3, "additional pages");
    check(clampPage(99, 0) == 0 && clampPage(99, 4) == 1, "page clamps when games disappear");
    action(875, 172, 0, 0, Action::Refresh, 0, "refresh works with no game");
    action(880, 465, 0, 0, Action::ToggleAuto, 0, "auto toggle works with no game");
    action(540, 210, 0, 0, Action::None, 0, "empty list cannot inject");
    action(540, 210, 7, 0, Action::Inject, 0, "first row");
    action(540, 275, 7, 0, Action::Inject, 1, "second row");
    action(540, 340, 7, 0, Action::Inject, 2, "third row");
    action(865, 340, 7, 0, Action::Inject, 2, "right-aligned action button shares its row hit target");
    action(540, 210, 7, 1, Action::Inject, 3, "next-page row");
    action(540, 340, 4, 1, Action::None, 0, "blank row cannot inject");
    action(890, 400, 7, 0, Action::NextPage, 0, "next page");
    action(850, 400, 7, 0, Action::None, 0, "previous disabled on first page");
    action(850, 400, 7, 1, Action::PreviousPage, 0, "previous page");
    action(890, 400, 7, 2, Action::None, 0, "next disabled on last page");
    action(522, 252, 3, 0, Action::None, 0, "row bottom edge excluded");
    action(522, 260, 3, 0, Action::Inject, 1, "next row top edge included");
    action(910, 465, 3, 0, Action::None, 0, "toggle right edge excluded");
    action(-1, -1, 3, 0, Action::None, 0, "outside canvas");

    const ClientSize standard = initialClientSize(96, 0, 0);
    const ClientSize highDpi = initialClientSize(144, 0, 0);
    const ClientSize constrained = initialClientSize(120, 1330, 704);
    check(standard.width == 1280 && standard.height == 720, "larger preferred 16:9 window");
    check(highDpi.width == 1920 && highDpi.height == 1080, "high-DPI window remains sharp");
    check(constrained.width <= 1330 && constrained.height <= 704 && constrained.width * 9 == constrained.height * 16,
        "initial window fits a smaller work area without changing aspect ratio");

    // Drawing and mouse coordinates use the same transform, including on DPI
    // changes and letterboxing; legacy pages keep their original proportions.
    for (float scale : {1.0f, 1.25f, 1.5f, 2.0f}) {
        const auto selection = viewport(Width * scale, Height * scale, true);
        action(selection.logicalX(selection.offsetX + 550.0f * selection.scale),
            selection.logicalY(selection.offsetY + 210.0f * selection.scale),
            1, 0, Action::Inject, 0, "DPI-scaled process click");
        const auto legacy = viewport(Width * scale, Height * scale, false);
        check(legacy.offsetX > 0 && std::fabs(legacy.offsetY) < 0.01f,
            "legacy canvas is centered and letterboxed instead of stretched");
        check(std::fabs(legacy.logicalX(legacy.offsetX + 356.0f * legacy.scale) - 356.0f) < 0.01f
                && std::fabs(legacy.logicalY(legacy.offsetY + 348.0f * legacy.scale) - 348.0f) < 0.01f,
            "legacy page coordinates remain reachable on the new canvas");
    }
    const auto taller = viewport(1200, 700, true);
    check(std::fabs(taller.scale - 1.25f) < 0.001f && std::fabs(taller.offsetY - 12.5f) < 0.01f,
        "non-16:9 client is centered without distorting the page");
    action(taller.logicalX(1094), taller.logicalY(227), 1, 0, Action::Refresh, 0,
        "letterboxed controls use the inverse viewport transform");

    std::wistringstream absent(L"");
    std::wistringstream malformed(L"not a setting");
    std::wistringstream savedOff(L"0\n");
    std::wistringstream savedOn(L"1\n");
    check(!LauncherPreferences::AutoInjectDefault && !LauncherPreferences::readAutoInject(absent),
        "new installation defaults to manual injection");
    check(!LauncherPreferences::readAutoInject(malformed), "invalid preference fails closed");
    check(!LauncherPreferences::readAutoInject(savedOff) && LauncherPreferences::readAutoInject(savedOn),
        "saved OFF and ON selections are restored");

    std::printf("%s: launcher layout and preferences (%d failure(s))\n", failures ? "FAIL" : "PASS", failures);
    return failures ? 1 : 0;
}
