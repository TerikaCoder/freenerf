import shutil
import subprocess
import tempfile
from pathlib import Path

import pytest

from freenerf.agents.skills import active_skill_instructions
from freenerf.tools.git import Git


def test_skills_load_only_relevant_workflows():
    selected = active_skill_instructions("Please fix the UI")

    assert "## code-changes:" in selected
    assert "## interface-design:" in selected
    assert "image-output" not in selected
    assert len(selected.split("## ")) <= 3


def test_skill_format_and_image_intent():
    selected = active_skill_instructions("Generate an image for my app")

    assert "## image-output:" in selected


def test_location_question_loads_narrow_search_guidance():
    selected = active_skill_instructions("Where is this setting stored?")

    assert "## request-understanding:" in selected
    assert "Search narrowly" in selected


@pytest.mark.skipif(shutil.which("git") is None, reason="git is unavailable")
def test_workspace_diff_includes_tracked_and_untracked_changes(tmp_path):
    def git(*args):
        subprocess.run(["git", *args], cwd=tmp_path, check=True, capture_output=True)

    git("init", "-q")
    git("config", "user.email", "test@example.com")
    git("config", "user.name", "Test")
    tracked = tmp_path / "tracked.txt"
    tracked.write_text("before\n")
    git("add", "tracked.txt")
    git("commit", "-qm", "initial")
    tracked.write_text("after\n")
    (tmp_path / "new.txt").write_text("new content\n")

    diff = Git(tmp_path).workspace_diff()

    assert "tracked.txt" in diff
    assert "-before" in diff and "+after" in diff
    assert "new.txt" in diff and "+new content" in diff


def test_workspace_diff_rejects_non_repository(tmp_path):
    tool = Git(tmp_path)
    tool.capture_fallback_baseline()
    assert tool.workspace_diff().startswith("No workspace changes")


def test_workspace_diff_compares_local_directory_snapshot(tmp_path):
    tracked = tmp_path / "changed.txt"
    deleted = tmp_path / "deleted.txt"
    tracked.write_text("before\n")
    deleted.write_text("remove me\n")
    tool = Git(tmp_path)
    tool.capture_fallback_baseline()

    tracked.write_text("after\n")
    (tmp_path / "added.txt").write_text("new file\n")
    deleted.unlink()

    diff = tool.workspace_diff()

    assert "Filesystem snapshot diff (not a Git repository)" in diff
    assert "-before" in diff and "+after" in diff
    assert "added.txt" in diff and "+new file" in diff
    assert "deleted.txt" in diff and "-remove me" in diff


def test_workspace_diff_marks_empty_and_binary_file_changes(tmp_path):
    binary = tmp_path / "image.bin"
    binary.write_bytes(b"\x00before")
    tool = Git(tmp_path)
    tool.capture_fallback_baseline()

    binary.write_bytes(b"\x00after")
    (tmp_path / "empty.txt").write_bytes(b"")

    diff = tool.workspace_diff()

    assert "Binary file changed: image.bin" in diff
    assert "File changed (empty file): empty.txt" in diff


def test_local_workspace_diff_output_is_capped(tmp_path):
    changed = tmp_path / "changed.txt"
    changed.write_text("before\n")
    tool = Git(tmp_path)
    tool.capture_fallback_baseline()
    changed.write_text("changed line\n" * 10_000)

    diff = tool.workspace_diff()

    assert len(diff) <= 40_000
    assert diff.endswith("[diff truncated]")


@pytest.mark.skipif(shutil.which("git") is None, reason="git is unavailable")
def test_workspace_diff_output_is_capped(tmp_path):
    def git(*args):
        subprocess.run(["git", *args], cwd=tmp_path, check=True, capture_output=True)

    git("init", "-q")
    git("config", "user.email", "test@example.com")
    git("config", "user.name", "Test")
    tracked = tmp_path / "large.txt"
    tracked.write_text("before\n")
    git("add", "large.txt")
    git("commit", "-qm", "initial")
    tracked.write_text("changed line\n" * 10_000)

    diff = Git(tmp_path).workspace_diff()

    assert len(diff) <= 40_000
    assert diff.endswith("[diff truncated]")


@pytest.mark.skipif(shutil.which("git") is None, reason="git is unavailable")
def test_workspace_diff_skips_untracked_symlink_files(tmp_path):
    subprocess.run(["git", "init", "-q"], cwd=tmp_path, check=True)
    with tempfile.TemporaryDirectory() as external:
        secret = Path(external, "secret.txt")
        secret.write_text("outside workspace secret\n")
        link = tmp_path / "linked.txt"
        try:
            link.symlink_to(secret)
        except OSError as exc:
            pytest.skip(f"symlinks are unavailable: {exc}")

        diff = Git(tmp_path).workspace_diff()

        assert "secret.txt" not in diff
        assert "outside workspace secret" not in diff
