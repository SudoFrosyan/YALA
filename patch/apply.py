#!/usr/bin/env python3

import shutil
import subprocess
import sys
from pathlib import Path

ENGINE = Path(sys.argv[1])
ANDROID = ENGINE / "UI/Android"
MAIN = ANDROID / "src/main"
PATCHES = Path(__file__).resolve().parent
OURS = PATCHES.parent / "app"
PACKAGE = "java/org/serenityos/ladybird"

KEEP = {"Geolocation.kt", "WebView.kt", "WebViewImplementation.kt", "PageAutofill.kt", "IsolatedHelperService.kt",
        "SystemCertificates.kt", "TimerExecutorService.kt"}

missing = KEEP - {f.name for f in (MAIN / PACKAGE).iterdir()}
if missing:
    sys.exit(f"В движке нет файлов: {sorted(missing)}")
for source in (MAIN / PACKAGE).iterdir():
    if source.name not in KEEP:
        source.unlink()
ct_logs = (MAIN / "res/raw/ct_logs.cnf").read_bytes()
shutil.rmtree(MAIN / "res")
shutil.rmtree(ANDROID / "src/androidTest", ignore_errors=True)
shutil.rmtree(ANDROID / "src/test", ignore_errors=True)

shutil.copytree(OURS / "res", MAIN / "res")
(MAIN / "res/raw").mkdir(exist_ok=True)
(MAIN / "res/raw/ct_logs.cnf").write_bytes(ct_logs)
shutil.copytree(OURS / "java", MAIN / "java", dirs_exist_ok=True)
shutil.copy(OURS / "AndroidManifest.xml", MAIN / "AndroidManifest.xml")
shutil.copy(OURS / "build.gradle.kts", ANDROID / "build.gradle.kts")
shutil.copy(OURS / "settings.gradle.kts", ANDROID / "settings.gradle.kts")
shutil.copy(OURS / "proguard-rules.pro", ANDROID / "proguard-rules.pro")

for patch in sorted(PATCHES.glob("*.patch")):
    subprocess.run(["patch", "-p1", "--fuzz=0", "--no-backup-if-mismatch", "-d", str(ENGINE), "-i", str(patch)], check=True)

print("Оболочка поставлена")
