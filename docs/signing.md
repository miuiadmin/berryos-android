# Android 签名统一说明（v1.0，2027-01-01）

## 现状盘点

| 项目 | 包名 | 签名方式 | 发布/构建实际证书 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| `berryos-android` | `com.berry.osandroid` | `keystore/berry-release.p12`（仓库内），debug + release 统一签名 | `CN=Berry IPA Runtime, OU=Release, O=Berry IPA Runtime, L=Local, ST=Local, C=CN` | `1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f` |
| `berry-ipa-runtime` | `com.berry.ipa.runtime` | `android/app/keystore/berry-release.p12`（仓库内），debug + release 统一签名 | `CN=Berry IPA Runtime, …` | `1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f` |
| `berry-hap-runtime` | `com.berry.hap.runtime` | **已统一**：`keystore/berry-release.p12`（仓库内），debug + release 统一签名（commit `ac4e998`） | `CN=Berry IPA Runtime, …` | `1b994e58…368f`（旧 v0.1.0 发布包为 Android Debug 签名） |
| `berry-hapi-android` | `com.berry.hapi` | **仓库已归档（只读，不再发版）**；secrets 已轮换为统一 key（alias `berry-release`）。历史发布包为旧密钥 | `CN=Berry-HAPI, OU=Berry, O=miuiadmin`（旧） | `dc202da560c233bfe0338d877877feedd9a67dcca4152b33721c201978f57905`（旧） |
| `berry-bot`（android） | `com.berry.bot` | **secrets 已统一**：`BERRY_UPLOAD_KEYSTORE_BASE64 / PASSWORD / ALIAS=berry-release / KEY_PASSWORD`（并同步更新 `HAPI_UPLOAD_*`）指向统一 key；仓库内无 build/release workflow（签名走 secrets/本地 env） | 历史发布 `CN=Berry-HAPI`；下次签名发布起 `CN=Berry IPA Runtime` | 旧 `dc202da5…7905` → 新 `1b994e58…368f` |

备注：

- `berry-wt-*` / `berry-continuity-impl` 等是 `berry-bot` 的 worktree，签名配置与其一致。
- `Bettbox`、`openvowifi-upstream`、`sestk-vowifi` 是上游/第三方项目，使用各自或用户自备的 keystore，不在本次统一范围。

## 统一标准：Berry Android Release Key

从现在起新的 Android 项目统一使用 `berry-ipa-runtime` 的永久发布密钥：

- 文件：`keystore/berry-release.p12`（PKCS12；`berry-ipa-runtime` 在 `android/app/keystore/`）
- 别名：`berry-release`
- 默认口令：`berry-ipa-runtime`（可用环境变量 `BERRY_KEYSTORE_PASSWORD` / `BERRY_KEY_ALIAS` / `BERRY_KEY_PASSWORD` 覆盖）
- 证书：`CN=Berry IPA Runtime, OU=Release, O=Berry IPA Runtime, L=Local, ST=Local, C=CN`，4096 位 RSA，SHA-384 签名，有效期 2027-01-01 至 2126-12-08
- 证书指纹：`keystore/berry-release.sha256` → `1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f`
- **debug 与 release 都使用同一签名**，保证 CI、本地构建和 GitHub Release 的 APK 可以互相覆盖安装（便于应用内更新）

`berryos-android` 已按此配置：

```kotlin
signingConfigs {
    create("release") {
        storeFile = rootProject.file("keystore/berry-release.p12")
        storeType = "PKCS12"
        storePassword = System.getenv("BERRY_KEYSTORE_PASSWORD") ?: "berry-ipa-runtime"
        keyAlias = System.getenv("BERRY_KEY_ALIAS") ?: "berry-release"
        keyPassword = System.getenv("BERRY_KEY_PASSWORD") ?: "berry-ipa-runtime"
        enableV1Signing = true
        enableV2Signing = true
    }
}
buildTypes {
    getByName("debug") { signingConfig = signingConfigs.getByName("release") }
    getByName("release") { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") }
}
```

校验：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
# 期望：1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f
```

## 统一完成情况（2027-01-01）

- **berry-ipa-runtime**：统一 key 本体，无需改动。
- **berryos-android**：已统一（`keystore/berry-release.p12`，debug + release）。
- **berry-hap-runtime**：已统一并推送（commit `ac4e998`：新增 `keystore/berry-release.p12` + `docs/signing.md`，debug/release 签名；本地 `assembleDebug` 产物已验证指纹 `1b994e58…368f`）。它之前发布的 v0.1.0 是 Android Debug 签名，用户升级到下一版需卸载重装一次。
- **berry-bot**：GitHub secrets 已全部改为统一 key（`BERRY_UPLOAD_KEYSTORE_BASE64` 指向 `berry-release.p12`、`BERRY_UPLOAD_KEYSTORE_PASSWORD` / `KEY_PASSWORD` = `berry-ipa-runtime`、`BERRY_UPLOAD_KEY_ALIAS` = `berry-release`；同时更新了 `HAPI_UPLOAD_*` 同名 secrets）。仓库当前没有 build/release 签名 workflow，下次用这些 secrets 的签名构建即产出统一 key APK；`docs/RELEASE.md` 里旧的 `dc202da5…` 指纹说明尚未改（未动该活跃仓库源码）。旧 `CN=Berry-HAPI` 签名版本无法覆盖安装新签名，需要卸载重装一次。
- **berry-hapi-android**：仓库已归档只读（推送被 403 拒绝），无法更新其 `build.yml` 中的 `CN=hapi upload` 证书断言；其 `HAPI_UPLOAD_*` secrets 也已轮换为统一 key。归档仓库不再发版，历史 APK 为旧 `CN=Berry-HAPI` 签名。

## 安全提示

`berry-release.p12` 及其默认口令与 `berry-ipa-runtime` 一样随仓库公开，属于「公开的共享构建密钥」，只用于保证签名连续性，不能当作机密；任何拿到仓库的人都能签发同签名 APK。高价值分发场景应改走私有 keystore（CI secrets / Play App Signing），或轮换到新的组织密钥（轮换意味着签名变化）。
