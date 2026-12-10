"""Prepare a release from the verified APK metadata and checked-in release entries."""

import json
import os
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import quote

from showcase import render_showcase


OUTPUT = Path("dist")
METADATA = Path("app/build/outputs/apk/release/output-metadata.json")
VERSION = re.compile(r"\d+\.\d+\.\d+(?:-beta\.[1-9]\d*)?")
TAG = re.compile(r"v(\d+\.\d+\.\d+(?:-beta\.[1-9]\d*)?)\+([1-9]\d*)")
SECTIONS = {
    "new": "What's New",
    "improvements": "Improvements",
    "fixes": "Fixes",
    "dependencies": "Dependency Updates",
}


def previous_tag(releases, head, channel, current_tag):
    releases = [release for release in releases if not release["draft"]]
    if any(release["tag_name"] == current_tag for release in releases):
        if os.environ["RELEASE_MODE"] == "publish":
            raise ValueError(f"{current_tag} is already published.")
    code = int(current_tag.rsplit("+", 1)[1])
    published = [match for release in releases if (match := TAG.fullmatch(release["tag_name"]))]
    if os.environ["RELEASE_MODE"] == "publish" and any(int(match[2]) >= code for match in published):
        raise ValueError("The version code must be greater than all published version codes.")
    for match in sorted(published, key=lambda entry: int(entry[2]), reverse=True):
        tag = match[0]
        if int(match[2]) >= code or (channel == "stable" and "-beta." in match[1]):
            continue
        if subprocess.run(["git", "merge-base", "--is-ancestor", f"refs/tags/{tag}", head],
                          check=False).returncode == 0:
            return tag
    raise ValueError("No previous release tag is an ancestor of the build commit.")


def load_entries(version, base, head, mode):
    path = Path(".github/release/notes") / f"{version}.json"
    if path.is_file():
        data = json.loads(path.read_text(encoding="utf-8"))
        if not isinstance(data.get("summary"), str) or not data["summary"].strip():
            raise ValueError(f"{path} needs a release summary.")
        if not any(data.get(key) for key in SECTIONS):
            raise ValueError(f"{path} needs at least one release entry.")
        return data
    if mode == "publish":
        raise ValueError(f"Add release entries in {path} before publishing.")
    commits = subprocess.check_output(
        ["git", "log", "--no-merges", "--format=%s", f"refs/tags/{base}..{head}"], text=True, encoding="utf-8",
    ).splitlines()
    return {
        "summary": "**Preview.** Add release entries before publishing.",
        "improvements": [{"title": "Changes since the previous release", "detail": "\n".join(commits)}],
    }


def main():
    version_info, = json.loads(METADATA.read_text(encoding="utf-8"))["elements"]
    version = version_info["versionName"]
    code = version_info["versionCode"]
    channel = os.environ["RELEASE_CHANNEL"]
    mode = os.environ["RELEASE_MODE"]
    if not VERSION.fullmatch(version) or type(code) is not int or code < 1:
        raise ValueError("Use MAJOR.MINOR.PATCH or MAJOR.MINOR.PATCH-beta.N and a positive version code.")
    if channel != ("beta" if "-beta." in version else "stable"):
        raise ValueError(f"{version} does not match the selected {channel} channel.")
    tag = f"v{version}+{code}"
    head = os.environ["GITHUB_SHA"]
    repository = f"https://github.com/{os.environ['GITHUB_REPOSITORY']}"
    releases = [release for page in json.loads(Path(sys.argv[1]).read_text(encoding="utf-8")) for release in page]
    base = previous_tag(releases, head, channel, tag)
    data = load_entries(version, base, head, mode)
    showcase = f"Visual-Showcase-SMusic-v{version}.png"
    apk = f"SMusic-v{version}.apk"
    size = (OUTPUT / apk).stat().st_size / 1024**2
    title = f"SMusic v{version.replace('-beta.', ' Beta ')}"
    if data.get("subtitle"):
        title += f" — {data['subtitle']}"
    release_assets = f"{repository}/releases/download/{quote(tag, safe='')}"
    blocks = [data["summary"], f"![{title} showcase]({release_assets}/{showcase})"]
    for key, heading in SECTIONS.items():
        if entries := data.get(key):
            bullets = [f"- **{entry['title']}** — {entry['detail'].replace(chr(10), chr(10) + '  ')}"
                       for entry in entries]
            blocks.append(f"### {heading}\n\n" + "\n".join(bullets))
    download = f"### Download\n\n**[{apk}]({release_assets}/{apk})** · {size:.1f} MiB · Version code **{code}**"
    if channel == "beta":
        download += "\n\nTo receive future betas in the app, open **Check for updates** and enable **Beta Updates**."
    blocks += [download, f"[Full changelog]({repository}/compare/{quote(base, safe='')}...{quote(tag, safe='')})"]
    render_showcase(version, OUTPUT / showcase)
    (OUTPUT / "TITLE.txt").write_text(title + "\n", encoding="utf-8")
    (OUTPUT / "RELEASE_NOTES.md").write_text("\n\n".join(blocks) + "\n", encoding="utf-8")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as outputs:
        outputs.write(f"tag={tag}\n")


if __name__ == "__main__":
    main()
