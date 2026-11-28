#!/usr/bin/env python3
"""Makes the shop's release copy of the project, in a NEW folder. It never changes the working project.

    python3 tools/make-release-copy.py                       (from the project folder; writes ../Lunavera-Coffee-release)
    python3 tools/make-release-copy.py --out /some/folder    (the folder must not exist yet, or add --force)
    python3 tools/make-release-copy.py --drop SECURITY.md --keep CHANGELOG.md --image-tools

What stays: src/main, mvnw, mvnw.cmd, .mvn, LICENSE, THIRD-PARTY-NOTICES.md, database.properties.example, a short README.md,
scripts/Sign-Windows.ps1, and the guides in DOC_KEEP below. A pom.xml without tests, JaCoCo, PIT and SpotBugs is written (the profile
"modular-image" stays). What goes: src/test, tools, the notes (TODO, COMPLETE, progress, history), the CI files and the rest.

The tests read the notes, so the release copy has no tests: keep the full project (a zip or a git tag) as the archive and run
./mvnw -B clean verify THERE. UNTESTED with Maven (the machine that wrote this had none): in the new folder, run
./mvnw -B clean package once before the copy is handed on.
"""
import argparse
import re
import shutil
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

ALWAYS = ["src/main", "mvnw", "mvnw.cmd", ".mvn", "LICENSE", "THIRD-PARTY-NOTICES.md", "database.properties.example",
          ".gitignore", ".gitattributes", "scripts/Sign-Windows.ps1"]
# the "to decide" list of the notes: the ones about backup, restore, packaging, signing and personal data stay by default
DOC_KEEP = ["SECURITY.md", "docs/DATABASE.md", "docs/PACKAGING.md", "docs/PERSONAL_DATA.md", "docs/RELEASE.md", "docs/SIGNING.md"]
DOC_OPTIONAL = ["CHANGELOG.md"]
IMAGE_TOOLS = ["tools/ModuleCheck.java", "tools/ImageCheck.java"]  # what docs/PACKAGING.md says to run around the modular-image profile

README = """# Lunavera Coffee

A desktop coffee-shop point of sale (JavaFX 21; MariaDB/MySQL by default, SQLite as an option). The screens are in Vietnamese and English.

This is the release copy of the project: the program and what the shop needs to run, back up and package it. The development notes and the
tests are kept in the full project archive.

## Run it

```
./mvnw javafx:run      # on Windows: mvnw.cmd javafx:run   (JDK 21 is needed; the wrapper brings Maven)
./mvnw -B clean package
```

Use another data folder with the environment variable `LUNAVERA_DATA_DIR`. On a new database the program asks for the first owner account.
To use MariaDB, copy `database.properties.example` to `database.properties` in the data folder and fill it in (see `docs/DATABASE.md`).

## Guides

- Cashier and owner guides, in the program's Help buttons: `src/main/resources/help/`.
- Backup, restore and release steps: `docs/RELEASE.md`; the database: `docs/DATABASE.md`; building the Windows folder: `docs/PACKAGING.md`;
  signing: `docs/SIGNING.md`; personal data: `docs/PERSONAL_DATA.md`.

## Licence

See `LICENSE` and `THIRD-PARTY-NOTICES.md`.
"""


def remove_block(text, marker, open_tag, close_tag, with_comment=True):
    """Removes the element that holds `marker`: from the open tag before it to the close tag after it (and a comment just above it)."""
    at = text.find(marker)
    if at < 0:
        return text, False
    start = text.rfind(open_tag, 0, at)
    end = text.find(close_tag, at) + len(close_tag)
    if with_comment:
        before = text[:start].rstrip()
        if before.endswith("-->"):
            start = before.rfind("<!--")
    line_start = text.rfind("\n", 0, start) + 1
    if text[line_start:start].strip() == "":
        start = line_start
    if text[end:end + 1] == "\n":
        end += 1
    return text[:start] + text[end:], True


def release_pom(text):
    # properties: tests, JaCoCo and the coverage floors go
    m = re.search(r"<properties>(.*?)</properties>", text, re.S)
    tokens = re.findall(r"<!--.*?-->|<[\w.\-]+>.*?</[\w.\-]+>|<[\w.\-]+/>", m.group(1), re.S)
    drop_el = re.compile(r"^<(test\.locale\.\w+|argLine|coverage\.min\.\w+)>")
    drop_comment = re.compile(r"locale|JaCoCo|argLine|coverage", re.I)
    keep = [t for t in tokens if not (drop_el.match(t) or (t.startswith("<!--") and drop_comment.search(t)))]
    text = text[:m.start(1)] + "\n" + "".join("        " + t + "\n" for t in keep) + "    " + text[m.end(1):]
    # the test dependency
    text, _ = remove_block(text, "<groupId>junit</groupId>", "<dependency>", "</dependency>")
    # profiles that only serve development
    for profile in ("bugs", "pit", "pit-first", "pit-db"):
        text, _ = remove_block(text, "<id>%s</id>" % profile, "<profile>", "</profile>")
    # JaCoCo, and the test compile execution
    text, _ = remove_block(text, "<artifactId>jacoco-maven-plugin</artifactId>", "<plugin>", "</plugin>")
    text, _ = remove_block(text, "<id>testCompile</id>", "<execution>", "</execution>", with_comment=False)
    # surefire stays pinned (the notes ask for an explicit version of every plugin) but has nothing to run
    at = text.find("<artifactId>maven-surefire-plugin</artifactId>")
    if at >= 0:
        version = re.search(r"<version>(.*?)</version>", text[at:]).group(1)
        text, _ = remove_block(text, "<artifactId>maven-surefire-plugin</artifactId>", "<plugin>", "</plugin>")
        pinned = ("                <plugin>\n                    <groupId>org.apache.maven.plugins</groupId>\n"
                  "                    <artifactId>maven-surefire-plugin</artifactId>\n                    <version>%s</version>\n"
                  "                    <configuration>\n                        <skipTests>true</skipTests>\n"
                  "                    </configuration>\n                </plugin>\n" % version)
        # into pluginManagement: the version stays pinned and there is nothing to run
        text = text.replace("        <pluginManagement>\n            <plugins>\n", "        <pluginManagement>\n            <plugins>\n" + pinned, 1)
    return text


def check_pom(text):
    ET.fromstring(text)  # well-formed
    left = [w for w in ("jacoco", "pitest", "spotbugs", "<artifactId>junit", "coverage.min", "@{argLine}", "javafx-media") if w in text]
    if left:
        raise SystemExit("The release pom still mentions: %s" % left)


def size_of(path):
    return sum(f.stat().st_size for f in path.rglob("*") if f.is_file())


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--out", default=str(ROOT.parent / "Lunavera-Coffee-release"))
    ap.add_argument("--force", action="store_true", help="replace the output folder if it exists")
    ap.add_argument("--keep", action="append", default=[], help="an optional file to keep (CHANGELOG.md)")
    ap.add_argument("--drop", action="append", default=[], help="a guide to leave out (SECURITY.md, docs/SIGNING.md ...)")
    ap.add_argument("--image-tools", action="store_true", help="keep tools/ModuleCheck.java and tools/ImageCheck.java")
    args = ap.parse_args()

    out = Path(args.out).resolve()
    if out == ROOT or ROOT in out.parents:
        sys.exit("The output folder must be outside the working project.")
    if out.exists():
        if not args.force:
            sys.exit("%s exists: pick another folder or add --force." % out)
        shutil.rmtree(out)

    wanted = list(ALWAYS) + [d for d in DOC_KEEP if d not in args.drop] + [k for k in args.keep if k in DOC_OPTIONAL]
    if args.image_tools:
        wanted += IMAGE_TOOLS
    for rel in wanted:
        src = ROOT / rel
        if not src.exists():
            print("  (not there, skipped) " + rel)
            continue
        dst = out / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        if src.is_dir():
            shutil.copytree(src, dst)
        else:
            shutil.copy2(src, dst)
    (out / "README.md").write_text(README, encoding="utf-8")
    pom = release_pom((ROOT / "pom.xml").read_text(encoding="utf-8"))
    check_pom(pom)
    (out / "pom.xml").write_text(pom, encoding="utf-8")

    print("Release copy: %s" % out)
    print("  working project: %.1f MB   release copy: %.1f MB" % (size_of(ROOT) / 1e6, size_of(out) / 1e6))
    print("  Next: cd there and run ./mvnw -B clean package (not tried by this script), then docs/RELEASE.md.")
    print("  Guides copied from the project still name files that are not in this copy (the notes, tools/): read them with that in mind.")


if __name__ == "__main__":
    main()
