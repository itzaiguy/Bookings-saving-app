"""Run the native tests against the signed APK's resources on Robolectric."""
import concurrent.futures
import hashlib
import os
from pathlib import Path
import subprocess
import zipfile

root = Path(__file__).resolve().parent
os.chdir(root)
build = root / "build"
apk = build / "Palmstay.apk"
if not apk.is_file():
    raise SystemExit("Run android/build.sh first.")
sdk = Path(os.environ.get("ANDROID_JAR") or
           Path(os.environ["ANDROID_HOME"]) / "platforms/android-36/android.jar")
cache = build / "test-libs"
cache.mkdir(exist_ok=True)
classes = build / "test-classes"
config = classes / "com/android/tools/test_config.properties"
config.parent.mkdir(parents=True, exist_ok=True)
config.write_text(f"android_resource_apk={apk}\n"
                  f"android_merged_manifest={root}/AndroidManifest.xml\n"
                  "android_custom_package=com.itzaiguy.palmstay\n")


def get_lib(entry):
    digest, url = entry.split()
    file = cache / url.rsplit("/", 1)[1]
    if not file.exists():
        subprocess.run(["curl", "-fsSL", "--retry", "2", url, "-o", file], check=True)
    with file.open("rb") as fp:
        if hashlib.file_digest(fp, "sha256").hexdigest() != digest:
            raise ValueError(f"Invalid checksum for {file}. Remove the cached file and retry.")
    if file.suffix == ".aar":
        dest = file.with_suffix(".jar")
        with zipfile.ZipFile(file) as archive:
            dest.write_bytes(archive.read("classes.jar"))
        return dest
    return file


with concurrent.futures.ThreadPoolExecutor(5) as pool:
    deps = list(pool.map(get_lib, (root / "tests/dependencies.lock").read_text().splitlines()))
classpath = os.pathsep.join(map(str, [classes, *deps]))
subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-proc:none",
                "-cp", str(sdk) + os.pathsep + classpath, "-d", classes,
                *root.glob("src/*.java"), *root.glob("tests/*.java")], check=True)
subprocess.run(["java", "-Drobolectric.offline=true", f"-Drobolectric.dependency.dir={cache}",
                "-cp", classpath, "org.junit.runner.JUnitCore",
                "com.itzaiguy.palmstay.DataTest", "com.itzaiguy.palmstay.UiTest"], check=True)
