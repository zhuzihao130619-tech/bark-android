# Bark Android

照 Bark iOS UI（图 1 悬浮胶囊底栏风格）复刻的安卓推送 App，通道走 FCM。
包名 `com.wright.bark`，GitHub Actions 编译 debug APK，并用 Roborazzi
截图测试渲染真实 Compose 首页 UI 预览图（`recordRoborazziDebug`）。

- 默认服务器展示 `api.day.app`（与 iOS 一致），但官方 `api.day.app` 仅走
  APNs；实际收 FCM 推送需配合支持 FCM 的自建服务端，可在「服务器列表」添加切换。
- 与 iOS 一致：每台服务器各自 `POST /register`（`device_token` + `device_type=android`）换取短 Key，
  示例/复制/发送测试都用短 Key；FCM Token 刷新时自动重新注册。服务端需支持 `device_type=android`
  并通过 FCM 下发 data 消息。
- 服务器列表：在线状态（/ping）、复制地址和Key、重置或还原Key、设为预览服务器、设置名称、删除。
- 推送参数：title/subtitle/body/markdown/group/url/icon/image/level/volume*/copy/autoCopy/badge/sound/
  soundUrl/call/ttl/id/delete/isArchive/ciphertext/iv（*Android 无法强制音量）。
- 加密：AES128/192/256 × CBC/ECB/GCM × pkcs7/noPadding，规则同 iOS `Algorithm.swift`。
- 历史消息本地持久化用 SQLite（替代 Room），支持分组折叠/堆叠、左滑/长按
  置顶删除、搜索、分组筛选、JSON 导入导出（SAF）。
- 字体：英文/数字目标字体为开源 Inter，但不打包未验证的字体文件，
  当前回退系统字体（见 `Theme.kt` 注释），中文回退系统默认。
- `app/google-services.json` 由仓库所有者提供；CI 缺失时可从 Secret
  `GOOGLE_SERVICES_JSON_BASE64` 还原。

UI assets: app icon (bark.png), tab icons (baseline_gite_black_24pt,
baseline_manage_accounts_black_24pt), chevron-down and delete icons are
copied from Finb/Bark (MIT). Other icons are Material vector equivalents
of the SF Symbols used in Bark's Home cards.

## License

MIT License — Copyright (c) 2018 Feng (Finb/Bark). See `LICENSE`.
