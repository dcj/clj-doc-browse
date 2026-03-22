(ns doc.browse
  "Runtime classpath-based Markdown documentation browser.

   Libraries that embed docs as resources under docs/<group>/<artifact>/
   can be discovered and browsed at runtime from the REPL."
  (:require [clojure.java.io :as io]
            [clojure.string :as str])
  (:import [java.io File]
           [java.util.jar JarFile JarEntry]))

;;; --- YAML frontmatter parsing ---

(defn- parse-frontmatter
  "Parse simple YAML frontmatter from a Markdown string.
   Returns [metadata-map remaining-content]."
  [content]
  (if (str/starts-with? content "---")
    (let [lines (str/split-lines content)
          end   (some (fn [[i line]]
                        (when (and (pos? i) (= "---" (str/trim line)))
                          i))
                      (map-indexed vector lines))]
      (if end
        (let [fm-lines (subvec (vec lines) 1 end)
              metadata (into {}
                             (keep (fn [line]
                                     (when-let [[_ k v] (re-matches #"(\w[\w-]*):\s+(.*)" line)]
                                       [k (str/replace v #"^\"|\"$" "")])))
                             fm-lines)
              body     (str/join "\n" (subvec (vec lines) (inc end)))]
          [metadata body])
        [{} content]))
    [{} content]))

;;; --- Classpath scanning ---

(defn- classpath-entries
  "Get all classpath entries as File objects from the java.class.path property."
  []
  (let [cp (System/getProperty "java.class.path")
        sep (System/getProperty "path.separator")]
    (mapv io/file (str/split cp (re-pattern (java.util.regex.Pattern/quote sep))))))

(defn- scan-jar-for-docs
  "Scan a JAR file for docs/ entries. Returns a seq of path strings."
  [^File jar-file]
  (try
    (with-open [jar (JarFile. jar-file)]
      (let [entries (enumeration-seq (.entries jar))]
        (vec (keep (fn [^JarEntry entry]
                     (let [name (.getName entry)]
                       (when (and (str/starts-with? name "docs/")
                                  (str/ends-with? name ".md")
                                  (not (.isDirectory entry)))
                         name)))
                   entries))))
    (catch Exception _ [])))

(defn- scan-dir-for-docs
  "Scan a directory for docs/ entries. Returns a seq of path strings."
  [^File dir]
  (let [docs-dir (io/file dir "docs")]
    (when (.isDirectory docs-dir)
      (->> (file-seq docs-dir)
           (filter (fn [^File f]
                     (and (.isFile f)
                          (str/ends-with? (.getName f) ".md"))))
           (map (fn [^File f]
                  (let [rel (.relativize (.toPath dir) (.toPath f))]
                    (str rel))))))))

(defn- scan-classpath
  "Scan the classpath for all docs/ resources. Returns a set of resource paths."
  []
  (let [entries (classpath-entries)]
    (into #{}
          (mapcat (fn [^File f]
                    (cond
                      (and (.isFile f) (str/ends-with? (.getName f) ".jar"))
                      (scan-jar-for-docs f)

                      (.isDirectory f)
                      (scan-dir-for-docs f)

                      :else nil)))
          entries)))

;;; --- Library discovery ---

(defn- parse-doc-path
  "Parse a docs/<group>/<artifact>/<rest> path into components."
  [path]
  (let [parts (str/split (str/replace-first path #"^docs/" "") #"/" 3)]
    (when (>= (count parts) 2)
      {:group    (first parts)
       :artifact (second parts)
       :file     (get parts 2)})))

(def ^:private doc-cache
  "Cache of discovered doc resources. Reset with `clear-cache!`."
  (atom nil))

(defn clear-cache!
  "Clear the doc discovery cache. Call after adding new libraries to the classpath."
  []
  (reset! doc-cache nil))

(defn- ensure-cache []
  (when-not @doc-cache
    (reset! doc-cache (scan-classpath)))
  @doc-cache)

(defn libraries
  "Scan the classpath for all libraries that provide embedded docs.
   Returns a vector of maps with :name, :group, :artifact, :version, :description."
  []
  (let [paths (ensure-cache)
        index-paths (filter #(str/ends-with? % "/index.md") paths)]
    (->> index-paths
         (map (fn [path]
                (let [{:keys [group artifact]} (parse-doc-path path)
                      content (some-> (io/resource path) slurp)
                      [fm _] (when content (parse-frontmatter content))]
                  (when (and group artifact)
                    {:name        (str group "/" artifact)
                     :group       group
                     :artifact    artifact
                     :version     (get fm "version")
                     :description (get fm "description")}))))
         (remove nil?)
         (sort-by :name)
         vec)))

(defn namespaces
  "List documented namespaces for a library.
   lib-name can be \"group/artifact\" or just \"artifact\"."
  [lib-name]
  (let [paths (ensure-cache)
        [group artifact] (if (str/includes? lib-name "/")
                           (str/split lib-name #"/" 2)
                           [nil lib-name])
        prefix (if group
                 (str "docs/" group "/" artifact "/")
                 nil)
        matches (filter (fn [path]
                          (let [parsed (parse-doc-path path)]
                            (and parsed
                                 (:file parsed)
                                 (if prefix
                                   (str/starts-with? path prefix)
                                   (= artifact (:artifact parsed)))
                                 (not (str/ends-with? (:file parsed) "index.md"))
                                 (not (str/starts-with? (:file parsed) "guides/")))))
                        paths)]
    (->> matches
         (map (fn [path]
                (-> (parse-doc-path path)
                    :file
                    (str/replace #"\.md$" ""))))
         sort
         vec)))

(defn show
  "Return the Markdown content for a namespace doc.
   Accepts:
     - A namespace name: \"mdns.core\" (searches all libraries)
     - A qualified path: \"energy.grid-coordination/clj-mdns/mdns.core\""
  [ns-or-path]
  (let [resource-path
        (if (str/includes? ns-or-path "/")
          ;; Qualified path
          (str "docs/" ns-or-path ".md")
          ;; Namespace name — search all libraries
          (let [paths (ensure-cache)
                target (str ns-or-path ".md")]
            (some (fn [path]
                    (when (str/ends-with? path target)
                      path))
                  paths)))]
    (when resource-path
      (some-> (io/resource resource-path) slurp))))

(defn search
  "Search all doc resources for a query string (case-insensitive).
   Returns a vector of match maps with :library, :namespace, :line, :context."
  [query]
  (let [paths   (ensure-cache)
        pattern (re-pattern (str "(?i)" (java.util.regex.Pattern/quote query)))]
    (->> paths
         (mapcat (fn [path]
                   (when-let [content (some-> (io/resource path) slurp)]
                     (let [{:keys [group artifact file]} (parse-doc-path path)
                           lib-name (str group "/" artifact)
                           ns-name  (when file (str/replace file #"\.md$" ""))
                           lines    (str/split-lines content)]
                       (keep-indexed
                        (fn [idx line]
                          (when (re-find pattern line)
                            {:library   lib-name
                             :namespace ns-name
                             :line      (inc idx)
                             :context   (str/trim line)}))
                        lines)))))
         vec)))

(defn print-doc
  "Print the Markdown doc for a namespace to *out*.
   Convenience wrapper around `show` for REPL use."
  [ns-or-path]
  (if-let [content (show ns-or-path)]
    (println content)
    (println "No documentation found for" ns-or-path)))
