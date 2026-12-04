#include "ui_fonts.h"

#include "resource_ids.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <limits>
#include <set>
#include <string>
#include <vector>

#define STBTT_STATIC
#define STB_TRUETYPE_IMPLEMENTATION
#include "stb_truetype.h"

namespace vape_ui {
namespace {

struct FontResource {
    const unsigned char* data = nullptr;
    int size = 0;
};

FontResource LoadResource(HINSTANCE instance, int resourceId) {
    HRSRC resource = FindResourceW(instance, MAKEINTRESOURCEW(resourceId),
                                   MAKEINTRESOURCEW(10));
    if (resource == nullptr) return {};
    const DWORD bytes = SizeofResource(instance, resource);
    auto* data = static_cast<const unsigned char*>(LockResource(
        LoadResource(instance, resource)));
    if (data == nullptr || bytes == 0) return {};
    return {data, static_cast<int>(bytes)};
}

bool IsHan(ImWchar c) {
    return (c >= 0x3400 && c <= 0x4DBF) || (c >= 0x4E00 && c <= 0x9FFF) ||
           (c >= 0xF900 && c <= 0xFAFF);
}

std::vector<ImWchar> Ranges(const std::set<ImWchar>& characters) {
    std::vector<ImWchar> ranges;
    for (auto c : characters) {
        if (ranges.size() >= 2 && ranges.back() + 1 == c)
            ranges.back() = c;
        else {
            ranges.push_back(c);
            ranges.push_back(c);
        }
    }
    ranges.push_back(0);
    return ranges;
}

std::vector<ImWchar> OriginalRanges(const unsigned char* data) {
    stbtt_fontinfo font{};
    if (!stbtt_InitFont(&font, data, stbtt_GetFontOffsetForIndex(data, 0)))
        return {0};
    std::set<ImWchar> characters;
    for (unsigned c = 32; c < 65536; ++c)
        if (!IsHan(ImWchar(c)) && stbtt_FindGlyphIndex(&font, int(c)))
            characters.insert(ImWchar(c));
    return Ranges(characters);
}

struct InkBounds {
    int left = 0, top = 0, right = 0, bottom = 0;
};

InkBounds Ink(const stbtt_fontinfo& font, unsigned codepoint, float scale) {
    int width = 0, height = 0, left = 0, top = 0;
    auto* bitmap = stbtt_GetCodepointBitmap(&font, scale, scale, int(codepoint),
                                            &width, &height, &left, &top);
    InkBounds bounds{width, height, 0, 0};
    for (int y = 0; y < height; ++y)
        for (int x = 0; x < width; ++x)
            if (bitmap[y * width + x]) {
                bounds.left = std::min(bounds.left, x);
                bounds.top = std::min(bounds.top, y);
                bounds.right = std::max(bounds.right, x + 1);
                bounds.bottom = std::max(bounds.bottom, y + 1);
            }
    stbtt_FreeBitmap(bitmap, nullptr);
    if (bounds.right == 0) return {};
    bounds.left += left;
    bounds.right += left;
    bounds.top += top;
    bounds.bottom += top;
    return bounds;
}

// Merge configuration for the Han glyphs so their visible ink matches the
// Latin cap height instead of the font's em box (the reference design's
// typography depends on that optical match).
ImFontConfig ChineseConfig(const stbtt_fontinfo& latin,
                           const stbtt_fontinfo& han, int fontSize) {
    const float latinScale = stbtt_ScaleForPixelHeight(&latin, float(fontSize));
    const auto a = Ink(latin, 'A', latinScale), b = Ink(latin, 'B', latinScale),
               c = Ink(latin, 'C', latinScale);
    const int top = std::min({a.top, b.top, c.top});
    const int bottom = std::max({a.bottom, b.bottom, c.bottom});
    const int targetHeight = bottom - top + 1;
    int x0 = 0, y0 = 0, x1 = 0, y1 = 0;
    const unsigned reference = 0x56FD;  // 国
    stbtt_GetCodepointBox(&han, int(reference), &x0, &y0, &x1, &y1);
    const unsigned samples[] = {reference, 0x6D4B, 0x8BD5};
    for (auto codepoint : samples) {
        int left = 0, lower = 0, right = 0, upper = 0;
        stbtt_GetCodepointBox(&han, int(codepoint), &left, &lower, &right,
                              &upper);
        y0 = std::min(y0, lower);
        y1 = std::max(y1, upper);
    }
    const float initialScale = float(targetHeight) / float(y1 - y0);
    float bestScale = initialScale, bestScore = std::numeric_limits<float>::max();
    InkBounds bestInk{};
    for (int step = -128; step <= 128; ++step) {
        const float scale = initialScale * (1 + step / 1024.f);
        const auto ink = Ink(han, reference, scale);
        if (ink.right == 0) continue;
        const float score =
            std::abs((ink.bottom - ink.top) - targetHeight) * 1000.f +
            std::abs(float(step));
        if (score < bestScore) {
            bestScore = score;
            bestScale = scale;
            bestInk = ink;
        }
    }
    int ascent = 0, descent = 0, gap = 0;
    stbtt_GetFontVMetrics(&latin, &ascent, &descent, &gap);
    const int baseline = int(std::floor(ascent * latinScale + 1));
    ImFontConfig config;
    config.FontDataOwnedByAtlas = false;
    config.MergeMode = true;
    config.OversampleH = config.OversampleV = 1;
    config.PixelSnapH = true;
    config.SizePixels = bestScale / stbtt_ScaleForPixelHeight(&han, 1.f);
    const float targetCenter = baseline + (top + bottom) * .5f;
    int advance = 0, bearing = 0;
    stbtt_GetCodepointHMetrics(&han, int(reference), &advance, &bearing);
    const float roundedAdvance = std::floor(advance * bestScale + .5f);
    config.GlyphOffset = ImVec2(
        std::max(0.f, std::round((roundedAdvance -
                                  (bestInk.right - bestInk.left)) * .5f -
                                 bestInk.left)),
        std::round(targetCenter - baseline -
                   (bestInk.top + bestInk.bottom) * .5f) - 1.f);
    return config;
}

struct State {
    std::set<ImWchar> han;
    std::vector<ImWchar> hanRanges;
    bool built = false;
    FontResource cjk;
};

State& Instance() {
    static State state;
    return state;
}

// Minimal UTF-8 decoder: imgui 1.61 keeps ImTextCharFromUtf8 private to
// imgui.cpp, so the atlas expansion needs its own.
int DecodeUtf8(unsigned* codepoint, const char* text) {
    const unsigned char lead = static_cast<unsigned char>(text[0]);
    if (lead < 0x80) { *codepoint = lead; return 1; }
    int length = 0;
    unsigned value = 0;
    if ((lead & 0xE0) == 0xC0) { length = 2; value = lead & 0x1F; }
    else if ((lead & 0xF0) == 0xE0) { length = 3; value = lead & 0x0F; }
    else if ((lead & 0xF8) == 0xF0) { length = 4; value = lead & 0x07; }
    else return 0;
    for (int i = 1; i < length; ++i) {
        const unsigned char next = static_cast<unsigned char>(text[i]);
        if ((next & 0xC0) != 0x80) return 0;
        value = (value << 6) | (next & 0x3F);
    }
    *codepoint = value;
    return length;
}

const int kSizes[] = {8, 10, 12, 12, 13, 14, 14, 15, 16, 16, 18, 18, 20};
const bool kWeights[] = {false, false, false, true, true, false, true,
                         false, false, true, false, true, false};

}  // namespace

bool IncludeText(const char* utf8) {
    if (utf8 == nullptr) return false;
    State& state = Instance();
    if (!state.built) return false;
    bool added = false;
    for (const char* p = utf8; *p;) {
        unsigned codepoint = 0;
        const int length = DecodeUtf8(&codepoint, p);
        if (length <= 0) break;
        p += length;
        if (IsHan(ImWchar(codepoint)))
            added = state.han.insert(ImWchar(codepoint)).second || added;
    }
    if (!added) return false;
    state.hanRanges = Ranges(state.han);
    for (auto& config : ImGui::GetIO().Fonts->ConfigData)
        if (config.MergeMode) config.GlyphRanges = state.hanRanges.data();
    ImGui::GetIO().Fonts->Build();
    return true;
}

bool BuildFonts(HINSTANCE instance, UiFonts& fonts) {
    State& state = Instance();
    ImGuiIO& io = ImGui::GetIO();
    const FontResource regular = LoadResource(instance, IDR_ASSET_PROXIMA_REGULAR);
    const FontResource semibold =
        LoadResource(instance, IDR_ASSET_PROXIMA_SEMIBOLD);
    state.cjk = LoadResource(instance, IDR_ASSET_CJK_FONT);
    if (!regular.data || !semibold.data || !state.cjk.data) return false;

    // Every Han glyph in the embedded subset is merged so any translated
    // string, including process titles, renders with the same font.
    stbtt_fontinfo hanInfo{};
    if (!stbtt_InitFont(&hanInfo, state.cjk.data, 0)) return false;
    state.han.clear();
    if (state.cjk.data && state.cjk.size > 0) {
        // Enumerate the subset's cmap through stb so the merge range covers it.
        for (unsigned c = 0x2E80; c <= 0xFFFF; ++c)
            if (stbtt_FindGlyphIndex(&hanInfo, int(c))) state.han.insert(ImWchar(c));
    }
    state.hanRanges = Ranges(state.han);

    static std::vector<ImWchar> latinRanges = OriginalRanges(regular.data);
    static std::vector<ImWchar> semiboldRanges = OriginalRanges(semibold.data);
    stbtt_fontinfo regularInfo{};
    stbtt_fontinfo semiboldInfo{};
    stbtt_InitFont(&regularInfo, regular.data, 0);
    stbtt_InitFont(&semiboldInfo, semibold.data, 0);

    // Rasterise glyphs at the launcher's display scale so the frame buffer
    // stretch stays sharp; FontGlobalScale keeps the logical layout size.
    constexpr float kFontSupersample = 1.3f;
    io.Fonts->Clear();
    for (int i = 0; i < 13; ++i) {
        const int size = static_cast<int>(static_cast<float>(kSizes[i]) * kFontSupersample + 0.5f);
        const bool bold = kWeights[i];
        const FontResource& source = bold ? semibold : regular;
        ImFontConfig base;
        base.FontDataOwnedByAtlas = false;
        base.OversampleH = 2;
        base.OversampleV = 1;
        base.PixelSnapH = true;
        ImFont* font = io.Fonts->AddFontFromMemoryTTF(
            const_cast<unsigned char*>(source.data), source.size, float(size),
            &base, (bold ? semiboldRanges : latinRanges).data());
        if (font == nullptr) return false;
        (bold ? fonts.bold : fonts.regular)[size] = font;
        ImFontConfig chinese = ChineseConfig(
            bold ? semiboldInfo : regularInfo, hanInfo, size);
        chinese.RasterizerMultiply = bold ? 1.12f : 1.f;
        if (io.Fonts->AddFontFromMemoryTTF(
                const_cast<unsigned char*>(state.cjk.data), state.cjk.size,
                chinese.SizePixels, &chinese, state.hanRanges.data()) == nullptr)
            return false;
    }
    if (!io.Fonts->Build()) return false;
    state.built = true;
    io.FontGlobalScale = 1.0f / kFontSupersample;
    io.FontDefault = fonts.regular[13];
    return true;
}

}  // namespace vape_ui
