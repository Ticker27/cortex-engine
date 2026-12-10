#include "io_policy.h"

#include <algorithm>
#include <mutex>
#include <shared_mutex>
#include <vector>

#include "log.h"

namespace cortex::io {
namespace {

std::shared_mutex g_mutex;
std::vector<Rule> g_rules;

bool uidMatches(const Rule& rule, int uid) {
    return rule.uid == -1 || rule.uid == uid;
}

bool matchesRecursivePrefix(const std::string& path, const std::string& prefix) {
    if (path == prefix) return true;
    if (path.size() <= prefix.size() || path.compare(0, prefix.size(), prefix) != 0) {
        return false;
    }
    return prefix.back() == '/' || path[prefix.size()] == '/';
}

const Rule* findLongest(const std::string& path, int uid, std::string* matchedPrefix) {
    const Rule* best = nullptr;
    size_t bestLen = 0;

    for (const auto& rule : g_rules) {
        if (!uidMatches(rule, uid)) continue;

        const bool recursive = (rule.flags & kRecursive) != 0;
        const bool hit = recursive ? matchesRecursivePrefix(path, rule.from)
                                   : path == rule.from;
        if (!hit) continue;

        if (rule.from.size() > bestLen) {
            bestLen = rule.from.size();
            best = &rule;
            if (matchedPrefix != nullptr) *matchedPrefix = rule.from;
        }
    }
    return best;
}

}  // namespace

void add(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr || from[0] != '/' || to[0] != '/') {
        LOGE("io rule rejected: %s -> %s", from ? from : "(null)", to ? to : "(null)");
        return;
    }

    std::unique_lock lock(g_mutex);
    auto it = std::find_if(g_rules.begin(), g_rules.end(), [&](const Rule& r) {
        return r.from == from && r.uid == uid;
    });
    if (it != g_rules.end()) {
        it->to = to;
        it->flags = flags;
    } else {
        g_rules.push_back(Rule{from, to, uid, flags});
    }
    LOGD("io rule add: %s -> %s (uid=%d, flags=%d)", from, to, uid, flags);
}

bool remove(const char* from, int uid) {
    if (from == nullptr) return false;
    std::unique_lock lock(g_mutex);
    const auto before = g_rules.size();
    g_rules.erase(
        std::remove_if(g_rules.begin(), g_rules.end(),
                       [&](const Rule& r) { return r.from == from && r.uid == uid; }),
        g_rules.end());
    return g_rules.size() != before;
}

void clear() {
    std::unique_lock lock(g_mutex);
    g_rules.clear();
}

size_t size() {
    std::shared_lock lock(g_mutex);
    return g_rules.size();
}

std::string translate(const std::string& path, int uid) {
    std::shared_lock lock(g_mutex);
    std::string prefix;
    const Rule* rule = findLongest(path, uid, &prefix);
    if (rule == nullptr) return path;
    if ((rule->flags & kDeny) != 0) return path;

    std::string out = rule->to;
    out.append(path, prefix.size(), std::string::npos);
    return out;
}

bool denied(const std::string& path, int uid) {
    std::shared_lock lock(g_mutex);
    const Rule* rule = findLongest(path, uid, nullptr);
    return rule != nullptr && (rule->flags & kDeny) != 0;
}

}  // namespace cortex::io
