# Dev container

The toolchain of the CI jobs as a VS Code dev container: JDK 21, the Android SDK, Task,
pre-commit and Python for MkDocs. `task setup` runs when the container is created.

## Host requirements

The container starts only on a Linux host that has `/dev/kvm` and `/dev/bus/usb`;
Docker refuses to start it when either is missing. On another host, remove the
`--device=/dev/kvm` line, the `--device-cgroup-rule` line and the `/dev/bus/usb` mount
from `devcontainer.json` — the build, the unit tests and the docs do not need them, the
managed devices and a physical phone do.

## What the container can reach

- **Every USB device of the host**, not only the phone or the microscope: the cgroup
  rule and the `/dev/bus/usb` mount cover the whole bus, and the dev user has passwordless
  `sudo`. Anything that runs in the container — a Gradle plugin, a pip package, an
  editor extension — can therefore talk to a security key or a storage device as well.
  That is the price of adb without `--privileged`; unplug what should stay out of reach.
- **`/dev/kvm`**, as a host user in the `kvm` group could.
- **The adb key and the Gradle user home** live in the named volumes
  `kamerplanter-android-android` and `kamerplanter-android-gradle` and survive a rebuild.

## Things to know

- **Phone over USB:** stop the host's adb server first (`adb kill-server`); it claims
  the device, and the container runs its own server.
- **Git worktrees:** in a linked worktree the repository's git directory lies outside
  the workspace mount. The container then skips the git hooks and git does not work
  inside it — build there, run git on the host.
- **Git hooks:** `task setup` in the container writes `.git/hooks/pre-commit`, which the
  host shares. On the host the hook falls back to the `pre-commit` on `PATH`.
- **`local.properties`:** never rewritten. When its `sdk.dir` names a host path that
  does not exist in the container, that path is linked to the container's SDK.
- **Emulator images** are downloaded into the container's SDK on the first managed-device
  run and again after a rebuild.
