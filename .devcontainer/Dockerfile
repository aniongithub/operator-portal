FROM mcr.microsoft.com/devcontainers/java:1-17-bookworm AS builder

ARG ANDROID_COMMAND_LINE_TOOLS_VERSION=11076708
ARG ANDROID_PLATFORM=34
ARG ANDROID_BUILD_TOOLS=35.0.0

ENV ANDROID_HOME=/opt/android-sdk
ENV ANDROID_SDK_ROOT=/opt/android-sdk
ENV PATH=/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:${PATH}

RUN rm -f /etc/apt/sources.list.d/yarn.list \
    && dpkg --add-architecture amd64 \
    && apt-get update \
    && apt-get install -y --no-install-recommends \
        adb \
        curl \
        libc6:amd64 \
        libstdc++6:amd64 \
        kmod \
        python3-full \
        qemu-user-static \
        unzip \
        zlib1g:amd64 \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p "${ANDROID_HOME}/cmdline-tools" \
    && curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_COMMAND_LINE_TOOLS_VERSION}_latest.zip" -o /tmp/android-tools.zip \
    && unzip -q /tmp/android-tools.zip -d /tmp/android-tools \
    && mv /tmp/android-tools/cmdline-tools "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm -rf /tmp/android-tools /tmp/android-tools.zip \
    && yes | sdkmanager --licenses >/dev/null \
    && sdkmanager \
        "platform-tools" \
        "platforms;android-${ANDROID_PLATFORM}" \
        "build-tools;${ANDROID_BUILD_TOOLS}" \
    && rm -f "${ANDROID_HOME}/platform-tools/adb" \
    && ln -s /usr/bin/adb "${ANDROID_HOME}/platform-tools/adb" \
    && chmod -R a+rX "${ANDROID_HOME}" \
    && curl -fsSL \
        "https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.11.0-12782657/aapt2-8.11.0-12782657-linux.jar" \
        -o /tmp/aapt2.jar \
    && unzip -p /tmp/aapt2.jar aapt2 > /opt/android-sdk/aapt2-x86_64 \
    && rm /tmp/aapt2.jar \
    && chmod 0755 /opt/android-sdk/aapt2-x86_64 \
    && printf '%s\n' \
        '#!/bin/sh' \
        'exec /usr/bin/qemu-x86_64-static -L /usr/x86_64-linux-gnu /opt/android-sdk/aapt2-x86_64 "$@"' \
        > /opt/android-sdk/aapt2 \
    && chmod 0755 /opt/android-sdk/aapt2 \
    && mkdir -p /home/vscode/.gradle-cache \
    && printf '%s\n' \
        'android.aapt2FromMavenOverride=/opt/android-sdk/aapt2' \
        > /home/vscode/.gradle-cache/gradle.properties \
    && chown -R vscode:vscode /home/vscode/.gradle-cache

