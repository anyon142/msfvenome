#!/usr/bin/env python3
"""
MSFVENOME v19.0 CLI-Anything Wrapper
Provides agent-native JSON/REPL control over MSFVENOME Local Portal,
Threat Intel checks, and Android ADB/Shizuku status.
"""
import argparse
import json
import subprocess
import urllib.request


def cmd_status(args):
    out = {"app": "com.agy.devhub", "version": "19.0", "portal_port": 47832}
    try:
        with urllib.request.urlopen("http://127.0.0.1:47832/home", timeout=2) as r:
            out["portal_reachable"] = (r.status == 200)
    except Exception as e:
        out["portal_reachable"] = False
        out["portal_error"] = str(e)
    print(json.dumps(out, indent=2))


def cmd_launch(args):
    res = subprocess.run(
        ["rish", "-c", "am start -n com.agy.devhub/.MainActivity"],
        capture_output=True, text=True
    )
    print(json.dumps({"ok": res.returncode == 0, "output": res.stdout.strip()}))


def main():
    p = argparse.ArgumentParser(prog="msfvenome-cli", description="MSFVENOME v19.0 Agent CLI")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("status", help="Check LocalPortalServer & app status").set_defaults(func=cmd_status)
    sub.add_parser("launch", help="Launch MSFVENOME on Android via Shizuku").set_defaults(func=cmd_launch)
    args = p.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
