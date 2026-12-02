#pragma once

#include <istream>

namespace LauncherPreferences {
// New installations start in manual mode. A previously saved selection still
// wins, including a saved ON value; unreadable or malformed files fail closed.
constexpr bool AutoInjectDefault = false;

inline bool readAutoInject(std::wistream& input) {
    int value = 0;
    return input >> value ? value != 0 : AutoInjectDefault;
}
}
