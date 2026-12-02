#include "launcher_layout.h"

#include <cstdio>
#include <cstddef>
#include <initializer_list>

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
}

int main() {
    using namespace LauncherLayout;
    check(pageCount(0) == 1 && pageCount(1) == 1 && pageCount(3) == 1, "first page counts");
    check(pageCount(4) == 2 && pageCount(7) == 3, "additional pages");
    check(clampPage(99, 0) == 0 && clampPage(99, 4) == 1, "page clamps when games disappear");
    action(720, 160, 0, 0, Action::Refresh, 0, "refresh works with no game");
    action(750, 400, 0, 0, Action::ToggleAuto, 0, "auto toggle works with no game");
    action(500, 200, 0, 0, Action::None, 0, "empty list cannot inject");
    action(450, 190, 7, 0, Action::Inject, 0, "first row");
    action(450, 245, 7, 0, Action::Inject, 1, "second row");
    action(450, 301, 7, 0, Action::Inject, 2, "third row");
    action(450, 190, 7, 1, Action::Inject, 3, "next-page row");
    action(450, 301, 4, 1, Action::None, 0, "blank row cannot inject");
    action(750, 358, 7, 0, Action::NextPage, 0, "next page");
    action(715, 358, 7, 0, Action::None, 0, "previous disabled on first page");
    action(715, 358, 7, 1, Action::PreviousPage, 0, "previous page");
    action(750, 358, 7, 2, Action::None, 0, "next disabled on last page");
    action(439, 231, 3, 0, Action::None, 0, "row bottom edge excluded");
    action(439, 239, 3, 0, Action::Inject, 1, "next row top edge included");
    action(776, 400, 3, 0, Action::None, 0, "toggle right edge excluded");
    action(-1, -1, 3, 0, Action::None, 0, "outside canvas");

    // Each drawn target has the same logical coordinates after a DPI scale.
    for (float scale : {1.0f, 1.25f, 1.5f, 2.0f}) {
        const float screenX = 460.0f * scale;
        const float screenY = 195.0f * scale;
        action(screenX / scale, screenY / scale, 1, 0, Action::Inject, 0, "DPI-scaled process click");
    }
    std::printf("%s: launcher layout (%d failure(s))\n", failures ? "FAIL" : "PASS", failures);
    return failures ? 1 : 0;
}
