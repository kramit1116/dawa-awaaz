#!/bin/bash
# Starts an emulator on a GitHub Actions Linux runner, using only the SDK already on the image.
set -euo pipefail
# The emulator wants over 7 GB free and the runner has a little less: remove toolchains we do not use.
sudo rm -rf /usr/share/dotnet /opt/ghc /usr/local/.ghcup /opt/hostedtoolcache/CodeQL /usr/local/lib/android/sdk/ndk
df -h "$HOME"
SDK="${ANDROID_HOME:?}"
IMAGE="system-images;android-35;google_apis;x86_64"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
MANAGER="$SDK/cmdline-tools/latest/bin"
# avdmanager and the emulator do not agree on where devices live unless told.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
yes | "$MANAGER/sdkmanager" --install "$IMAGE" emulator platform-tools >/dev/null || true
echo no | "$MANAGER/avdmanager" create avd -f -n test -k "$IMAGE" -d pixel_5
# The default data partition is larger than the free disk on the runner.
echo "disk.dataPartition.size=2G" >> "$ANDROID_AVD_HOME/test.avd/config.ini"
echo "$SDK/platform-tools" >> "$GITHUB_PATH"
nohup "$SDK/emulator/emulator" -avd test -no-window -no-audio -no-boot-anim -no-snapshot -partition-size 2048 -memory 3072 -gpu swiftshader_indirect > emulator.log 2>&1 &
EMULATOR=$!
# Give up as soon as the emulator dies, and never wait more than ten minutes.
for _ in $(seq 1 120); do
  [ "$(timeout 20 "$SDK/platform-tools/adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && exit 0
  kill -0 "$EMULATOR" 2>/dev/null || break
  sleep 5
done
cat emulator.log
exit 1
