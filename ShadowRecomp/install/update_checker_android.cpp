#include "update_checker.h"

// The upstream updater polls the PC release page, which doesn't apply to this fork.
void UpdateChecker::initialize()
{
}

bool UpdateChecker::start()
{
    return false;
}

UpdateChecker::Result UpdateChecker::check()
{
    return Result::AlreadyUpToDate;
}

void UpdateChecker::visitWebsite()
{
}
