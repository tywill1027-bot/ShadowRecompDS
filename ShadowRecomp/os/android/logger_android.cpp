#include <os/logger.h>
#include <os/process.h>

#include <android/log.h>

static constexpr const char* LOG_TAG = "ShadowRecomp";

static int ToAndroidPriority(os::logger::ELogType type)
{
    switch (type)
    {
    case os::logger::ELogType::Warning:
        return ANDROID_LOG_WARN;
    case os::logger::ELogType::Error:
        return ANDROID_LOG_ERROR;
    case os::logger::ELogType::Utility:
        return ANDROID_LOG_DEBUG;
    default:
        return ANDROID_LOG_INFO;
    }
}

// Android drops stdout/stderr. Libraries such as plume report errors there, so pipe
// both into logcat from a background thread. Set up during static initialisation so
// output from early startup is captured too.
static void StartStdioRedirect()
{
    static int s_pipe[2];
    if (pipe(s_pipe) != 0)
        return;

    setvbuf(stdout, nullptr, _IOLBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);
    dup2(s_pipe[1], STDOUT_FILENO);
    dup2(s_pipe[1], STDERR_FILENO);

    std::thread([]
    {
        char buffer[1024];
        std::string line;
        ssize_t count;
        while ((count = read(s_pipe[0], buffer, sizeof(buffer))) > 0)
        {
            line.append(buffer, count);
            size_t newline;
            while ((newline = line.find('\n')) != std::string::npos)
            {
                __android_log_print(ANDROID_LOG_INFO, "ShadowRecomp-stdio", "%.*s", (int)newline, line.data());
                line.erase(0, newline + 1);
            }
        }
    }).detach();
}

static const bool g_stdioRedirected = (StartStdioRedirect(), true);

void os::logger::Init()
{
}

void os::logger::Log(const std::string_view str, ELogType type, const char* func)
{
    if (!ShouldLog())
        return;

    if (func)
        __android_log_print(ToAndroidPriority(type), LOG_TAG, "[%s] %.*s", func, (int)str.size(), str.data());
    else
        __android_log_print(ToAndroidPriority(type), LOG_TAG, "%.*s", (int)str.size(), str.data());
}

void os::logger::LogFile(const std::string_view str, const std::filesystem::path& fileName)
{
    if (!ShouldLog())
        return;

    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "%.*s '%s'...", (int)str.size(), str.data(), fileName.c_str());
}
