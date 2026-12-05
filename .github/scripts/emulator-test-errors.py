#!/usr/bin/env python3
"""Why an emulator test job failed, where anyone can read it without signing in to GitHub (T-0528).

Job logs need a signed-in GitHub account; a check run's annotations don't (check-runs/<id>/annotations). So when the
emulator tests fail, this prints error annotations, at most 10 (GitHub keeps no more per step):
  - each failed test from the JUnit XML under RESULTS_DIR, with the first lines of its message,
  - each app crash ("FATAL EXCEPTION") in the logcat files there,
  - and when neither shows anything, the lines of the Gradle log around what went wrong.

    emulator-test-errors.py GRADLE_LOG RESULTS_DIR

It only reports: the job has failed already.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

MAX = 10
log, results = sys.argv[1], sys.argv[2]
out = []


def emit(title, text):
    """One annotation. Line breaks are kept: GitHub reads %0A as one."""
    if len(out) >= MAX:
        return
    text = text.strip()[:3000].replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    out.append(f"::error title={title}::{text}")


for path in sorted(glob.glob(os.path.join(results, "**", "*.xml"), recursive=True)):
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError:
        continue
    for case in root.iter("testcase"):
        for bad in case.findall("failure") + case.findall("error"):
            said = ((bad.get("message") or "") + "\n" + (bad.text or "")).strip().splitlines()
            emit("Emulator test failed", f"{case.get('classname', '?')}.{case.get('name', '?')}\n" + "\n".join(said[:12]))

for path in sorted(glob.glob(os.path.join(results, "**", "*logcat*"), recursive=True)):
    try:
        lines = open(path, encoding="utf-8", errors="replace").read().splitlines()
    except OSError:
        continue
    for i, line in enumerate(lines):
        if "FATAL EXCEPTION" in line:
            emit("App crash on the emulator", "\n".join(lines[i:i + 15]))

if not out:
    try:
        lines = open(log, encoding="utf-8", errors="replace").read().splitlines()
    except OSError:
        lines = []
    wanted = re.compile(r"What went wrong|FAILED|INSTALL_FAILED|Exception|error:|Error:|crashed|Test run failed|Instrumentation run failed")
    picked, taken = [], set()
    for i, line in enumerate(lines):
        if wanted.search(line):
            for j in range(i, min(i + 6, len(lines))):
                if j not in taken:
                    taken.add(j)
                    picked.append(lines[j])
        if len(picked) > 80:
            break
    emit("Emulator tests: what Gradle said", "\n".join(picked) or f"No test results, and nothing to report in {log}.")

print("\n".join(out))
