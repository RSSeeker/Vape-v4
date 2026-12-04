#pragma once

#include <windows.h>

#include "imgui.h"

namespace vape_ui {

struct UiFonts {
    // The loader only uses a handful of sizes; the array mirrors the reference
    // build so callers can index by logical pixel size.
    ImFont* regular[21]{};
    ImFont* bold[21]{};
};

// Builds the merged Latin + Han font atlas from the embedded resources.
bool BuildFonts(HINSTANCE instance, UiFonts& fonts);

// Adds any Han ideographs that are not in the embedded subset to the atlas
// ranges and rebuilds it. Existing ImFont pointers stay valid because ImGui
// keeps ConfigData entries stable.
bool IncludeText(const char* utf8);

}  // namespace vape_ui
