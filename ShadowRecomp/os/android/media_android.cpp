#include <os/media.h>

// Detecting other apps' audio playback needs Java's AudioManager; not wired up yet.
bool os::media::IsSupported()
{
    return false;
}

bool os::media::IsExternalMediaPlaying()
{
    return false;
}
