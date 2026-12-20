# Padikit Studio development

Read PROJECT.md, UPDATE.md and PROGRESS.md first. For a general “Proceed” also consult ROADMAP, MASTER_PLAN, BUG_TRACKER, CHANGELOG, ARCHITECTURE and TEST_REPORT. Verify branch, working tree and latest source. Inspect relevant modules and reuse existing features. Preserve user work, older projects, offline Creative Flow B and the five workspaces. Keep CREATIVE and STUDIO storage IDs for Canva and Cameo.

Use incremental commits on develop. Reserve main for approved stable milestones. No force pushes, destructive migrations or visibility changes. Keep com.padikit.studio and increase versionCode for releases. Never commit keys, credentials or customer files. Sign upgrades privately with the persistent key. Respect font and model licenses. MCP stays deferred.

Update scope, progress, changelog, bug tracker and test report at milestones. Update VERSION.json and Gradle together. Test geometry, persistence and exports. Run CI build, lint and tests. Record commit and run IDs, distinguish emulator checks from real phones and cutters, and document limitations.

## Nico Cortex
After reading project docs, run python tools/cortex/cortex.py find "feature or symbol" --budget 600 for unfamiliar code. Use impact SYMBOL before cross-module edits and resume for checkpoints. Verify candidate links in source. Record durable decisions, bugs, fixes and features in project docs or reviewed Cortex notes. Never commit caches. See tools/cortex/README.md. If Python is unavailable, use targeted source search.
