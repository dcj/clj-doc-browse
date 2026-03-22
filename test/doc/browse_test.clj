(ns doc.browse-test
  (:require [clojure.test :refer [deftest testing is]]
            [doc.browse :as browse]))

(deftest test-libraries
  (let [libs (browse/libraries)]
    (testing "finds test library from test-resources"
      (is (some #(= "com.example/test-lib" (:name %)) libs)))
    (testing "parses frontmatter metadata"
      (let [lib (first (filter #(= "com.example/test-lib" (:name %)) libs))]
        (is (= "1.0.0" (:version lib)))
        (is (= "A test library for doc browsing" (:description lib)))))))

(deftest test-namespaces
  (testing "lists namespaces for a library"
    (let [nses (browse/namespaces "com.example/test-lib")]
      (is (some #(= "example.core" %) nses)))))

(deftest test-show
  (testing "show by namespace name"
    (let [content (browse/show "example.core")]
      (is (some? content))
      (is (clojure.string/includes? content "# example.core"))
      (is (clojure.string/includes? content "greet"))))
  (testing "show by qualified path"
    (let [content (browse/show "com.example/test-lib/example.core")]
      (is (some? content))
      (is (clojure.string/includes? content "greet"))))
  (testing "returns nil for missing namespace"
    (is (nil? (browse/show "no.such.namespace")))))

(deftest test-search
  (testing "finds matching content"
    (let [results (browse/search "greet")]
      (is (seq results))
      (is (some #(= "com.example/test-lib" (:library %)) results)))))
