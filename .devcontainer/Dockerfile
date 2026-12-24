# Toolchain for kamerplanter-android, after what the `Build, lint & test` and `Docs build`
# jobs in .github/workflows/ci.yml provide: JDK 21, Android SDK, Task, Python for MkDocs,
# pre-commit. Not an exact mirror: the JDK is Ubuntu's OpenJDK 21 rather than Temurin, and
# Python is Ubuntu's 3.12 where the docs job runs 3.13.
FROM mcr.microsoft.com/devcontainers/base:ubuntu-24.04@sha256:d94c97dd9cacf183d0a6fd12a8e87b526e9e928307674ae9c94139139c0c6eae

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
ARG TASK_VERSION=3.55.0
# The release archive, checked against the checksum file of the same release — the trust
# CI's setup-task step places in a go-task release, without a mutable installer script in
# between. Every step is its own command, so a failed download fails the build here
# instead of leaving an image without `task`.
RUN arch="$(dpkg --print-architecture)" \
    && tmp="$(mktemp -d)" && cd "$tmp" \
    && base="https://github.com/go-task/task/releases/download/v${TASK_VERSION}" \
    && curl -fsSLO "${base}/task_linux_${arch}.tar.gz" \
    && curl -fsSLO "${base}/task_checksums.txt" \
    && grep " task_linux_${arch}.tar.gz\$" task_checksums.txt > expected.txt \
    && sha256sum -c expected.txt \
    && tar -xzf "task_linux_${arch}.tar.gz" -C /usr/local/bin task \
    && cd / && rm -rf "$tmp" \
    && task --version

# renovate: datasource=pypi depName=pre-commit
ARG PRE_COMMIT_VERSION=4.7.0
RUN PIPX_HOME=/opt/pipx PIPX_BIN_DIR=/usr/local/bin pipx install "pre-commit==${PRE_COMMIT_VERSION}"

ENV ANDROID_HOME=/opt/android-sdk
ENV PATH=${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator

# Build number and checksum of Google's command-line tools archive. The archive unpacks
# to `cmdline-tools/`, which sdkmanager only accepts when it sits at `cmdline-tools/latest/`.
ARG CMDLINE_TOOLS_BUILD=13114758
ARG CMDLINE_TOOLS_SHA256=7ec965280a073311c339e571cd5de778b9975026cfcbe79f2b1cdcb1e15317ee
# Platform and build-tools follow compileSdk in the modules' build.gradle.kts. The
# platform package carries a minor version (`android-37.1`, not `android-37`).
ARG ANDROID_PLATFORM=android-37.1
ARG ANDROID_BUILD_TOOLS=37.0.0

# Writable for the dev user on purpose: AGP installs missing SDK packages on demand, and
# the managed devices download the emulator and their system image into this directory.
# Writable for everyone rather than only owned by `vscode`, because VS Code renumbers that
# user to the host's UID on Linux and re-owns nothing outside its home directory.
RUN install -d -o vscode -g vscode "${ANDROID_HOME}" /home/vscode/.gradle /home/vscode/.android
USER vscode
RUN curl -fsSL -o /tmp/cmdline-tools.zip \
        "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_BUILD}_latest.zip" \
    && echo "${CMDLINE_TOOLS_SHA256}  /tmp/cmdline-tools.zip" | sha256sum -c - \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_HOME}/cmdline-tools" \
    && mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm /tmp/cmdline-tools.zip \
    && yes | sdkmanager --licenses > /dev/null \
    && sdkmanager "platform-tools" "platforms;${ANDROID_PLATFORM}" "build-tools;${ANDROID_BUILD_TOOLS}" \
    && chmod -R a+rwX "${ANDROID_HOME}"
