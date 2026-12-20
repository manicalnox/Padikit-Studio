# Nico Cortex 1.0

Offline developer utility for Python 3.10+. No packages, API keys, model calls or Android runtime dependencies. Copy tools/cortex to another checkout to reuse it. Run from the project root.

```sh
python tools/cortex/cortex.py index
python tools/cortex/cortex.py find "cut node" --lines 6 --history --budget 600
python tools/cortex/cortex.py impact CutNodeEditor --depth 2
python tools/cortex/cortex.py duplicates
python tools/cortex/cortex.py resume
python tools/cortex/cortex.py note "Verified open curves after reload" --kind checkpoint
python tools/cortex/cortex.py find "trace" --root . --root ../another-app
python tools/cortex/cortex.py map
python tools/cortex/test_cortex.py
```

Each query checks file hashes, reparses changes and removes deleted files. Index metadata stays in ~/.nico-cortex. Delete that directory to clear caches. No background process. Git history requires a local Git checkout. The optional map command creates CORTEX_MAP.md and subsequent scans keep it updated. Leave generated maps local unless wanted in version control.

Notes append to CORTEX_MEMORY.md. Use --kind bug, fix, decision, feature or checkpoint. Include the symbol name for retrieval. Review and commit non-sensitive notes to carry them between checkouts. Resume reads progress, updates, bugs, recent notes and Git status. Keep existing project documents authoritative. Never store private data or credentials. Run on trusted source trees only. Snippets and history can include private text.

Python uses AST. Kotlin, Java and JS/TS use lightweight patterns. Calls are name matches and capitalized qualifiers, including ambiguous matches across packages and nested functions. Lambdas, overloads, multiline expressions and dynamic dispatch can produce missing or extra links. Duplicate candidates use matching parsed bodies, ignoring some literals and comments. Inspect source before editing. No automatic code changes. Budget uses roughly four characters per token, shared across roots. It cannot measure account usage.

Validation on 50 Kotlin files from Padikit Studio develop be2f64a found 371 symbols and 1,064 candidate links. Repeat scan parsed zero unchanged files. Six CLI regression tests cover callers, cache and map updates, notes, duplicates, budget and excluded directories. No Android build required for local CLI use.
