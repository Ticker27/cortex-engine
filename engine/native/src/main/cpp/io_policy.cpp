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

std::string normalize(const std::string& path) {
    if (path.size() <= 1) return path;
    size_t end = path.size();
    while (end > 1 && path[end - 1] == '/') end--;
    return path.substr(0, end);
}

/**
 * Recursive matching on a path boundary: `/data/user/0/pkg` matches
 * `/data/user/0/pkg/files` but not `/data/user/0/pkg2`.
 */
bool hits(const Rule& rule, const std::string& path) {
    const bool recursive = (rule.flags & kRecursive) != 0;
    if (!recursive) return path == rule.from;
    if (path == rule.from) return true;
    if (rule.from == "/") return path[0] == '/';
    if (path.size() <= rule.from.size()) return false;
    if (path.compare(0, rule.from.size(), rule.from) != 0) return false;
    return path[rule.from.size()] == '/';
}

const Rule* findLongest(const std::string& path, int uid) {
    const Rule* best = nullptr;
    size_t bestLen = 0;
    for (const auto& rule : g_rules) {
        if (!uidMatches(rule, uid)) continue;
        if (!hits(rule, path)) continue;
        if (best == nullptr || rule.from.size() > bestLen) {
            best = &rule;
            bestLen = rule.from.size();
        }
    }
    return best;
}

}  // namespace

void add(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr || from[0] != '/') {
        LOGE("io rule rejected: %s -> %s", from ? from : "(null)", to ? to : "(null)");
        return;
    }
    const std::string key = normalize(from);
    std::unique_lock lock(g_mutex);
    auto it = std::find_if(g_rules.begin(), g_rules.end(), [&](const Rule& r) {
        return r.from == key && r.uid == uid;
    });
    if (it != g_rules.end()) {
        it->to = to;
        it->flags = flags;
    } else {
        g_rules.push_back(Rule{key, to, uid, flags});
    }
    LOGD("io rule add: %s -> %s (uid=%d, flags=%d)", key.c_str(), to, uid, flags);
}

bool remove(const char* from, int uid) {
    if (from == nullptr) return false;
    const std::string key = normalize(from);
    std::unique_lock lock(g_mutex);
    const auto before = g_rules.size();
    g_rules.erase(
        std::remove_if(g_rules.begin(), g_rules.end(),
                       [&](const Rule& r) { return r.from == key && r.uid == uid; }),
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
    const Rule* rule = findLongest(path, uid);
    if (rule == nullptr) return path;
    if ((rule->flags & kDeny) != 0) return path;
    return rule->to + path.substr(rule->from.size());
}

bool denied(const std::string& path, int uid) {
    std::shared_lock lock(g_mutex);
    const Rule* rule = findLongest(path, uid);
    return rule != nullptr && (rule->flags & kDeny) != 0;
}

bool isManaged(const std::string& path, int uid) {
    std::shared_lock lock(g_mutex);
    const Rule* rule = findLongest(path, uid);
    return rule != nullptr && (rule->flags & kDeny) == 0;
}

}  // namespace cortex::io
