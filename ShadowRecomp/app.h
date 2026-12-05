#pragma once

#include <user/config.h>
#include <thread>

enum ELedAura
{
    LED_AURA_NEUTRAL = 0, 
    LED_AURA_HERO,
    LED_AURA_VILLAIN
};

class App
{
public:
    static inline bool s_isInit;
    // The thread main() runs on. Set at the top of main(): on Android, static initializers
    // run on the Java UI thread that loads the library, not on SDL's main thread.
    static inline std::thread::id s_mainThreadId;
    static inline bool s_isLoading;
    static inline bool s_isSaving;
	static inline std::atomic<ELedAura> s_chaosMode = LED_AURA_NEUTRAL;

    static inline ELanguage s_language;
    static inline EVoiceLanguage s_voiceLanguage;
    static inline double s_deltaTime;
    static inline double s_time = 0.0; // How much time elapsed since the game started.
    static inline int32_t s_gamemode = 0;

    static void Restart(std::vector<std::string> restartArgs = {});
    static void Exit();
    static bool isInMainMenu();
};
