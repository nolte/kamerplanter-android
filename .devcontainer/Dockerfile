# Toolchain for kamerplanter-android, mirroring what the `Build, lint & test` and
# `Docs build` jobs in .github/workflows/ci.yml provide: JDK 21, Android SDK, Task,
# Python for MkDocs, pre-commit.
FROM mcr.microsoft.com/devcontainers/base:ubuntu-24.04

# The lib* packages are the shared libraries the headless Android Emulator links against;
# the Gradle Managed Devices (`pixel7aApi36…AndroidTest`) fail to boot without them.
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        openjdk-21-jdk-headless \
        python3 python3-venv pipx \
        unzip acl \
        libpulse0 libnss3 libgl1 libx11-6 libxcomposite1 libxcursor1 libxi6 libxtst6 \
        libxkbfile1 libasound2t64 \
    && rm -rf /var/lib/apt/lists/*

# Architecture-independent path, so JAVA_HOME holds on amd64 and arm64 alike.
RUN ln -s "$(dirname "$(dirname "$(readlink -f /usr/bin/javac)")")" /opt/jdk
ENV JAVA_HOME=/opt/jdk

# Same pin as TASK_VERSION in .github/workflows/ci.yml; the custom manager in
# renovate.json5 keeps both in step.
# renovate: datasource=github-releases depName=go-task/task
ARG TASK_VERSION=3.52.0
RUN curl -fsSL https://taskfile.dev/install.sh | sh -s -- -d -b /usr/local/bin "v${TASK_VERSION}"

RUN PIPX_HOME=/opt/pipx PIPX_BIN_DIR=/usr/local/bin pipx install pre-commit

ENV ANDROID_HOME=/opt/android-sdk
ENV PATH=${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator

# Build number and checksum of Google's command-line tools archive. The archive unpacks
# to `cmdline-tools/`, which sdkmanager only accepts when it sits at `cmdline-tools/latest/`.
ARG CMDLINE_TOOLS_BUILD=13114758
ARG CMDLINE_TOOLS_SHA256=7ec965280a073311c339e571cd5de778b9975026cfcbe79f2b1cdcb1e15317ee
# Platform and build-tools follow compileSdk in the modules' build.gradle.kts. The
# platform package carries a minor version (`android-37.0`, not `android-37`).
ARG ANDROID_PLATFORM=android-37.0
ARG ANDROID_BUILD_TOOLS=37.0.0

# Owned by the dev user on purpose: AGP installs missing SDK packages on demand, and the
# managed devices download the emulator and their system image into this directory.
RUN install -d -o vscode -g vscode "${ANDROID_HOME}" /home/vscode/.gradle /home/vscode/.android
USER vscode
RUN curl -fsSL -o /tmp/cmdline-tools.zip \
        "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_BUILD}_latest.zip" \
    && echo "${CMDLINE_TOOLS_SHA256}  /tmp/cmdline-tools.zip" | sha256sum -c - \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_HOME}/cmdline-tools" \
    && mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm /tmp/cmdline-tools.zip \
    && yes | sdkmanager --licenses > /dev/null \
    && sdkmanager "platform-tools" "platforms;${ANDROID_PLATFORM}" "build-tools;${ANDROID_BUILD_TOOLS}"
