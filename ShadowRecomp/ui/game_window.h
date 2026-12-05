#pragma once

#include <plume_render_interface_types.h>
#include <user/config.h>
#include <sdl_events.h>

#define DEFAULT_WIDTH 640 
#define DEFAULT_HEIGHT 480
#define MIN_WIDTH 640
#define MIN_HEIGHT 480

class GameWindow
{
public:
    static inline SDL_Window* s_pWindow = nullptr;
    static inline plume::RenderWindow s_renderWindow;
#ifdef __ANDROID__
    // Android destroys the window surface when the app leaves the screen and makes a new one
    // when it returns. Returns true when s_renderWindow now holds a new surface the swap chain
    // must be recreated for; *available is false while the app has no surface.
    static bool RefreshAndroidRenderWindow(bool* available);
#endif

    static inline int s_x;
    static inline int s_y;
    static inline int s_width = DEFAULT_WIDTH;
    static inline int s_height = DEFAULT_HEIGHT;

    static inline bool s_isFocused;
    static inline int s_Icon;
    static inline bool s_isFullscreenCursorVisible;
    static inline bool s_isChangingDisplay;
    static inline bool s_isAllScreensOption;

    static SDL_Surface* GetIconSurface(void* pIconBmp, size_t iconSize);
    static void SetIcon(void* pIconBmp, size_t iconSize);
    static void SetIcon(ELedAura mode);
    static const char* GetTitle();
    static void SetTitle(const char* title = nullptr);
    static void SetTitleBarColour();
    static bool IsFullscreen();
    static bool SetFullscreen(bool isEnabled);
    static void SetFullscreenCursorVisibility(bool isVisible);
    static bool IsMaximised();
    static EWindowState SetMaximised(bool isEnabled);
    static SDL_Rect GetDimensions();
    static void GetSizeInPixels(int* w, int* h);
    static float GetDisplayScale();
    static void SetDimensions(int w, int h, int x = SDL_WINDOWPOS_CENTERED, int y = SDL_WINDOWPOS_CENTERED);
    static void ResetDimensions();
    static SDL_WindowFlags GetWindowFlags();
    static int GetDisplayCount();
    static int GetDisplay();
    static void SetDisplay(int displayIndex);
    static bool CanSpanDisplays();
    static bool IsAllDisplays(int displayIndex);
    static SDL_Rect GetAllDisplaysBounds();
    static std::vector<SDL_DisplayMode> GetDisplayModes(bool ignoreInvalidModes = true, bool ignoreRefreshRates = true);
    static int FindNearestDisplayMode();
    static bool IsPositionValid();
    static void Init(const char* sdlVideoDriver = nullptr);
    static void Update();
    static void DrainImGuiEvents();
};
