#include "app.h"
#include <gpu/video.h>
#include <kernel/function.h>
#include <ui/game_window.h>
#include <os/process.h>
#include <user/config.h>
#include <audio/audio.h>
#include <volk.h>
#include <user/paths.h>
#include <user/registry.h>
#include <chrono>
#include <thread>
#include <audio/driver/sdl3_driver.h>
#include <cpu/guest_thread.h>
#include <gpu/frame_pacing/timer_resolution.h>
#include <input/input.h>
#include <patches/multiplayer_mod_patches.h>
#include <misc/rich_presence/shadow_rpc.h>

std::atomic<bool> shouldQuit = false;

#ifdef __ANDROID__
#include <patches/dual_screen_patches.h>
#include <sdl_listener.h>
#include <condition_variable>
#include <mutex>

// Android keeps the game thread running when the app leaves the screen, so cutscenes and
// gameplay carried on unseen. Hold the game thread at the start of its next frame while the
// app is in the background, the way a console suspends a game, and let it go on return.
static std::mutex g_backgroundMutex;
static std::condition_variable g_backgroundCv;
static bool g_inBackground = false;

void GuestClock_Suspend();
void GuestClock_Resume();

class BackgroundPauseSDLEventListener : public SDLEventListener
{
public:
	bool OnSDLEvent(SDL_Event* event) override
	{
		if (event->type == SDL_EVENT_DID_ENTER_BACKGROUND || event->type == SDL_EVENT_WILL_ENTER_FOREGROUND)
		{
			const bool background = event->type == SDL_EVENT_DID_ENTER_BACKGROUND;
			{
				std::lock_guard lock(g_backgroundMutex);
				g_inBackground = background;
			}

			if (background)
				GuestClock_Suspend();
			else
				GuestClock_Resume();

			g_backgroundCv.notify_all();
		}
		return false;
	}
};
static BackgroundPauseSDLEventListener g_backgroundPauseSDLEventListener;

static void WaitWhileInBackground()
{
	std::unique_lock lock(g_backgroundMutex);
	g_backgroundCv.wait(lock, [] { return !g_inBackground || shouldQuit.load(); });
}
#endif


static void CloseAndSaveResources()
{
	RichPresence::ShadowRpc::Stop();
	Video::Shutdown();
	AudioShutDown();
	Config::Save();
	TimerResolution::Release();
	if (m_TLS)
	{
		delete(m_TLS);
		m_TLS = nullptr;
	}
}

void App::Restart(std::vector<std::string> restartArgs)
{
	CloseAndSaveResources();
	os::process::StartProcess(os::process::GetExecutablePath(), restartArgs, os::process::GetWorkingDirectory());
	std::_Exit(0);
}

void App::Exit()
{
	CloseAndSaveResources();
	std::_Exit(0);
}

bool App::isInMainMenu() // 7 is library
{
	return s_gamemode == -1 || s_gamemode == 7;
}

bool Window_OnSDLEvent(void*, SDL_Event* event);

//main game loop
X86_FUNC_IMPL(__imp__sub_57630);
X86_OVERRIDE_FUNC(sub_57630)
{
#ifdef __ANDROID__
	WaitWhileInBackground();
#endif
	double targetFps = GetTargetFPS();
	if (targetFps >= FPS_MIN && targetFps < GetUnlockedFPS())
	{
		double targetDeltaTime = 1.0 / targetFps;

		auto frameTime_HHC = X86_LOAD_F32(0x541FA8);
		if (abs(frameTime_HHC - targetDeltaTime) < 0.00001)
			X86_STORE_F32(0x541FA8, targetDeltaTime);
	}

	App::s_deltaTime = X86_LOAD_F32(0x541FA8);
	App::s_time += App::s_deltaTime;
	App::s_gamemode = X86_LOAD_U32(0x5022A4);
	Video::BeginGameThreadProfiler();
	MultiplayerPatchesUpdate(ctx, base);
	__imp__sub_57630(ctx, base);
	Video::EndGameThreadProfiler();

#ifdef __ANDROID__
	DualScreen_PublishFrame();
#endif
	//std::this_thread::sleep_for(std::chrono::milliseconds(16));

}

//init
X86_FUNC_IMPL(__imp__sub_11AD0);
X86_OVERRIDE_FUNC(sub_11AD0)
{
	App::s_isInit = true;
	App::s_language = Config::Language;
	App::s_voiceLanguage = Config::VoiceLanguage;

	Registry::Save();

	__imp__sub_11AD0(ctx, base);
}

//Set Voice Language
X86_FUNC_IMPL(__imp__sub_55BE0);
X86_OVERRIDE_FUNC(sub_55BE0)
{
	__imp__sub_55BE0(ctx, base);

	X86_STORE_U32(0x54DD8C, (uint32_t)Config::VoiceLanguage.Value);
}


// We need to call SDL_PumpEvents and SDL_FlushEvents in the Main Thread of our program in a function that run every frames.
// If we don't, the game window will act unresponsive, preventing resizing, closing, etc to work.
// unfortunately Shadow immediately create a new thread in the entry point function and move on
// So we do a mid asm hook in the entry point function and put our loop there instead
void UpdateSDLEventsMidAsmHook(X86Context& __restrict ctx, uint8_t* base)
{
	[[maybe_unused]] SDL_Event event;
	while (!shouldQuit)
	{
		// fix unresponsive window
		if (std::this_thread::get_id() == App::s_mainThreadId)
		{
			MainThreadDispatcher::Get().Flush(); // This runs the callbacks needed from user's config
			SDL_PumpEvents();
			SDL_FlushEvents(SDL_EVENT_FIRST, SDL_EVENT_LAST);
			GameWindow::Update();
			input::Update();
		}

#ifdef __ANDROID__
		// SDL's Android wait never blocks here (it keeps waking on its lifecycle semaphore), which
		// pinned a big core at 100% for nothing. Events were just pumped and flushed, so a short
		// sleep is all this loop needs; 2 ms keeps input polling at ~500 Hz.
		std::this_thread::sleep_for(std::chrono::milliseconds(2));
#else
		SDL_WaitEventTimeout(&event, 8);
#endif
	}
}
