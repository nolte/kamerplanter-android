#!/usr/bin/env bash
# Runs once after the container is created.
set -euo pipefail

# A fresh named volume is mounted root-owned.
sudo chown vscode:vscode .venv

task setup
