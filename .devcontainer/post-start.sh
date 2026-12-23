#!/usr/bin/env bash
# Runs on every container start.
set -euo pipefail

# Docker recreates the device node on each start, owned by root:<host kvm gid>.
if [ -e /dev/kvm ]; then
  sudo setfacl -m u:vscode:rw /dev/kvm
fi

# local.properties is gitignored and shared with the host through the workspace mount,
# and its sdk.dir wins over ANDROID_HOME. When it names a host path that does not exist
# in here, make that path resolve to the container's SDK instead of rewriting the file —
# the host build keeps working, and so does this one.
if [ -f local.properties ]; then
  sdk_dir="$(sed -n 's/^sdk\.dir=//p' local.properties | tail -n 1)"
  if [ -n "$sdk_dir" ] && [ ! -d "$sdk_dir" ]; then
    sudo mkdir -p "$(dirname "$sdk_dir")"
    sudo ln -sfn "$ANDROID_HOME" "$sdk_dir"
  fi
fi
