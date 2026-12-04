#define IMGUI_DEFINE_MATH_OPERATORS
#include "ui_widgets.h"

#include <cmath>
#include <cstring>

#include "imgui_internal.h"

namespace vape_ui {

namespace palette {
const ImVec4 Green(.019f, .52f, .41f, 1.f);
const ImVec4 GreenHover(Green.x + .1f, Green.y + .1f, Green.z + .1f, 1.f);
const ImVec4 GreenPressed(GreenHover.x + .05f, GreenHover.y + .05f,
                          GreenHover.z + .05f, 1.f);
const ImVec4 White(1, 1, 1, 1);
const ImVec4 Grey(.49f, .49f, .49f, 1);
}  // namespace palette

namespace {

float childInset = 0;

void PrimaryColors() {
    ImGui::PushStyleColor(ImGuiCol_Button, palette::Green);
    ImGui::PushStyleColor(ImGuiCol_ButtonHovered, palette::GreenHover);
    ImGui::PushStyleColor(ImGuiCol_ButtonActive, palette::GreenPressed);
    ImGui::PushStyleColor(ImGuiCol_Text, palette::White);
    ImGui::PushStyleVar(ImGuiStyleVar_FrameRounding, 3.f);
}

}  // namespace

void Primary() { PrimaryColors(); }

void EndPrimary() {
    ImGui::PopStyleVar();
    ImGui::PopStyleColor(4);
}

int ButtonBehavior(const ImRect& bounds, ImGuiID id, bool* outHovered,
                   bool* outHeld, ImGuiButtonFlags flags) {
    ImGuiContext& g = *GImGui;
    ImGuiWindow* window = ImGui::GetCurrentWindow();
    static int releasedButton = 0;
    if (flags & ImGuiButtonFlags_Disabled) {
        if (outHovered) *outHovered = false;
        if (outHeld) *outHeld = false;
        if (g.ActiveId == id) ImGui::ClearActiveID();
        return 0;
    }
    if (!(flags & (ImGuiButtonFlags_PressedOnClickRelease |
                   ImGuiButtonFlags_PressedOnClick |
                   ImGuiButtonFlags_PressedOnRelease |
                   ImGuiButtonFlags_PressedOnDoubleClick)))
        flags |= ImGuiButtonFlags_PressedOnClickRelease;
    int pressed = 0;
    const ImGuiWindow* previousHoveredWindow = g.HoveredWindow;
    if ((flags & ImGuiButtonFlags_FlattenChildren) &&
        g.HoveredRootWindow == window)
        g.HoveredWindow = window;
    bool hovered = ImGui::ItemHoverable(bounds, id);
    if ((flags & ImGuiButtonFlags_FlattenChildren) &&
        g.HoveredRootWindow == window)
        g.HoveredWindow = const_cast<ImGuiWindow*>(previousHoveredWindow);
    if (hovered && (flags & ImGuiButtonFlags_AllowItemOverlap) &&
        g.HoveredIdPreviousFrame != id && g.HoveredIdPreviousFrame != 0)
        hovered = false;
    if (hovered) {
        ImGui::SetHoveredID(id);
        if (!(flags & ImGuiButtonFlags_NoKeyModifiers) ||
            (!g.IO.KeyCtrl && !g.IO.KeyShift && !g.IO.KeyAlt)) {
            if (((flags & ImGuiButtonFlags_PressedOnClickRelease) &&
                 g.IO.MouseClicked[0]) ||
                g.IO.MouseClicked[1]) {
                ImGui::SetActiveID(id, window);
                ImGui::SetFocusID(id, window);
                ImGui::FocusWindow(window);
                g.ActiveIdClickOffset = g.IO.MousePos - bounds.Min;
            }
            if (((flags & ImGuiButtonFlags_PressedOnClick) &&
                 g.IO.MouseClicked[0]) ||
                ((flags & ImGuiButtonFlags_PressedOnDoubleClick) &&
                 g.IO.MouseDoubleClicked[0])) {
                pressed = 1;
                if (flags & ImGuiButtonFlags_NoHoldingActiveID)
                    ImGui::ClearActiveID();
                else
                    ImGui::SetActiveID(id, window);
                ImGui::SetFocusID(id, window);
                ImGui::FocusWindow(window);
            }
            if ((flags & ImGuiButtonFlags_PressedOnRelease) &&
                g.IO.MouseReleased[0]) {
                if (!(flags & ImGuiButtonFlags_Repeat) ||
                    g.IO.MouseDownDurationPrev[0] < g.IO.KeyRepeatDelay)
                    pressed = 1;
                ImGui::ClearActiveID();
            }
            if ((flags & ImGuiButtonFlags_Repeat) && g.ActiveId == id &&
                g.IO.MouseDownDuration[0] > 0 && ImGui::IsMouseClicked(0, true))
                pressed = 1;
        }
    }
    if (g.NavId == id && !g.NavDisableHighlight && g.NavDisableMouseHover &&
        (g.ActiveId == 0 || g.ActiveId == id || g.ActiveId == window->MoveId))
        hovered = true;
    if (g.NavActivateDownId == id) {
        const bool byCode = g.NavActivateId == id;
        const bool byInput =
            ImGui::GetNavInputAmount(
                ImGuiNavInput_Activate,
                (flags & ImGuiButtonFlags_Repeat)
                    ? ImGuiInputReadMode_Repeat
                    : ImGuiInputReadMode_Pressed) > 0;
        if (byCode || byInput) pressed = 1;
        if (byCode || byInput || g.ActiveId == id) {
            g.NavActivateId = id;
            ImGui::SetActiveID(id, window);
            if (!(flags & ImGuiButtonFlags_NoNavFocus))
                ImGui::SetFocusID(id, window);
            g.ActiveIdAllowNavDirFlags = (1 << ImGuiDir_Left) |
                                         (1 << ImGuiDir_Right) |
                                         (1 << ImGuiDir_Up) |
                                         (1 << ImGuiDir_Down);
        }
    }
    bool held = false;
    if (g.ActiveId == id) {
        if (g.ActiveIdSource == ImGuiInputSource_Mouse &&
            (g.IO.MouseDown[0] || g.IO.MouseDown[1])) {
            held = true;
            releasedButton = g.IO.MouseDown[0] ? 1 : 2;
        } else if (g.ActiveIdSource == ImGuiInputSource_Mouse) {
            if (hovered && (flags & ImGuiButtonFlags_PressedOnClickRelease) &&
                (!(flags & ImGuiButtonFlags_Repeat) ||
                 g.IO.MouseDownDurationPrev[0] < g.IO.KeyRepeatDelay))
                pressed = releasedButton;
            ImGui::ClearActiveID();
        } else if (g.ActiveIdSource == ImGuiInputSource_Nav &&
                   g.NavActivateDownId != id) {
            ImGui::ClearActiveID();
        }
    }
    if (outHovered) *outHovered = hovered;
    if (outHeld) *outHeld = held;
    return pressed;
}

bool Button(const char* label, const ImVec2& requestedSize,
            ImGuiButtonFlags flags) {
    ImGuiWindow* window = ImGui::GetCurrentWindow();
    if (window->SkipItems) return false;
    const ImGuiStyle& style = ImGui::GetStyle();
    const ImGuiID id = window->GetID(label);
    const ImVec2 labelSize = ImGui::CalcTextSize(label, nullptr, true);
    ImVec2 pos = window->DC.CursorPos;
    if ((flags & ImGuiButtonFlags_AlignTextBaseLine) &&
        style.FramePadding.y < window->DC.CurrentLineTextBaseOffset)
        pos.y += window->DC.CurrentLineTextBaseOffset - style.FramePadding.y;
    const ImVec2 size = ImGui::CalcItemSize(
        requestedSize, labelSize.x + style.FramePadding.x * 2,
        labelSize.y + style.FramePadding.y * 2);
    const ImRect bounds(pos, pos + size);
    ImGui::ItemSize(bounds, style.FramePadding.y);
    if (!ImGui::ItemAdd(bounds, id)) return false;
    if (window->DC.ItemFlags & ImGuiItemFlags_ButtonRepeat)
        flags |= ImGuiButtonFlags_Repeat;
    bool hovered = false, held = false;
    const int pressed = ButtonBehavior(bounds, id, &hovered, &held, flags);
    const ImU32 color = ImGui::GetColorU32(
        hovered && held ? ImGuiCol_ButtonActive
                        : hovered ? ImGuiCol_ButtonHovered : ImGuiCol_Button);
    ImGui::RenderNavHighlight(bounds, id);
    ImGui::RenderFrame(bounds.Min, bounds.Max, color, true,
                       style.FrameRounding);
    ImGui::RenderTextClipped(bounds.Min + style.FramePadding,
                             bounds.Max - style.FramePadding, label, nullptr,
                             &labelSize, style.ButtonTextAlign, &bounds);
    return pressed != 0;
}

bool InvisibleButton(const char* label, const ImVec2& size) {
    ImGuiWindow* window = ImGui::GetCurrentWindow();
    if (window->SkipItems) return false;
    const ImGuiID id = window->GetID(label);
    const ImRect bounds(window->DC.CursorPos, window->DC.CursorPos + size);
    ImGui::ItemSize(bounds);
    if (!ImGui::ItemAdd(bounds, id)) return false;
    bool hovered = false, held = false;
    return ButtonBehavior(bounds, id, &hovered, &held) != 0;
}

bool LinkButton(const char* label, const ImVec2& size, const ImVec4& normal,
                const ImVec4& hovered, bool& previousHover) {
    ImGui::PushStyleColor(ImGuiCol_Text,
                          previousHover ? hovered : normal);
    ImGui::PushStyleVar(ImGuiStyleVar_FramePadding,
                        ImVec2(0, ImGui::GetStyle().FramePadding.y));
    const bool clicked = Button(label, size);
    previousHover = ImGui::IsItemHovered();
    ImGui::PopStyleVar();
    ImGui::PopStyleColor();
    return clicked;
}

void CenteredText(const char* text) {
    ImGuiWindow* window = ImGui::GetCurrentWindow();
    if (window->SkipItems) return;
    const char* end = text + std::strlen(text);
    const ImVec2 origin(window->DC.CursorPos.x,
                        window->DC.CursorPos.y +
                            window->DC.CurrentLineTextBaseOffset);
    const float height = ImGui::GetTextLineHeight();
    const ImRect clip = window->ClipRect;
    const float width = ImMax(1.f, ImMin(window->Size.x, clip.GetWidth()) - 4);
    const float center = (clip.Min.x + clip.Max.x) * .5f;
    ImVec2 size(0, 0);
    const char* line = text;
    while (line < end) {
        const char* newline =
            static_cast<const char*>(std::memchr(line, '\n', end - line));
        const char* paragraphEnd = newline ? newline : end;
        const char* lineEnd = paragraphEnd;
        if (ImGui::CalcTextSize(line, paragraphEnd, false).x > width) {
            lineEnd = ImGui::GetFont()->CalcWordWrapPositionA(
                ImGui::GetFontSize() / ImGui::GetFont()->FontSize, line,
                paragraphEnd, width);
            if (lineEnd == line) {
                unsigned int c = 0;
                lineEnd += ImTextCharFromUtf8(&c, line, paragraphEnd);
            }
        }
        const char* drawEnd = lineEnd;
        while (drawEnd > line && (drawEnd[-1] == ' ' || drawEnd[-1] == '\t'))
            --drawEnd;
        const ImVec2 lineSize = ImGui::CalcTextSize(line, drawEnd, false);
        size.x = ImMax(size.x, lineSize.x);
        ImGui::RenderText(ImVec2(center - lineSize.x * .5f, origin.y + size.y),
                          line, drawEnd, false);
        size.y += height;
        if (lineEnd == paragraphEnd)
            line = newline ? newline + 1 : end;
        else {
            line = lineEnd;
            while (line < paragraphEnd && (*line == ' ' || *line == '\t'))
                ++line;
        }
    }
    const ImRect itemBounds(origin, origin + size);
    ImGui::ItemSize(itemBounds);
    ImGui::ItemAdd(itemBounds, 0);
}

void CenteredTextViewport(const char* text, float maxHeight) {
    const float width = ImGui::GetContentRegionAvail().x;
    const float height =
        ImGui::CalcTextSize(text, nullptr, false, ImMax(1.f, width - 20)).y;
    if (height <= maxHeight) {
        CenteredText(text);
    } else {
        ImGui::BeginChild("message_scroll", ImVec2(width, maxHeight), false);
        CenteredText(text);
        ImGui::EndChild();
    }
}

void InsetWrappedText(const char* text, float width, float maxHeight) {
    const ImGuiWindow* window = ImGui::GetCurrentWindow();
    const float available = ImMin(window->Size.x, window->ClipRect.GetWidth());
    width = ImMin(width, ImMax(1.f, available - 4));
    const float x = ImGui::GetCursorPosX();
    const float left = ImMax(
        x, window->ClipRect.Min.x - window->Pos.x + (available - width) * .5f);
    ImGui::SetCursorPosX(left);
    const float height = ImGui::CalcTextSize(text, nullptr, false, width).y;
    if (maxHeight > 0 && height > maxHeight) {
        ImGui::BeginChild("wrapped_message_scroll", ImVec2(width, maxHeight),
                          false);
        ImGui::SetCursorPosX(2);
        ImGui::PushTextWrapPos(ImGui::GetCursorPosX() +
                               ImMax(1.f, ImGui::GetContentRegionAvail().x - 4));
        ImGui::TextUnformatted(text);
        ImGui::PopTextWrapPos();
        ImGui::EndChild();
        return;
    }
    ImGui::PushTextWrapPos(left + width);
    ImGui::TextUnformatted(text);
    ImGui::PopTextWrapPos();
}

std::string FitLabel(const char* text, float width) {
    std::string result(text);
    if (ImGui::CalcTextSize(text, nullptr, false).x <= width) return result;
    while (!result.empty() &&
           ImGui::CalcTextSize((result + "...").c_str(), nullptr, false).x >
               width) {
        size_t n = result.size() - 1;
        while (n && (static_cast<unsigned char>(result[n]) & 0xC0) == 0x80) --n;
        result.resize(n);
    }
    return result + "...";
}

void BeginAt(const char* id, float x, float y, ImVec2 size) {
    ImGui::SetCursorPos(ImVec2(x + childInset, y + childInset));
    ImGui::BeginChild(id, size, false, 0);
}

void Capsule(ImDrawList* drawList, ImVec2 a, ImVec2 b, ImU32 col, int ends,
             int segments) {
    if (!(col & IM_COL32_A_MASK) || b.x <= a.x) return;
    const float r = (b.y - a.y) * .5f;
    const ImVec2 c = a + ImVec2(r, r);
    if (b.x - a.x == b.y - a.y) {
        drawList->AddCircleFilled(c, r, col, segments);
        return;
    }
    drawList->PathClear();
    if (ends == 15 || ends == 5)
        drawList->PathArcTo(c, r, IM_PI * .5f, IM_PI * 1.5f, segments);
    else {
        drawList->PathLineTo(ImVec2(a.x, b.y));
        drawList->PathLineTo(a);
    }
    if (ends == 15 || ends == 10)
        drawList->PathArcTo(ImVec2(b.x - r, c.y), r, IM_PI * 1.5f,
                            IM_PI * 2.5f, segments);
    else {
        drawList->PathLineTo(ImVec2(b.x, a.y));
        drawList->PathLineTo(b);
    }
    drawList->PathFillConvex(col);
}

}  // namespace vape_ui
