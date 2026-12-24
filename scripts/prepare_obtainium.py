"""Build and verify a local, signed engineering package set. Never publishes."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
APP = "pl.edu.prz.arcadhd"
SOURCE = "https://github.com/MatPomGit/app-regulation-mobile"
VARIANTS = {
    "core": ("Core", "core", "Podstawowy"),
    "facial": ("Facial", "facial", "Mimika"),
    "bilateral": ("Bilateral", "bilateral", "Dźwięk"),
    "embodiedAr": ("EmbodiedAr", "ar", "Ruch i AR"),
    "eeg": ("Eeg", "eeg", "EEG"),
}
SIGNING_ENV = ("ARC_ADHD_KEYSTORE_PATH", "ARC_ADHD_KEY_ALIAS",
               "ARC_ADHD_STORE_PASSWORD", "ARC_ADHD_KEY_PASSWORD")
DEPENDENCIES = {
    "lib-adapt": "dc1602097b4feaf5f9cf9b103a18013ab787c746",
    "lib-audio": "2d2f9c794ac2393f698ad88ba26a89e7e1d3e6a3",
}


def run(args, cwd=ROOT, env=None, capture=False):
    return subprocess.run(list(map(str, args)), cwd=cwd, env=env, check=True,
                          text=True, stdout=subprocess.PIPE if capture else None).stdout


def fingerprint(value):
    normalized = value.replace(":", "").strip().lower()
    if not re.fullmatch(r"[a-f0-9]{64}", normalized):
        raise ValueError("Expected a SHA-256 certificate fingerprint")
    return normalized


def asset_name(flavor):
    return f"regulation-mobile-{flavor.lower()}.apk"


def obtainium_configs():
    return [
        {"id": f"{APP}.{flavor[1]}", "url": SOURCE, "author": "MatPomGit",
         "name": f"Regulation Mobile: {flavor[2]}",
         "additionalSettings": json.dumps({"includePrereleases": True,
                         "apkFilterRegEx": "^" + re.escape(asset_name(key)) + "$"})}
        for key, flavor in VARIANTS.items()
    ]


def verify_apk(badging, signing, flavor, code, name, cert):
    package = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'",
                        badging, re.M)
    expected = (f"{APP}.{VARIANTS[flavor][1]}", str(code), f"{name}-{VARIANTS[flavor][1]}")
    if not package or package.groups() != expected:
        raise ValueError(f"{flavor}: wrong package or version")
    if "application-debuggable" in badging or not re.search(r"^sdkVersion:'26'$", badging, re.M):
        raise ValueError(f"{flavor}: debug APK or unexpected minimum SDK")
    if not re.search(r"^targetSdkVersion:'37'$", badging, re.M):
        raise ValueError(f"{flavor}: unexpected target SDK")
    signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9:]+)$", signing, re.M)
    if len(signers) != 1 or fingerprint(signers[0]) != cert:
        raise ValueError(f"{flavor}: certificate mismatch")


def clean_sha(path):
    if run(["git", "status", "--porcelain"], path, capture=True).strip():
        raise ValueError(f"Clean checkout required: {path.name}")
    return run(["git", "rev-parse", "HEAD"], path, capture=True).strip()


def engineering_tasks():
    """Use the same debug JVM/lint gates and research assemblies as Android CI."""
    checks = [task for flavor in VARIANTS.values() for task in (
        f":app:test{flavor[0]}DebugUnitTest", f":app:lint{flavor[0]}Debug")]
    packages = [f":app:assemble{flavor[0]}ResearchRelease" for flavor in VARIANTS.values()]
    return checks, packages


def build(args):
    cert = fingerprint(args.certificate_sha256)
    if not 1 <= args.version_code <= 2100000000:
        raise ValueError("Invalid Android versionCode")
    base = json.loads((ROOT / "config/component.json").read_text())["version"]
    if not re.fullmatch(re.escape(base) + r"-rc\.[1-9][0-9]*", args.version_name):
        raise ValueError(f"Use an engineering prerelease version {base}-rc.N")
    if any(not os.environ.get(key) for key in SIGNING_ENV):
        raise ValueError("All four ARC_ADHD signing environment variables are required")
    if not Path(os.environ[SIGNING_ENV[0]]).is_file():
        raise ValueError("Signing keystore does not exist")
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk or not (Path(sdk) / "platforms/android-37.0/android.jar").is_file():
        raise ValueError("Install Android SDK Platform 37.0 first")
    tools = Path(args.build_tools).resolve()
    for executable in ("aapt", "apksigner"):
        if not (tools / executable).is_file():
            raise ValueError(f"Missing SDK tool: {executable}")
    sha = clean_sha(ROOT)
    out = Path(args.output).resolve()
    if out.exists():
        raise ValueError("Output directory already exists; choose a fresh directory")
    if out.is_relative_to(ROOT) and not out.is_relative_to(ROOT / "dist"):
        raise ValueError("Output must be outside the repository or under ignored dist/")
    env = dict(os.environ, ARC_ADHD_VERSION_CODE=str(args.version_code),
               ARC_ADHD_VERSION_NAME=args.version_name)
    env[SIGNING_ENV[0]] = str(Path(env[SIGNING_ENV[0]]).resolve())
    # Dependency builds never receive signing credentials.
    dependency_env = {key: value for key, value in env.items() if key not in SIGNING_ENV}
    for dep, revision in DEPENDENCIES.items():
        path = ROOT / "android/.dependencies" / dep
        if not path.exists():
            path.parent.mkdir(parents=True, exist_ok=True)
            run(["git", "clone", f"https://github.com/MatPomGit/{dep}.git", path], env=dependency_env)
            run(["git", "checkout", "--detach", revision], path, env=dependency_env)
        if clean_sha(path) != revision:
            raise ValueError(f"Wrong pinned checkout: {dep}")
        run(["gradle", "--no-daemon", "test", "publishMavenJavaPublicationToBuildRepository"],
            path, env=dependency_env)
    run([sys.executable, "scripts/generate_kotlin_session_graph.py", "--check"], env=dependency_env)
    checks, packages = engineering_tasks()
    run(["gradle", "--no-daemon", ":app:clean", *checks], ROOT / "android", env=dependency_env)
    run(["gradle", "--no-daemon", *packages], ROOT / "android", env=env)
    if clean_sha(ROOT) != sha:
        raise ValueError("Source changed during build")
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".regulation-", dir=out.parent) as temp:
        stage = Path(temp)
        assets = []
        for flavor in VARIANTS:
            folder = ROOT / "android/app/build/outputs/apk" / flavor / "researchRelease"
            apks = list(folder.glob("*.apk"))
            if len(apks) != 1:
                raise ValueError(f"{flavor}: expected one universal APK")
            apk = apks[0]
            badging = run([tools / "aapt", "dump", "badging", apk], capture=True)
            signing = run([tools / "apksigner", "verify", "--verbose", "--print-certs", apk], capture=True)
            verify_apk(badging, signing, flavor, args.version_code, args.version_name, cert)
            target = stage / asset_name(flavor)
            shutil.copyfile(apk, target)
            assets.append({"name": target.name, "application_id": f"{APP}.{VARIANTS[flavor][1]}",
                           "bytes": target.stat().st_size,
                           "sha256": hashlib.sha256(target.read_bytes()).hexdigest()})
        evidence = {"source_sha": sha, "dependencies": DEPENDENCIES, "version_name": args.version_name,
                    "version_code": args.version_code, "certificate_sha256": cert,
                    "participant_ready": False, "device_validation": "NOT_RUN",
                    "publication_status": "HOLD", "assets": assets}
        (stage / "BUILD_INFO.json").write_text(json.dumps(evidence, indent=2) + "\n")
        (stage / "SHA256SUMS.txt").write_text("".join(f"{a['sha256']}  {a['name']}\n" for a in assets))
        (stage / "obtainium.json").write_text(json.dumps(obtainium_configs(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        if sum(p.stat().st_size for p in stage.iterdir()) > 100 * 1024 * 1024:
            raise ValueError("Package set exceeds the 100 MiB storage budget")
        # No partial distribution set is exposed on failure.
        stage.rename(out)
    print(f"Verified five local APKs: {out}. Publication HOLD; device review required.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--certificate-sha256", required=True)
    parser.add_argument("--build-tools", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    try:
        build(args)
    except (ValueError, OSError, subprocess.CalledProcessError) as exc:
        # Never print command environments, signing material or captured output.
        print(f"ERROR: {type(exc).__name__}: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
