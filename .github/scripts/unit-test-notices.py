#!/usr/bin/env python3
"""Unit test results that anyone can read, without signing in to GitHub (T-0436).

Job logs and artifacts need a signed-in GitHub account. Annotations on a check run don't: GitHub's public API lists
them (check-runs/<id>/annotations). So this prints one notice per test class and one with the totals.

    unit-test-notices.py RESULTS_DIR TEST_SOURCES_DIR           notices only; never fails
    unit-test-notices.py RESULTS_DIR TEST_SOURCES_DIR --gate    fails if no test class is found, or one didn't run, ran
                                                                 nothing or skipped a test, or if any test failed

GitHub keeps at most 10 notices per step, so past 9 classes the rest are named in the totals notice.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

results, sources = sys.argv[1], sys.argv[2]
gate = "--gate" in sys.argv[3:]


def expected_classes():
    """Every class in the test sources that has a @Test, by its full name (package.Class), as JUnit names them."""
    names = set()
    for path in glob.glob(os.path.join(sources, "**", "*.kt"), recursive=True):
        with open(path, encoding="utf-8") as f:
            text = f.read()
        if "@Test" not in text:
            continue
        pkg = re.search(r"^package\s+([\w.]+)", text, re.M)
        # public, internal or open classes, with or without those words. Abstract, private and data classes are left
        # out on purpose: JUnit only runs a concrete public class with a constructor that takes nothing (an abstract
        # one's tests run in its subclasses), and a data class in the tests is test data.
        for cls in re.findall(r"^(?:(?:public|internal|open)\s+)*class\s+(\w+)", text, re.M):
            names.add((pkg.group(1) + "." if pkg else "") + cls)
    return names


def results_by_class():
    """name -> (run, failed, skipped), from Gradle's JUnit XML files."""
    out = {}
    for path in sorted(glob.glob(os.path.join(results, "TEST-*.xml"))):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError:
            continue
        for suite in ([root] if root.tag == "testsuite" else root.findall("testsuite")):
            count = lambda k: int(suite.get(k) or 0)
            out[suite.get("name", os.path.basename(path))] = (count("tests"), count("failures") + count("errors"), count("skipped"))
    return out


seen = results_by_class()

if gate:
    problems = []
    expected = expected_classes()
    if not expected:
        problems.append(f"no test classes found in {sources}: nothing was checked")
    for name in sorted(expected):
        if name not in seen:
            problems.append(f"{name} has no results: it did not run")
        else:
            run, failed, skipped = seen[name]
            if run == 0:
                problems.append(f"{name} ran no tests")
            if skipped:
                problems.append(f"{name} skipped {skipped} test(s)")
    # A failed test fails the build in any class with results, also one not expected above (a nested class, say).
    for name in sorted(seen):
        if seen[name][1]:
            problems.append(f"{name} has {seen[name][1]} failing test(s)")
    for p in problems:
        print(f"::error title=Unit tests::{p}")
    print(f"Checked {len(expected)} test classes: {len(problems)} problem(s).")
    sys.exit(1 if problems else 0)

if not seen:
    print("::warning title=Unit tests::No unit test results were found, so no tests ran.")
    sys.exit(0)
names = sorted(seen)
short = lambda n: n.rsplit(".", 1)[-1]
for name in names[:9]:
    run, failed, skipped = seen[name]
    print(f"::notice title=Unit tests::{short(name)}: {run} run, {failed} failed, {skipped} skipped")
total = [sum(v[i] for v in seen.values()) for i in range(3)]
more = ""
if len(names) > 9:
    more = "; also " + ", ".join(f"{short(n)} {seen[n][0]}/{seen[n][1]}/{seen[n][2]}" for n in names[9:]) + " (run/failed/skipped)"
print(f"::notice title=Unit tests::Total: {len(names)} classes, {total[0]} run, {total[1]} failed, {total[2]} skipped{more}")
