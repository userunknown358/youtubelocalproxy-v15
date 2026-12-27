# PLS_READ

Read this first.

## Rules
**Never modify the client APK (user rule). Changes are made in the proxy.**
1. **Always update `HANDOFF.md` whenever you update the source.** Any change to anything under `app/`,
   `tools/`, the build files or the scripts must be reflected in `HANDOFF.md` in the same delivery: what
   changed, why, what is untested/unverified, what is still open, and any new build or environment notes.
   Keep it a full handoff, not a diff: someone starting cold must be able to continue from it.
2. Also add an entry to `CHANGELOG.md` for every change.
3. **Never deliver a patch, diff or overlay of the source (no partial zips, `.patch` files or "changed files only" archives). Always deliver the FULL, complete source as one zip.** Every delivery must contain the whole tree (all of `app/`, `tools/`, build files, scripts, docs), so it can be built as it is, without applying anything onto an earlier version.
4. Update the zip you deliver in `/source/`, including `HANDOFF.md`, `CHANGELOG.md`, `debug.keystore` (the keys used to sign the APK), and this file.
5. Say plainly what was not run or verified on a device. Do not claim something works unless it was tested.
6. Hand-written protobuf classes in `app/src/main/java/com/viitube/proxy/proto/` are never regenerated
   wholesale (see `HANDOFF.md`).
7. **IGNORE IT IF WORKING FROM ZIP ONLY** If you are working from the uncompressed folder only
 (if the source is already extracted), re-zip the ENTIRE source (full tree, never a patch) and put it in `/source/` once something has been finished.