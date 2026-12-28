#pragma once

namespace cortex::syscall_hooks {

/**
 * I/O path redirection at the syscall boundary.
 *
 * The engine intercepts every libc wrapper that takes a path and, before the
 * underlying syscall is issued, consults the native [io_policy] rule table:
 *
 *  1. `denied(path, uid)` — the rule set refuses access. Return `EACCES`.
 *  2. `translate(path, uid)` — the rule set rewrites the path into the host's
 *     virtual directory. Translate *and* proceed with the real syscall.
 *  3. Otherwise the original path is used unchanged.
 *
 * Relative paths are resolved against the process's cwd with a raw syscall
 * first, so translation never runs on a path that could be re-expanded and
 * re-translated (which would loop between the hook and the policy table).
 *
 * The hook set is installed once per process, by [install]. It is
 * deliberately small: every libc wrapper that crosses a filesystem boundary
 * is covered, and nothing else is touched.
 */

/** Install path hooks on all covered libc wrappers. Idempotent. */
bool install();

/** Remove the hooks. Idempotent. Does not clear the policy table. */
void uninstall();

/** @return true when [install] has run in this process. */
bool isInstalled();

}  // namespace cortex::syscall_hooks
