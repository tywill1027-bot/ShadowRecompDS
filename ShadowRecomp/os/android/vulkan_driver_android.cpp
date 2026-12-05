// Loads the bundled Mesa Turnip Vulkan driver through libadrenotools in place of the
// stock Qualcomm driver, which lacks shaderInt64 (needed by the recompiled shaders).
// plume calls plume_android_get_instance_proc_addr() before creating its instance.

#include <adrenotools/driver.h>
#include <android/log.h>
#include <dlfcn.h>
#include <sys/stat.h>
#include <cstdlib>
#include <string>
#include <vulkan/vulkan_core.h>

#define LOG_TAG "ShadowRecomp-Vulkan"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

static constexpr const char* DRIVER_NAME = "libvulkan_freedreno.so";

extern "C" PFN_vkGetInstanceProcAddr plume_android_get_instance_proc_addr()
{
    static PFN_vkGetInstanceProcAddr s_getInstanceProcAddr = []() -> PFN_vkGetInstanceProcAddr
    {
        const char* systemDriver = getenv("SHADOW_USE_SYSTEM_VULKAN");
        if (systemDriver != nullptr && systemDriver[0] == '1')
        {
            LOGI("Using the system Vulkan driver (SHADOW_USE_SYSTEM_VULKAN=1).");
            return nullptr;
        }

        const char* nativeLibDir = getenv("SHADOW_NATIVE_LIB_DIR");
        if (nativeLibDir == nullptr || nativeLibDir[0] == '\0')
        {
            LOGW("SHADOW_NATIVE_LIB_DIR is not set, using the system Vulkan driver.");
            return nullptr;
        }

        std::string libDir = nativeLibDir;
        if (libDir.back() != '/')
            libDir += '/';

        struct stat st;
        if (stat((libDir + DRIVER_NAME).c_str(), &st) != 0)
        {
            LOGW("%s%s not found, using the system Vulkan driver.", libDir.c_str(), DRIVER_NAME);
            return nullptr;
        }

        void* handle = adrenotools_open_libvulkan(RTLD_NOW | RTLD_LOCAL, ADRENOTOOLS_DRIVER_CUSTOM,
            nullptr, libDir.c_str(), libDir.c_str(), DRIVER_NAME, nullptr, nullptr);

        if (handle == nullptr)
        {
            LOGW("adrenotools failed to load %s (%s), using the system Vulkan driver.", DRIVER_NAME, dlerror());
            return nullptr;
        }

        auto getInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(handle, "vkGetInstanceProcAddr"));
        if (getInstanceProcAddr == nullptr)
        {
            LOGW("%s has no vkGetInstanceProcAddr, using the system Vulkan driver.", DRIVER_NAME);
            return nullptr;
        }

        LOGI("Loaded the Turnip Vulkan driver from %s.", libDir.c_str());
        return getInstanceProcAddr;
    }();

    return s_getInstanceProcAddr;
}
