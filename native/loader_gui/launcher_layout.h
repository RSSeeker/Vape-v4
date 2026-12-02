#pragma once

#include <cstddef>

// Geometry for the actual first page, shared by drawing and hit testing. It is
// DPI independent and stays portable so its interaction rules can run in CI.
namespace LauncherLayout {
constexpr float Width = 960.0f;
constexpr float Height = 540.0f;
constexpr float LegacyWidth = 824.0f;
constexpr float LegacyHeight = 484.0f;
constexpr std::size_t RowsPerPage = 3;

constexpr float pageWidth(bool selection) { return selection ? Width : LegacyWidth; }
constexpr float pageHeight(bool selection) { return selection ? Height : LegacyHeight; }

// Use one scale for both axes. Legacy pages keep their original aspect ratio
// inside the new 16:9 window; the same mapping is inverted for mouse input.
struct Viewport {
    float scale, offsetX, offsetY;
    constexpr float logicalX(float x) const { return (x - offsetX) / scale; }
    constexpr float logicalY(float y) const { return (y - offsetY) / scale; }
};
constexpr Viewport viewport(float clientWidth, float clientHeight, bool selection) {
    const float width = clientWidth > 0 ? clientWidth : 1.0f;
    const float height = clientHeight > 0 ? clientHeight : 1.0f;
    const float sx = width / pageWidth(selection);
    const float sy = height / pageHeight(selection);
    const float scale = sx < sy ? sx : sy;
    return {scale, (width - pageWidth(selection) * scale) / 2.0f,
        (height - pageHeight(selection) * scale) / 2.0f};
}

struct ClientSize { int width, height; };
// Prefer 1280x720 logical pixels at 96 DPI, but shrink to fit the primary
// monitor's available client area. Multiples of 16x9 preserve the exact ratio.
// A non-positive limit means the work area could not be queried.
constexpr ClientSize initialClientSize(unsigned dpi, int maxWidth, int maxHeight) {
    const int wanted = static_cast<int>((80ull * (dpi ? dpi : 96) + 48) / 96);
    const int widthLimit = maxWidth > 0 ? maxWidth / 16 : wanted;
    const int heightLimit = maxHeight > 0 ? maxHeight / 9 : wanted;
    const int fitWidth = wanted < widthLimit ? wanted : widthLimit;
    const int fitBoth = fitWidth < heightLimit ? fitWidth : heightLimit;
    const int units = fitBoth > 0 ? fitBoth : 1;
    return {units * 16, units * 9};
}

struct Rect {
    float x, y, width, height;
    constexpr bool contains(float px, float py) const {
        return px >= x && px < x + width && py >= y && py < y + height;
    }
};

constexpr Rect Card{496, 24, 440, 492};
constexpr Rect Refresh{840, 159, 70, 28};
constexpr Rect Previous{836, 389, 32, 26};
constexpr Rect Next{878, 389, 32, 26};
constexpr Rect AutoInject{522, 439, 388, 52};
constexpr Rect processRow(std::size_t row) {
    return {522, 196.0f + static_cast<float>(row) * 64.0f, 388, 56};
}
constexpr Rect processButton(std::size_t row) {
    const Rect box = processRow(row);
    return {box.x + box.width - 78, box.y + 13, 66, 30};
}

constexpr std::size_t pageCount(std::size_t processCount) {
    return processCount == 0 ? 1 : 1 + (processCount - 1) / RowsPerPage;
}
constexpr std::size_t clampPage(std::size_t page, std::size_t processCount) {
    return page < pageCount(processCount) ? page : pageCount(processCount) - 1;
}

enum class Action { None, Refresh, ToggleAuto, PreviousPage, NextPage, Inject };
struct Hit {
    Action action;
    std::size_t processIndex;
};

constexpr Hit selectionHit(float x, float y, std::size_t processCount, std::size_t page) {
    page = clampPage(page, processCount);
    if (Refresh.contains(x, y)) return {Action::Refresh, 0};
    if (AutoInject.contains(x, y)) return {Action::ToggleAuto, 0};
    if (page > 0 && Previous.contains(x, y)) return {Action::PreviousPage, 0};
    if (page + 1 < pageCount(processCount) && Next.contains(x, y)) return {Action::NextPage, 0};
    for (std::size_t row = 0; row < RowsPerPage; ++row) {
        const std::size_t index = page * RowsPerPage + row;
        if (index < processCount && processRow(row).contains(x, y)) {
            return {Action::Inject, index};
        }
    }
    return {Action::None, 0};
}
}
