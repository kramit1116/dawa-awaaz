#!/bin/bash
# Starts an emulator on a GitHub Actions Linux runner, using only the SDK already on the image.
set -euo pipefail
SDK="${ANDROID_HOME:?}"
IMAGE="system-images;android-35;google_apis;x86_64"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
MANAGER="$SDK/cmdline-tools/latest/bin"
yes | "$MANAGER/sdkmanager" --install "$IMAGE" emulator platform-tools >/dev/null || true
echo no | "$MANAGER/avdmanager" create avd -f -n test -k "$IMAGE" -d pixel_5
echo "$SDK/platform-tools" >> "$GITHUB_PATH"
nohup "$SDK/emulator/emulator" -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > emulator.log 2>&1 &
"$SDK/platform-tools/adb" wait-for-device
for _ in $(seq 1 120); do
  [ "$("$SDK/platform-tools/adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && exit 0
  sleep 5
done
cat emulator.log
exit 1
