"""Gate semantics, including the failures that CI must not round away or hide."""
import importlib.util
import copy
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("coverage_contract", Path(__file__).parent / "coverage/coverage.py")
coverage = importlib.util.module_from_spec(spec)
spec.loader.exec_module(coverage)


class CoverageContractTest(unittest.TestCase):
    def test_real_git_history_survives_same_commit_manifest_and_later_document_commit(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            def git(*args):
                return subprocess.check_output(["git", *args], cwd=root, text=True, encoding="utf-8", stderr=subprocess.PIPE).strip()
            git("init")
            git("config", "user.name", "Coverage contract fixture")
            git("config", "user.email", "coverage-fixture@example.invalid")
            git("config", "commit.gpgsign", "false")
            source = root / "project/app/src/main/java/Fixture.kt"
            source.parent.mkdir(parents=True)
            source.write_text("original\n", encoding="utf-8")
            def commit(message):
                git("add", ".")
                git("commit", "-m", message)
                return git("rev-parse", "HEAD")
            baseline = commit("baseline")
            source.write_text("first change\n", encoding="utf-8")
            first = commit("first source change")
            manifest = root / "docs/testing/coverage-scope.json"
            manifest.parent.mkdir(parents=True)
            with patch.object(coverage, "ROOT", root), patch.object(coverage, "BASE", baseline), \
                    patch.object(coverage, "MANIFEST", manifest):
                source.write_text("second change\n", encoding="utf-8")
                saved = coverage.expected_scope()
                self.assertEqual([first], saved["files"][0]["source_commits"])
                manifest.write_text(json.dumps(saved), encoding="utf-8")
                writer = commit("source and generated manifest")
                self.assertEqual([first, writer], coverage.validate_scope()["files"][0]["source_commits"])
                (root / "README.md").write_text("unrelated documentation\n", encoding="utf-8")
                commit("docs only")
                coverage.validate_scope()
                saved["files"][0]["source_commits"] = []
                manifest.write_text(json.dumps(saved), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "source attribution"):
                    coverage.validate_scope()
                manifest.write_text(json.dumps(coverage.expected_scope()), encoding="utf-8")
                commit("refresh complete attribution")
                self.assertEqual([first, writer], coverage.validate_scope()["files"][0]["source_commits"])

    def test_cleared_or_invented_source_attribution_is_rejected(self):
        path = "project/app/src/main/java/a/Changed.kt"
        history = ["1" * 40, "2" * 40]
        expected = [{"path": path, "source_commits": history}]
        for broken in ([], history[:1], history[1:], history[::-1], history + [history[0]], ["3" * 40], None):
            with self.subTest(history=broken), self.assertRaisesRegex(ValueError, "source attribution"):
                coverage.validate_attribution([{"path": path, "source_commits": broken}], expected, "4" * 40)

    def test_only_manifest_writers_own_hash_may_be_omitted(self):
        path = "project/app/src/main/java/a/Changed.kt"
        older, writer = "1" * 40, "2" * 40
        expected = [{"path": path, "source_commits": [older, writer]}]
        for history in ([older], [older, writer]):
            coverage.validate_attribution([{"path": path, "source_commits": history}], expected, writer)
        with self.assertRaisesRegex(ValueError, "source attribution"):
            coverage.validate_attribution([{"path": path, "source_commits": []}], expected, writer)

    def test_new_source_can_be_committed_with_its_manifest_without_circular_hash(self):
        writer = "2" * 40
        path = "project/app/src/main/java/a/New.kt"
        coverage.validate_attribution([{"path": path, "source_commits": []}],
                                      [{"path": path, "source_commits": [writer]}], writer)
        coverage.validate_attribution([{"path": path, "source_commits": []}],
                                      [{"path": path, "source_commits": []}], writer)

    def test_scope_gate_enforces_attribution_and_reports_complete_generated_history(self):
        older, writer = "1" * 40, "2" * 40
        expected = {"files": [{"path": "a.kt", "source_commits": [older, writer], "source_sha256": "source"}]}
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            manifest = root / "scope.json"
            with patch.object(coverage, "ROOT", root), patch.object(coverage, "MANIFEST", manifest), \
                    patch.object(coverage, "expected_scope", return_value=expected), \
                    patch.object(coverage, "git", return_value=writer) as git:
                saved = copy.deepcopy(expected)
                saved["files"][0]["source_commits"] = []
                manifest.write_text(json.dumps(saved), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "source attribution"):
                    coverage.validate_scope()
                saved["files"][0]["source_commits"] = [older]
                manifest.write_text(json.dumps(saved), encoding="utf-8")
                self.assertEqual(expected, coverage.validate_scope())
                git.assert_called_with("log", "-1", "--format=%H", "--", "scope.json")
                saved["files"][0]["source_sha256"] = "stale source"
                manifest.write_text(json.dumps(saved), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "stale/incomplete"):
                    coverage.validate_scope()

    def test_threshold_is_exact_and_not_rounded(self):
        self.assertFalse(coverage.fraction(1999, 2500)["passed"])  # 79.96%
        self.assertTrue(coverage.fraction(2000, 2500)["passed"])
        self.assertFalse(coverage.fraction(0, 0)["passed"])

    def test_new_unexecuted_source_stays_in_denominator(self):
        scope = {"files": [{"module": "android", "path": "project/app/src/main/java/a/New.kt",
                            "change": "added", "candidate_line_ranges": [[1, 10]]}]}
        result = coverage.summarize(scope, {"android": {"a/New.kt": {2: False, 4: False}}})
        self.assertEqual((0, 2), (result["android"]["covered"], result["android"]["total"]))
        self.assertEqual([2, 4], result["android"]["files"][0]["uncovered_lines"])

    def test_modified_file_has_cumulative_scope_and_full_context(self):
        scope = {"files": [{"module": "android", "path": "project/app/src/main/java/a/Old.kt",
                            "change": "modified", "candidate_line_ranges": [[4, 5], [9, 9]]}]}
        result = coverage.summarize(scope, {"android": {"a/Old.kt": {2: False, 4: True, 9: False}}})
        self.assertEqual((1, 2), (result["android"]["covered"], result["android"]["total"]))
        self.assertEqual(3, result["android"]["files"][0]["whole_file"]["total"])

    def test_missing_module_and_source_are_errors(self):
        scope = {"files": [{"module": "android", "path": "project/app/src/main/java/a/New.kt",
                            "change": "added", "candidate_line_ranges": [[1, 10]]}]}
        for reports in ({}, {"android": {}}):
            with self.assertRaises(ValueError):
                coverage.summarize(scope, reports)

    def test_zero_or_missing_tests_cannot_pass(self):
        original = coverage.ROOT
        try:
            with tempfile.TemporaryDirectory() as directory:
                coverage.ROOT = Path(directory)
                with self.assertRaises(ValueError):
                    coverage.test_counts(["*.xml"])
                (coverage.ROOT / "zero.xml").write_text('<testsuite tests="0"/>')
                with self.assertRaises(ValueError):
                    coverage.test_counts(["*.xml"])
                (coverage.ROOT / "zero.xml").write_text('<testsuite tests="3" skipped="3"/>')
                with self.assertRaises(ValueError):
                    coverage.test_counts(["*.xml"])
        finally:
            coverage.ROOT = original

    def test_failure_counts_are_preserved(self):
        original = coverage.ROOT
        try:
            with tempfile.TemporaryDirectory() as directory:
                coverage.ROOT = Path(directory)
                (coverage.ROOT / "fail.xml").write_text('<testsuite tests="1" failures="1"/>')
                self.assertEqual(1, coverage.test_counts(["*.xml"])["failures"])
        finally:
            coverage.ROOT = original

    def test_instrumentation_errors_fail_even_when_junit_cases_pass(self):
        original = coverage.ROOT
        try:
            with tempfile.TemporaryDirectory() as directory:
                coverage.ROOT = Path(directory)
                path = coverage.ROOT / 'instrumentation.xml'
                for diagnostic in (
                    'Cannot process instrumented class app/Example. Please supply original non-instrumented classes.',
                    'java.lang.instrument.IllegalClassFormatException: Error while instrumenting app/Example with JaCoCo 0.8.10.',
                ):
                    path.write_text('<testsuite tests="1" failures="0"><testcase name="passes"/>'
                                    f'<system-err>{diagnostic}</system-err></testsuite>')
                    with self.assertRaisesRegex(ValueError, 'instrumentation'):
                        coverage.test_counts(['*.xml'])
                path.write_text('<testsuite tests="1"><testcase name="passes"/>'
                                '<system-err>Unrelated deprecation warning</system-err></testsuite>')
                self.assertEqual(1, coverage.test_counts(['*.xml'])['tests'])
        finally:
            coverage.ROOT = original

    def test_java_kotlin_backend_and_web_entries_are_detected(self):
        self.assertEqual("android", coverage.module("project/app/src/main/java/a/discovery/New.kt"))
        self.assertEqual("android", coverage.module("project/app/src/main/kotlin/New.java"))
        self.assertEqual("backend", coverage.module("services/discovery/discovery/never_imported.py"))
        self.assertEqual("web", coverage.module("services/discovery/static/app.js"))
        self.assertIsNone(coverage.module("project/app/src/test/java/NewTest.kt"))

    def test_runner_scope_and_independent_gate(self):
        path = "demos/beat-runner/public/engine/timing.mjs"
        self.assertEqual("runner", coverage.module(path))
        self.assertEqual("runner", coverage.module("demos/beat-runner/public/app.js"))
        self.assertIsNone(coverage.module("demos/beat-runner/test/app.test.js"))
        self.assertIsNone(coverage.module("demos/beat-runner/model/extract.mjs"))
        scope = {"files": [
            {"module": "web", "path": "services/discovery/static/app.js", "change": "added"},
            {"module": "runner", "path": path, "change": "added"},
        ]}
        reports = {"web": {"static/app.js": {n: True for n in range(1, 101)}}, "runner": {}}
        with self.assertRaisesRegex(ValueError, "Missing/ambiguous production source"):
            coverage.summarize(scope, reports)
        reports["runner"]["public/engine/timing.mjs"] = {1: False}
        result = coverage.summarize(scope, reports)
        self.assertTrue(result["web"]["passed"])
        self.assertFalse(result["runner"]["passed"])
        self.assertEqual(1, result["runner"]["total"])

    def test_node_flat_junit_preserves_cases_and_failures(self):
        original = coverage.ROOT
        try:
            with tempfile.TemporaryDirectory() as directory:
                coverage.ROOT = Path(directory)
                (coverage.ROOT / "node.xml").write_text(
                    '<testsuites><testcase name="pass"/><testcase name="fail"><failure/></testcase>'
                    '<testcase name="error"><error/></testcase><testcase name="skip"><skipped/></testcase></testsuites>')
                self.assertEqual({"tests": 4, "failures": 1, "errors": 1, "skipped": 1},
                                 coverage.test_counts(["*.xml"]))
        finally:
            coverage.ROOT = original

    def test_nested_junit_does_not_double_count_suite_totals(self):
        original = coverage.ROOT
        try:
            with tempfile.TemporaryDirectory() as directory:
                coverage.ROOT = Path(directory)
                (coverage.ROOT / "nested.xml").write_text(
                    '<testsuites><testsuite tests="1"><testsuite tests="1">'
                    '<testcase name="pass"/></testsuite></testsuite></testsuites>')
                self.assertEqual(1, coverage.test_counts(["*.xml"])["tests"])
        finally:
            coverage.ROOT = original

    def test_neither_jvm_nor_device_data_can_replace_the_other(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            unit = root / 'project/app/build/outputs/unit_test_code_coverage/unit.exec'
            device = root / 'project/app/build/outputs/code_coverage/device.ec'
            device.parent.mkdir(parents=True)
            device.write_bytes(b'fixture-device')
            with self.assertRaisesRegex(ValueError, 'JVM'):
                coverage.validate_execution_data(root, 0)
            unit.parent.mkdir(parents=True)
            unit.write_bytes(b'fixture-unit')
            coverage.validate_execution_data(root, 0)
            device.unlink()
            with self.assertRaisesRegex(ValueError, 'Android'):
                coverage.validate_execution_data(root, 0)

    def test_stale_or_empty_execution_data_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            unit = root / 'project/app/build/outputs/unit_test_code_coverage/unit.exec'
            unit.parent.mkdir(parents=True)
            unit.write_bytes(b'')
            with self.assertRaisesRegex(ValueError, 'Empty or stale'):
                coverage.validate_execution_data(root, 0, unit_only=True)
            unit.write_bytes(b'fixture-unit')
            with self.assertRaisesRegex(ValueError, 'Empty or stale'):
                coverage.validate_execution_data(root, unit.stat().st_mtime_ns + 1, unit_only=True)


if __name__ == "__main__":
    unittest.main()
