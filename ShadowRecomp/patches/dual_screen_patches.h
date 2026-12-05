#pragma once

#include <cstdint>

#ifdef __ANDROID__
// Builds the bottom-screen snapshot for this game frame and publishes it.
void DualScreen_PublishFrame();
#endif
