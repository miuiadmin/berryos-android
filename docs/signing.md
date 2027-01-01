# Android 签名统一说明（v1.0，2027-01-01）

## 现状盘点

| 项目 | 包名 | 签名方式 | 发布/构建实际证书 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| `berryos-android` | `com.berry.osandroid` | `keystore/berry-release.p12`（仓库内），debug + release 统一签名 | `CN=Berry IPA Runtime, OU=Release, O=Berry IPA Runtime, L=Local, ST=Local, C=CN` | `1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f` |
| `berry-ipa-runtime` | `com.berry.ipa.runtime` | `android/app/keystore/berry-release.p12`（仓库内），debug + release 统一签名 | `CN=Berry IPA Runtime, …` | `1b994e58a033fc62c50255f542b56018afa41cad4acc7e1be4e6e668852d368f` |
| `berry-hap-runtime` | `com.berry.hap.runtime` | 无 release signingConfig；`release.yml` 发布 `assembleDebug` 产物 | `CN=Android Debug, O=Android, C=US`（`~/.android/debug.keystore`） | `f15fecd485c530e0e58f7e48c8d1f7963b9d4e6a31b70d73dd49c3a72783f7e0` |
| `berry-hapi-android` | `com.berry.hapi` | CI secrets `HAPI_UPLOAD_KEYSTORE_BASE64 / PASSWORD / ALIAS / KEY_PASSWORD`（alias 默认 `upload`），本地 release 未签名 | `CN=Berry-HAPI, OU=Berry, O=miuiadmin` | `dc202da560c233bfe0338d877877feedd9a67dcca4152b33721c201978f57905` |
| `berry-bot`（android） | `com.berry.bot` | 代码读 `BERRY_UPLOAD_KEYSTORE / PASSWORD / ALIAS / KEY_PASSWORD`（alias 默认 `upload`）；仓库 secrets 实际配置为 `HAPI_UPLOAD_*` | 已发布 APK 与 `berry-hapi-android` 同证书：`CN=Berry-HAPI, OU=Berry, O=miuiadmin` | `dc202da560c233bfe0338d877877feedd9a67dcca4152b33721c201978f57905` |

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

## 尚未迁移的存量项目

- `berry-hap-runtime`：目前发布的 `berry-hap-runtime-debug.apk` 是 Android Debug 签名。下一版切到统一 key 需要一次卸载重装（签名变化）；本次未改动该仓库。
- `berry-hapi-android` / `berry-bot`：两者共用 `CN=Berry-HAPI`（`dc202da5…`）上传密钥，私钥只存在于 GitHub Actions secrets，不在仓库。迁移到统一 key 需要把两个仓库的 `HAPI_UPLOAD_*` / `BERRY_UPLOAD_*` secrets 换成统一 keystore 的 base64，并接受已装用户一次签名切换（若上架 Play，还需在 Console 重置上传密钥）。在决定之前，这两个项目继续用现有 `Berry-HAPI` 密钥发布，保持可覆盖升级。

## 安全提示

`berry-release.p12` 及其默认口令与 `berry-ipa-runtime` 一样随仓库公开，属于「公开的共享构建密钥」，只用于保证签名连续性，不能当作机密；任何拿到仓库的人都能签发同签名 APK。高价值分发场景应改走私有 keystore（CI secrets / Play App Signing），或轮换到新的组织密钥（轮换意味着签名变化）。
