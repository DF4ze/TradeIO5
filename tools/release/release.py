#!/usr/bin/env python3
"""Version automatique (lancé par les opérations recette / deploy du playbook gateway).

prepare : depuis le dernier tag v*, au moins un commit `feat:` => MINEUR, sinon CORRECTIF ;
          bump du pom.xml + commit + push, puis note le candidat dans .git/RELEASE_CANDIDATE.
tag     : après un deploy OK, pose et pousse le tag vX.Y.Z sur le commit candidat.
MAJEUR : modifier le pom.xml à la main (une version déjà supérieure à la cible est conservée).
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
POM = ROOT / "pom.xml"
CANDIDATE = ROOT / ".git" / "RELEASE_CANDIDATE"
VERSION_RE = re.compile(r"(<artifactId>TradeIO5</artifactId>\s*<version>)([^<]+)(</version>)")
FEAT_RE = re.compile(r"^feat(\([^)]*\))?!?:")
BASELINE = "5.1.1"  # référence tant qu'aucun tag v* n'existe (évite un double bump avant le premier deploy)


def git(*args):
    res = subprocess.run(["git", "-C", str(ROOT), *args], capture_output=True, text=True, encoding="utf-8")
    if res.returncode:
        sys.exit(f"git {' '.join(args)} : {res.stderr.strip()}")
    return res.stdout.strip()


def parse(version):
    return tuple(int(p) for p in version.split("."))


def pom_version():
    return VERSION_RE.search(POM.read_bytes().decode("utf-8")).group(2)


def next_version(base, subjects):
    major, minor, patch = parse(base)
    if any(FEAT_RE.match(s) for s in subjects):
        return f"{major}.{minor + 1}.0"
    return f"{major}.{minor}.{patch + 1}"


def prepare():
    if git("rev-parse", "--abbrev-ref", "HEAD") != "master":
        sys.exit("release : branche master requise")
    if git("status", "--porcelain"):
        sys.exit("release : code non commité => commit d'abord")
    tags = git("tag", "--list", "v*", "--sort=-v:refname").splitlines()
    current = pom_version()
    base = tags[0][1:] if tags else BASELINE
    subjects = git("log", "--format=%s", f"{tags[0]}..HEAD" if tags else "HEAD").splitlines()
    if subjects:
        target = next_version(base, subjects)
        if parse(target) > parse(current):
            text = POM.read_bytes().decode("utf-8")
            POM.write_bytes(VERSION_RE.sub(rf"\g<1>{target}\g<3>", text, count=1).encode("utf-8"))
            git("add", "pom.xml")
            git("commit", "-q", "-m", f"release: v{target}")
            git("push", "-q", "origin", "master")
            current = target
    CANDIDATE.write_text(f"{current} {git('rev-parse', 'HEAD')}\n", encoding="utf-8")
    print(f"Version : v{current}")


def tag():
    if not CANDIDATE.exists():
        sys.exit("release : aucun candidat (.git/RELEASE_CANDIDATE), tag à poser à la main")
    version, commit = CANDIDATE.read_text(encoding="utf-8").split()
    name = f"v{version}"
    if git("tag", "--list", name):
        if git("rev-list", "-n", "1", name) != commit:
            sys.exit(f"release : le tag {name} existe déjà sur un autre commit")
    else:
        git("tag", name, commit)
    git("push", "-q", "origin", name)
    print(f"Tag {name} posé")


if __name__ == "__main__":
    {"prepare": prepare, "tag": tag}[sys.argv[1]]()
