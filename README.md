# clj-doc-browse

[![Clojars Project](https://img.shields.io/clojars/v/io.github.dcj/clj-doc-browse.svg)](https://clojars.org/io.github.dcj/clj-doc-browse)

Runtime classpath-based documentation browser for Clojure libraries that embed Markdown docs in their JARs.

## What it does

Libraries built with [codox-md](https://github.com/dcj/codox-md) include Markdown API documentation as classpath resources under `docs/<group>/<artifact>/`. This library discovers those resources at runtime and provides a simple API for listing, reading, and searching them from the REPL.

## Quick start

Add to your `:dev` or `:nrepl` alias:

```clojure
;; deps.edn
:nrepl {:extra-deps {io.github.dcj/clj-doc-browse {:mvn/version "0.1.0"}
                     ;; ... other dev deps
                     }}
```

From the REPL:

```clojure
(require '[doc.browse :as docs])

;; What libraries have embedded docs?
(docs/libraries)
;; => [{:name "io.github.dcj/codox-md", :version "0.1.0-SNAPSHOT", ...}
;;     {:name "com.example/my-lib", :version "1.0.0", ...}]

;; List documented namespaces for a library
(docs/namespaces "io.github.dcj/codox-md")
;; => ["codox.md.build" "codox.writer.markdown"]

;; Read the docs for a namespace
(docs/print-doc "codox.md.build")
;; prints the full Markdown API documentation

;; Full-text search across all docs
(docs/search "classpath")
;; => [{:library "com.dcj/clj-doc-browse"
;;      :namespace "doc.browse"
;;      :line 42
;;      :context "Scan the classpath for all docs/ resources."} ...]
```

## API

### `(libraries)`

Returns a vector of maps describing all documented libraries on the classpath. Each map contains `:name`, `:group`, `:artifact`, `:version`, and `:description`.

### `(namespaces lib-name)`

Lists documented namespace names for a library. `lib-name` can be `"group/artifact"` or just `"artifact"`.

### `(show ns-or-path)`

Returns the raw Markdown string for a namespace. Accepts a namespace name (`"my.ns"`) which searches all libraries, or a qualified path (`"com.example/my-lib/my.ns"`).

### `(search query)`

Case-insensitive substring search across all doc resources. Returns a vector of match maps with `:library`, `:namespace`, `:line`, and `:context`.

### `(print-doc ns-or-path)`

Convenience wrapper that calls `show` and prints to `*out*`.

### `(clear-cache!)`

Clears the doc discovery cache. Call after dynamically adding libraries to the classpath.

## Resource convention

Libraries embed docs at:

```
docs/<group-id>/<artifact-id>/
  index.md              # YAML frontmatter with library metadata
  <namespace>.md        # One file per namespace
  guides/               # Optional supplemental docs
```

The `index.md` frontmatter provides discovery metadata:

```yaml
---
library: com.example/my-lib
version: 1.0.0
description: "A useful library"
---
```

## Emacs integration

For Emacs/CIDER users, see [clj-doc-browse.el](https://github.com/dcj/clj-doc-browse-el) which provides `M-x clj-doc-browse` for rendered Markdown viewing with source link navigation.

## AI assistant integration

With [Claude Code](https://claude.com/claude-code) and [clojure-mcp](https://github.com/nicpjocson/clojure-mcp), a `/deps-docs` skill can query these docs via the nREPL connection. This lets the AI assistant read your dependency APIs directly instead of relying on training data. See the [codox-md README](https://github.com/dcj/codox-md#ai-assistant-integration-claude-code) for setup details.

## Related projects

- [codox-md](https://github.com/dcj/codox-md) — Generates the Markdown docs at build time
- [clj-doc-browse.el](https://github.com/dcj/clj-doc-browse-el) — Emacs/CIDER frontend

## License

Copyright (C) 2026 Clark Communications Corporation

[MIT License](LICENSE)
