#!/usr/bin/env bash
# Runs once after the container is created.
set -euo pipefail

# A fresh named volume is mounted root-owned.
sudo chown "$(id -u):$(id -g)" .venv

if git rev-parse --git-dir > /dev/null 2>&1; then
  task setup
else
  # A linked git worktree: its .git file points at the main checkout's git directory,
  # which lies outside the workspace mount. There is no repository to install hooks
  # into, and git itself does not work in here — but the build and the docs do.
  echo "No git repository visible in the container (linked worktree?):" \
       "skipping the git hooks, run git on the host." >&2
  task setup:docs
fi
