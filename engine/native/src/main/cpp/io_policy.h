#pragma once

#include <cstddef>
#include <string>

namespace cortex::io {

enum RuleFlags : int {
    kRecursive = 1 << 0,
    kDeny = 1 << 1,
};

struct Rule {
    std::string from;
    std::string to;
    int uid;
    int flags;
};

/**
 * Path rule table, mirrored into this process by the Kotlin `IoRuleTable`.
 *
 * The native table is populated only through [add]/[remove]/[clear]; it never
 * seeds itself, so the syscall hooks and the Kotlin policy answer identically.
 *
 * Matching is longest-prefix first. A recursive rule also matches `from + "/"`
 * (a path boundary, never a bare string prefix), so `/sdcard` does not capture
 * `/sdcard2`. A deny rule never rewrites: it reports denial and the caller
 * returns `EACCES`.
 */
void add(const char* from, const char* to, int uid, int flags);
bool remove(const char* from, int uid);
void clear();
size_t size();

/** Longest-prefix translation. Returns [path] when nothing matches or is denied. */
std::string translate(const std::string& path, int uid);

/** True when the winning rule denies [path]. */
bool denied(const std::string& path, int uid);

/**
 * True when [path] is covered by a non-deny rule, i.e. it belongs to the
 * sandbox's own tree. Used to refuse operations that would escape the sandbox
 * (executing a host binary, for instance).
 */
bool isManaged(const std::string& path, int uid);

}  // namespace cortex::io
