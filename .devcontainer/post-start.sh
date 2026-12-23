#!/usr/bin/env bash
# Runs on every container start.
set -euo pipefail

# Docker recreates the device node on each start, owned by root:<host kvm gid>.
# Not fatal: without it only the managed devices are affected.
if [ -e /dev/kvm ]; then
  sudo setfacl -m "u:$(id -u):rw" /dev/kvm \
    || echo "Could not grant access to /dev/kvm; the emulator will not be accelerated." >&2
fi

# local.properties is gitignored and shared with the host through the workspace mount,
# and its sdk.dir wins over ANDROID_HOME. When it names a host path that does not exist
# in here, make that path resolve to the container's SDK instead of rewriting the file —
# the host build keeps working, and so does this one.
#
# Only an absolute path that nothing occupies is linked. A relative or Windows-style
# value would otherwise create root-owned entries inside the shared checkout, and an
# existing file must not be replaced.
if [ -f local.properties ]; then
  sdk_dir="$(sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*[=:][[:space:]]*//p' local.properties \
    | tail -n 1 | tr -d '\r' | sed 's/[[:space:]]*$//')"
  case "$sdk_dir" in
    /*)
      if [ ! -e "$sdk_dir" ]; then
        sudo mkdir -p -- "$(dirname -- "$sdk_dir")"
        sudo ln -sfn -- "$ANDROID_HOME" "$sdk_dir"
      fi
      ;;
    "") ;;
    *) echo "local.properties: sdk.dir '$sdk_dir' is not an absolute path;" \
            "the build in this container will not find an SDK there." >&2 ;;
  esac
fi
