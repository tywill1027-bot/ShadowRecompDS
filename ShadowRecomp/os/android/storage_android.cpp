#include "storage_android.h"

#include <SDL3/SDL_system.h>
#include <jni.h>

namespace
{
    // Calls a static boolean/void method on io.github.shadowrecompds.ShadowActivity.
    bool CallActivityStatic(const char* name, bool returnsBoolean)
    {
        JNIEnv* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
        jobject activity = static_cast<jobject>(SDL_GetAndroidActivity());
        if (env == nullptr || activity == nullptr)
            return false;

        bool result = false;
        jclass cls = env->GetObjectClass(activity);
        jmethodID method = env->GetStaticMethodID(cls, name, returnsBoolean ? "()Z" : "()V");
        if (method != nullptr)
        {
            if (returnsBoolean)
                result = env->CallStaticBooleanMethod(cls, method);
            else
                env->CallStaticVoidMethod(cls, method);
        }

        if (env->ExceptionCheck())
        {
            env->ExceptionDescribe();
            env->ExceptionClear();
            result = false;
        }

        env->DeleteLocalRef(cls);
        env->DeleteLocalRef(activity);
        return result;
    }

    std::string PercentDecode(const std::string& text)
    {
        std::string out;
        out.reserve(text.size());
        for (size_t i = 0; i < text.size(); i++)
        {
            if (text[i] == '%' && i + 2 < text.size())
            {
                out += static_cast<char>(std::stoi(text.substr(i + 1, 2), nullptr, 16));
                i += 2;
            }
            else
            {
                out += text[i];
            }
        }
        return out;
    }
}

namespace os::android
{
    bool HasAllFilesAccess()
    {
        return CallActivityStatic("hasAllFilesAccess", true);
    }

    void RequestAllFilesAccess()
    {
        CallActivityStatic("requestAllFilesAccess", false);
    }

    std::string ContentUriToPath(const std::string& uri)
    {
        // Already a path (e.g. a dropped file).
        if (!uri.empty() && uri[0] == '/')
            return uri;

        // The document id is the last path segment: ".../document/<id>" or
        // ".../tree/<tree-id>/document/<id>".
        size_t documentPos = uri.rfind("/document/");
        if (documentPos == std::string::npos)
            return {};

        std::string authority;
        const std::string scheme = "content://";
        if (uri.compare(0, scheme.size(), scheme) == 0)
            authority = uri.substr(scheme.size(), uri.find('/', scheme.size()) - scheme.size());

        std::string id = PercentDecode(uri.substr(documentPos + 10));

        if (authority == "com.android.externalstorage.documents")
        {
            // "<volume>:<relative path>", volume is "primary" or an SD card id like "1234-ABCD".
            size_t colon = id.find(':');
            if (colon == std::string::npos)
                return {};

            std::string volume = id.substr(0, colon);
            std::string relative = id.substr(colon + 1);
            std::string root = volume == "primary" ? "/storage/emulated/0" : "/storage/" + volume;
            return relative.empty() ? root : root + "/" + relative;
        }

        if (authority == "com.android.providers.downloads.documents")
        {
            // Downloads exposes "raw:/storage/..." ids for files it can map to a path.
            const std::string raw = "raw:";
            if (id.compare(0, raw.size(), raw) == 0)
                return id.substr(raw.size());
        }

        return {};
    }
}
