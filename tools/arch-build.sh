#!/usr/bin/env bash
# 从 WSL Arch 编译共享工作区；依赖和中间文件留在 Linux 文件系统。
set -euo pipefail
distro=${WSL_DISTRO_NAME:-}
[[ ${distro,,} == arch ]] || { echo '请从 WSL 的 Arch 发行版运行。' >&2; exit 1; }
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
root=$(pwd -P)
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk
export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
export PATH="$JAVA_HOME/bin:/usr/bin:$PATH"
cache=${XDG_CACHE_HOME:-$HOME/.cache}/hyperceiler/$(printf '%s' "$root" | sha256sum | cut -c1-12)
cmake_version=$(cmake --version | awk 'NR == 1 { print $3 }')
args=(--project-cache-dir "$cache/project" "-Phc.buildRoot=$cache" "-Phc.cmakeVersion=$cmake_version" "-Pkotlin.project.persistent.dir=$cache/kotlin")
# 已有的本地 Maven 仓库是跨平台的制品，不是 Windows 工具链。
[[ ! -d .gradle/hc-public-maven ]] || args+=("-Dmaven.repo.local=$root/.gradle/hc-public-maven")
# 自用构建继续用以前的测试证书，不复制、导出或生成替代密钥。
if [[ -z ${ANDROID_USER_HOME:-} && -f .gradle/android-user-home/debug.keystore ]]; then
    export ANDROID_USER_HOME="$root/.gradle/android-user-home"
fi
[[ $# != 0 ]] || set -- :app:assembleRelease :app:lintRelease
printf 'Arch 构建目录：%s\n' "$cache"
exec "${HC_GRADLE:-/usr/bin/gradle}" "${args[@]}" "$@"
