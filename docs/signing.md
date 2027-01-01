# Android 签名统一说明（v2.0，2027-01-02：私有统一密钥）

## 统一密钥（私有）

旧的公开共享密钥（`1b994e58…`，随 `berry-ipa-runtime` / `berryos-android` 公开仓库分发）已退役。所有 Berry Android 项目统一改用新的**私有**组织发布密钥：

- 备份私仓：**`miuiadmin/berry-android-signing`（PRIVATE，切勿公开）** —— 内含 `berry-release.p12`、`password.txt`、`berry-release.p12.base64`、指纹与恢复说明
- 本地默认路径：`~/.berry-keys/berry-android/berry-release.p12`（同目录 `password.txt`，权限 600）
- 密钥类型：PKCS12，别名 `berry-release`，4096 位 RSA + SHA384withRSA，有效期 100 年
- 证书：`CN=Berry Android, OU=Release, O=Berry, L=Local, ST=Local, C=CN`
- 证书 SHA-256：`45f23f2ecbdb7b7829f25ac2d48763d67d1546b8f798f0a3843e84ff7a055a39`
- 密钥文件 SHA-256：`267c5b2396ff7dfa899efe96de2b7bfcc0ad7d2ee80be754e43e717bdbae04f4`
- 环境变量：`BERRY_KEYSTORE`（keystore 路径）、`BERRY_KEYSTORE_PASSWORD`、`BERRY_KEY_ALIAS`（`berry-release`）、`BERRY_KEY_PASSWORD`
- 私钥**不再**提交到任何公开仓库；项目构建从环境变量或 `~/.berry-keys/...` 解析，找不到密钥时 release 未签名（本地 debug 回退 Android debug keystore），CI 从 `BERRY_KEYSTORE_BASE64` 等 secrets 解码后注入并在构建后用 `apksigner` 校验指纹。

```kotlin
// 各项目 build.gradle.kts 统一使用：
val releaseKeystore = listOfNotNull(
    System.getenv("BERRY_KEYSTORE"),
    File(System.getProperty("user.home"), ".berry-keys/berry-android/berry-release.p12").absolutePath,
).map(::File).firstOrNull { it.isFile }
val releaseStorePassword = System.getenv("BERRY_KEYSTORE_PASSWORD")
    ?: releaseKeystore?.parentFile?.let { File(it, "password.txt") }?.takeIf { it.isFile }?.readText()?.trim()
// signingConfigs: PKCS12, alias BERRY_KEY_ALIAS ?: "berry-release", 同样签 debug 与 release
```

## 各项目状态

| 项目 | 包名 | 当前签名 | 状态 |
| --- | --- | --- | --- |
| `berryos-android` | `com.berry.osandroid` | 私有密钥 `45f23f2e…5a39` | ✅ 已迁移；公仓已删除 keystore；v0.1.0 Release 已用私有密钥重签重发 |
| `berry-hap-runtime` | `com.berry.hap.runtime` | 私有密钥 `45f23f2e…5a39` | ✅ 已迁移并推送（commit `83293db`）：密钥不入库、走 `BERRY_KEYSTORE`/`~/.berry-keys`；`release.yml` 解码 `BERRY_KEYSTORE_BASE64` 并校验指纹；secrets 已上传 |
| `berry-ipa-runtime` | `com.berry.ipa.runtime` | 旧公开密钥 `1b994e58…368f`（main 尚未合入） | 🟡 已从干净 worktree 提交 **PR #1**（移除公仓 keystore、改用私有 key、CI 从 `BERRY_KEYSTORE_BASE64` 注入、指纹改 `45f23f2e…`）；其 `BERRY_KEYSTORE_*` secrets 已上传；因该仓库工作区有另一路未提交开发改动，未直接改 main |
| `berry-bot` | `com.berry.bot` | secrets 已指向私有密钥 | ✅ GitHub secrets 全部更新为私有密钥（`BERRY_UPLOAD_*` 与 `HAPI_UPLOAD_*`：base64/口令/alias `berry-release`）；仓库当前无签名 workflow；`docs/RELEASE.md` 旧指纹说明未改 |
| `berry-hapi-android` | `com.berry.hapi` | 旧 `CN=Berry-HAPI`（旧发布包） | ⚠️ 仓库已归档只读，无法改源码/断言；`HAPI_UPLOAD_*` secrets 已更新为私有密钥，不再发版 |

## 用户影响（一次性）

旧签名（公开 `1b994e58…`、`CN=Berry-HAPI`、Android Debug）与新私有密钥签名不同，**已安装旧版的用户无法覆盖升级，需要卸载重装一次**；此后所有项目新版本签名一致。

## 恢复 / 轮换步骤

1. 从私仓 `miuiadmin/berry-android-signing` 取回 `berry-release.p12` + `password.txt`，放到 `~/.berry-keys/berry-android/`（chmod 600）。
2. CI：在各项目 repo secrets 设置 `BERRY_KEYSTORE_BASE64`（= `berry-release.p12.base64`）、`BERRY_KEYSTORE_PASSWORD`、`BERRY_KEY_ALIAS=berry-release`、`BERRY_KEY_PASSWORD`。
3. 如需再次轮换：生成新 keypair → 更新私仓备份 → 更新各 repo secrets / 本地 key → 重签并发布新版本（用户再重装一次）。

## 安全提示

- 私仓必须保持 Private 并开启 2FA；勿将 keystore / password 复制进任何公开仓库或公开 CI 日志。
- 建议额外做离线加密备份（例如加密压缩包放 U 盘 / 密码管理器）。
