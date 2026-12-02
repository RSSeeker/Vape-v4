#pragma once

#include <cstddef>

// Shared, DPI-independent drawing and hit-test geometry for the actual first
// page (the controller logs in locally and goes straight to process selection).
// Keeping it free of Win32/GDI+ also lets the interaction rules run in tests.
namespace LauncherLayout {
constexpr float Width = 824.0f;
constexpr float Height = 484.0f;
constexpr std::size_t RowsPerPage = 3;

struct Rect {
    float x, y, width, height;
    constexpr bool contains(float px, float py) const {
        return px >= x && px < x + width && py >= y && py < y + height;
    }
};

constexpr Rect Card{415, 24, 385, 436};
constexpr Rect Refresh{710, 150, 66, 26};
constexpr Rect Previous{706, 347, 32, 24};
constexpr Rect Next{745, 347, 32, 24};
constexpr Rect AutoInject{439, 382, 337, 49};
constexpr Rect processRow(std::size_t row) {
    return {439, 183.0f + static_cast<float>(row) * 56.0f, 337, 48};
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
