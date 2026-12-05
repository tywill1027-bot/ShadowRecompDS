#include <os/process.h>
#include <os/logger.h>

#include <fstream>

// On Android there is no executable folder we can write to. Everything that the PC
// build keeps next to the executable (config, saves, the installed game in ./game)
// lives in the app's external files directory instead:
//   /storage/emulated/0/Android/data/<package>/files/
// That folder is visible over USB/adb, so game files can be copied in directly.
// The Java activity calls getExternalFilesDir() before loading this library so the
// folder exists. This runs during static initialisation, before SDL/JNI are usable,
// so the package name comes from /proc instead of the Android APIs.

static std::string GetPackageName()
{
    std::ifstream cmdline("/proc/self/cmdline", std::ios::binary);
    std::string name;
    std::getline(cmdline, name, '\0');

    // Strip a ":process" suffix if the activity runs in a named process.
    if (auto colon = name.find(':'); colon != std::string::npos)
        name.resize(colon);

    return name;
}

std::filesystem::path os::process::GetExecutablePath()
{
    return GetExecutableRoot() / "ShadowRecomp";
}

std::filesystem::path os::process::GetExecutableRoot()
{
    static const std::filesystem::path s_root = []
    {
        std::filesystem::path root = std::filesystem::path("/storage/emulated/0/Android/data") / GetPackageName() / "files";
        std::error_code ec;
        std::filesystem::create_directories(root, ec);

        // portable.txt makes the user folder (config, saves) the same as this root.
        std::ofstream(root / "portable.txt", std::ios::app);
        return root;
    }();

    return s_root;
}

std::filesystem::path os::process::GetWorkingDirectory()
{
    char cwd[PATH_MAX] = {};
    if (getcwd(cwd, sizeof(cwd)) != nullptr)
        return std::filesystem::path(std::u8string_view((const char8_t*)(cwd)));

    return std::filesystem::path();
}

bool os::process::SetWorkingDirectory(const std::filesystem::path& path)
{
    return chdir(path.c_str()) == 0;
}

bool os::process::StartProcess(const std::filesystem::path& path, const std::vector<std::string>& args, std::filesystem::path work)
{
    // Apps can't relaunch themselves by exec'ing a binary. Restarts are handled by the
    // Java side; callers fall back to exiting.
    LOGFN_WARNING("StartProcess is not supported on Android ({})", path.string());
    return false;
}

void os::process::CheckConsole()
{
    // Logs go to logcat, so always keep logging on.
    g_consoleVisible = true;
}

void os::process::ShowConsole()
{
    g_consoleVisible = true;
}
