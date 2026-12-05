#pragma once

#include <string>

// Android shared-storage helpers for the installer's file picker.
namespace os::android
{
    // True when the app holds "All files access" (MANAGE_EXTERNAL_STORAGE), which the
    // installer needs to read the picked ISO, or an extracted game folder, by path.
    bool HasAllFilesAccess();

    // Opens the system settings page where the user grants "All files access".
    void RequestAllFilesAccess();

    // Maps a document URI from the system file picker to a filesystem path, e.g.
    // content://com.android.externalstorage.documents/document/primary%3AGames%2Fshadow.iso
    // -> /storage/emulated/0/Games/shadow.iso. Returns an empty string when the URI's
    // provider has no filesystem path behind it.
    std::string ContentUriToPath(const std::string& uri);
}
