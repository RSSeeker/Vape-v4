#pragma once

#include <string>

#include "imgui.h"
#include "imgui_internal.h"

namespace vape_ui {

// Custom mouse-only button behaviour used by the loader chrome and pages.
int ButtonBehavior(const ImRect& bounds, ImGuiID id, bool* hovered, bool* held,
                   ImGuiButtonFlags flags = 0);
bool Button(const char* label, const ImVec2& size,
            ImGuiButtonFlags flags = 0);
bool InvisibleButton(const char* label, const ImVec2& size);
bool LinkButton(const char* label, const ImVec2& size, const ImVec4& normal,
                const ImVec4& hovered, bool& previousHover);

// Palette helpers that mirror the reference launcher.
namespace palette {
extern const ImVec4 Green;
extern const ImVec4 GreenHover;
extern const ImVec4 GreenPressed;
extern const ImVec4 White;
extern const ImVec4 Grey;
}  // namespace palette

void Primary();
void EndPrimary();

// Centered wrapping label inside the current child clip.
void CenteredText(const char* text);
void CenteredTextViewport(const char* text, float maxHeight);

// Wrapped message bounded to the child's width.
void InsetWrappedText(const char* text, float width, float maxHeight = 0);

// Ellipsizes a label to fit the given width.
std::string FitLabel(const char* text, float width);

// Positions a zero-padded child at logical (x, y) inside the window.
void BeginAt(const char* id, float x, float y, ImVec2 size);

// Capsule helper used for the window chrome.
void Capsule(ImDrawList* drawList, ImVec2 a, ImVec2 b, ImU32 color,
             int ends = 15, int segments = 32);

}  // namespace vape_ui
