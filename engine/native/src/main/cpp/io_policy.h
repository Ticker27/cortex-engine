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

void add(const char* from, const char* to, int uid, int flags);
bool remove(const char* from, int uid);
void clear();
size_t size();

/**
 * Longest-prefix translation. Returns `path` unchanged when nothing matches or
 * when the winning rule is a deny rule — a denied path is handled by the caller
 * (returning EACCES), not by rewriting it somewhere else.
 */
std::string translate(const std::string& path, int uid);

bool denied(const std::string& path, int uid);

}  // namespace cortex::io
