#pragma once

#include <string>

namespace cortex::io {

/**
 * The native mirror of the Kotlin [IoRuleTable].
 *
 * The Kotlin side owns the canonical rule set and mirrors every mutation here
 * through JNI; this table never seeds a rule of its own. Both sides consult
 * the same longest-prefix, path-boundary matching logic, so the hooks enforce
 * exactly what [translate] reports.
 *
 * A rule is `(from, to, uid, flags)`. `uid == -1` applies to every process.
 * Without the recursive flag a rule hits on exact equality; with it a rule
 * also hits on `from + "/"` prefixes (path boundary, not bare string prefix).
 * A deny rule never rewrites — it reports deny and the caller turns that into
 * `EACCES`. A deeper allow rule overrides a broader deny.
 */

/** Add a mapping rule. `uid = -1` means all; flags may include kRecursive (1) / kDeny (2). */
void add(const char* from, const char* to, int uid, int flags);

/** @return true when a rule with that exact source existed. */
bool remove(const char* from, int uid);

/** Target of [path] for [uid], or [path] unchanged when nothing matches / denied. */
const std::string& translate(const std::string& path, int uid);

/** True when the rule set would deny access to [path] for [uid]. */
bool denied(const std::string& path, int uid);

/** True when [path] is covered by a non-deny rule (belongs to the sandbox). */
bool isManaged(const std::string& path, int uid);

/** Drop every rule. Used on teardown and between slot generations. */
void clear();

/** Number of live rules. */
int size();

}  // namespace cortex::io
