"""Brand account switcher state machine in MusicStore. Offline, isolated state."""

import os
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent

run = subprocess.run([sys.executable, str(HERE / "run_test.py"), "account_switch.qml"],
                     capture_output=True, text=True, check=False,
                     env={**os.environ, "MUSIC_TIMEOUT": "30"})
out = run.stdout + run.stderr
for line in out.splitlines():
    if "PASS " in line or "FAIL " in line:
        print(line)
bad = [x for x in out.splitlines() if any(n in x for n in ("FAIL ", "TypeError", "ReferenceError", "Binding loop"))]
if run.returncode or bad or "DONE" not in out:
    sys.exit(f"account_switch failed ({run.returncode})\n{out[-4000:]}")
passed = out.count("PASS ")
print(f"account_switch OK ({passed} passed)")
