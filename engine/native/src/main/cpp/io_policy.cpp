#include "io_policy.h"

#include <cstring>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace cortex::io {
namespace {

struct Rule {
    std::string from;
    std::string to;
    int uid = -1;
    int flags = 0;

    bool recursive() const { return flags & 1; }
    bool deny() const { return flags & 2; }
};

struct Key {
    std::string from;
    int uid;
    bool operator==(const Key& o) const {
        return from == o.from && uid == o.uid;
    }
};

struct KeyHash {
    size_t operator()(const Key& k) const noexcept {
        return std::hash<std::string>{}(k.from) ^ (std::hash<int>{}(k.uid) << 1);
    }
};

std::mutex g_lock;
std::unordered_map<Key, Rule, KeyHash> g_rules;

// Scratch buffer for translate() results. thread_local so concurrent calls
// from two threads do not clobber each other's output.
thread_local std::string g_out;

std::string normalize(const char* path) {
    if (path == nullptr || path[0] == '\0') return {};
    std::string p(path);
    while (p.size() > 1 && p.back() == '/') p.pop_back();
    return p;
}

bool hits(const Rule& rule, const std::string& path) {
    if (!rule.recursive()) return path == rule.from;
    if (path == rule.from) return true;
    if (rule.from == "/") return path.front() == '/';
    return path.compare(0, rule.from.size() + 1, rule.from + "/") == 0;
}

}  // namespace

void add(const char* from, const char* to, int uid, int flags) {
    if (from == nullptr || to == nullptr) return;
    std::string norm = normalize(from);
    if (norm.empty() || norm.front() != '/') return;
    std::lock_guard<std::mutex> lk(g_lock);
    g_rules[Key{norm, uid}] = Rule{norm, to, uid, flags};
}

bool remove(const char* from, int uid) {
    if (from == nullptr) return false;
    std::string norm = normalize(from);
    std::lock_guard<std::mutex> lk(g_lock);
    return g_rules.erase(Key{norm, uid}) > 0;
}

const std::string& translate(const std::string& path, int uid) {
    std::lock_guard<std::mutex> lk(g_lock);
    const Rule* best = nullptr;
    for (const auto& [key, rule] : g_rules) {
        if (rule.uid != uid && rule.uid != -1) continue;
        if (!hits(rule, path)) continue;
        if (best == nullptr || rule.from.size() > best->from.size()) best = &rule;
    }
    if (best == nullptr || best->deny()) {
        g_out = path;
        return g_out;
    }
    g_out = best->to + path.substr(best->from.size());
    return g_out;
}

bool denied(const std::string& path, int uid) {
    std::lock_guard<std::mutex> lk(g_lock);
    for (const auto& [key, rule] : g_rules) {
        if (rule.uid != uid && rule.uid != -1) continue;
        if (!hits(rule, path)) continue;
        if (rule.deny()) return true;
    }
    return false;
}

bool isManaged(const std::string& path, int uid) {
    std::lock_guard<std::mutex> lk(g_lock);
    for (const auto& [key, rule] : g_rules) {
        if (rule.uid != uid && rule.uid != -1) continue;
        if (!hits(rule, path)) continue;
        if (!rule.deny()) return true;
    }
    return false;
}

void clear() {
    std::lock_guard<std::mutex> lk(g_lock);
    g_rules.clear();
}

int size() {
    std::lock_guard<std::mutex> lk(g_lock);
    return static_cast<int>(g_rules.size());
}

}  // namespace cortex::io
