# MCVTT 0.23.0｜在 Minecraft 裡扮演

## 下載 0.23.0 測試版

**[PrismLauncher 整包下載，內含 JEI](https://github.com/Clarence-Smith/MCVTT/releases/download/v0.23.0/MCVTT-0.23.0-Prism-JEI.zip)**　·　[單獨下載模組 JAR](https://github.com/Clarence-Smith/MCVTT/releases/download/v0.23.0/MCVTT-0.23.0.jar)　·　[版本說明與校驗碼](https://github.com/Clarence-Smith/MCVTT/releases/tag/v0.23.0)

第一次玩請下載上面的 Prism 整包，直接匯入 ZIP，使用 Java 21。多人遊戲請主機和所有玩家一起更新，先備份世界。GitHub 自動產生的 Source code 壓縮檔供開發使用。

[玩家手冊](PLAYER.md)　·　[DM 手冊](DM.md)　·　[朋友試跑清單](TESTING.md)　·　[回報問題](https://github.com/Clarence-Smith/MCVTT/issues/new/choose)　·　[歷史版本](https://github.com/Clarence-Smith/MCVTT/releases)

懶的解釋，進去看書吧。

**第一次玩先按 V。** 看最上面的金色按鈕，照著提示取得空白卡、命名、扮演。找好朋友蓋的酒館，走進去按 T 選 RP 空間的場內頻道，就能開始對話。想開戰再填 HP 和步速。

## 安裝與升級

1. 在 PrismLauncher 按「新增實例」→「匯入」，直接選 MCVTT-0.23.0-Prism-JEI.zip。選用 Java 21。首次啟動需由啟動器下載 Minecraft。內含 Fabric API、JEI 和 MezzConfig，預設繁體中文。
2. 若手動更新，關閉遊戲、完整備份世界與玩家物品欄，在 Minecraft Java 1.21.1 的 Fabric 實例將舊 MCVTT JAR 移到 mods 資料夾外，再放入 MCVTT-0.23.0.jar。測試組合為 Fabric Loader 0.16.14、Fabric API 0.116.19+1.21.1。JEI 和 MezzConfig 是實例附加品。
3. 多人遊戲的主機與每位玩家都要更新到同一版 MCVTT。內部 ID 仍為 startable，保留原世界 startable 目錄。0.23.0 使用新通訊頻道，無法與 0.22.0 混用。建議先在世界副本試跑。要回舊版時一併還原升級前的備份。
4. 按鍵衝突時，到 Minecraft「選項 → 控制 → 按鍵綁定」搜尋 MCVTT。實例 ZIP 用來匯入 Prism，project ZIP 留給開發者，兩者都不要放進 mods。

## 進遊戲後

| 我現在想做的事 | 從這裡開始 |
| --- | --- |
| 看接下來要做什麼 | V → 首頁上方的建議。右上「玩家手冊」分 5 類，按題目查步驟。 |
| 寫卡或換角色 | 手持角卡右鍵。已有角色按 V → 我的角卡，或從角卡冊切換。 |
| 保護角卡 | 書＋皮革合成角卡冊。手持右鍵 → 背包 → 全部收好。可收 16 張。 |
| 調整等級與兼職 | 角卡右上「職業 Lv」→ 選職業與級數 → 自動法術位 → 套用。舊卡若未記錄職業，先自行指定。 |
| 寫法術 | 角卡 → 法術 → ＋，第一頁選戲法或 1～9 環。按「法術位」看各環剩餘／上限。 |
| 長休 | 戰鬥外按 B → 長休 → 確認長休。會清除臨時生命、專注與狀態。 |
| 召喚夥伴 | 扮演後瞄準 12 格內空地，按 B → 召喚物。已有召喚法術就選外形，還沒有可直接建立。 |
| 和朋友聊天 | T → RP 空間 → 場內或場外。E → 小地圖查看區塊與空間名稱。 |
| 帶團 | 書＋墨囊合成 DM 手冊，手持右鍵 → DM 教學。邀請玩家，由對方確認授權。 |

## 使用範圍

- 角卡冊只保護直接放在玩家快捷列、背包或副手的冊子及冊內卡。散卡遵循世界掉落規則。主動丟出、交給他人或放在箱內不會自動回到原主。
- 自動進度保留已消耗環位。魔契師與自訂職業使用手填，升級後仍須自行補上生命、技能、特性及新法術。
- 玩家召喚採一人一隻通用夥伴，外形有靈狼、靈兔、狐狸和蝙蝠。資料書的個別能力、存在期限、專注中斷時收回，由團員判定。普通怪物使用 DM 的怪物圖鑑。
- 可選擇匯入有權使用的資料。包內未附商業規則書、完整 MM 或 Plutonium 資料庫。

## 更多說明

同資料夾的 PLAYER.md 提供玩家範例，DM.md 提供開戰演練，CARDS.md 說明收卡和交接，IMPORT.md 說明匯入，TESTING.md 提供朋友試跑流程。

## 開發與驗證

使用 JDK 21、Python 3.10 以上和 curl。執行 `python3 build.py` 編譯並測試，再用 `python3 prism.py` 和 `python3 qa/verify_release.py` 建立及驗證實例。Linux 可執行 `bash qa/prelaunch.sh` 和 `bash qa/liveworld.sh` 測試 Fabric 載入及離線世界。
