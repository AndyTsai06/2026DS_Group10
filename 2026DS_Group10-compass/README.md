# 2026DS_Group10 — Compass JP

Data Structures Group Project（資料結構 Group 10 期末專案）

**Compass JP** 是一個「日本自然景點」偏好排序搜尋引擎：
使用者輸入關鍵字，系統透過 Tavily Search API 取得網頁，再用我們自己的「搜尋詞＋隱藏關鍵詞」權重公式重新排名，
把真正在介紹日本自然景點的網頁排到前面，並過濾掉不相關的內容（例如搜「富士」時出現的富士相機）。

- 後端：Java 26 + Spring Boot 4.1.2
- 前端：HTML / CSS / JavaScript
- 外部搜尋：Tavily Search API

---

## 1. 搜尋流程

以搜尋詞「富士」為例，隱藏關鍵詞為「日本 自然景點 旅遊」：

| 步驟 | 做法 | 說明 |
| --- | --- | --- |
| ① 原始搜尋 | 用「富士」呼叫 Tavily | 作為對照組（「原始搜尋順序」）。可能混入富士相機等不相關結果 |
| ② 加強搜尋 | 用「富士 日本 自然景點 旅遊」呼叫 Tavily | 取得更多日本自然景點相關網頁 |
| ③ 合併 | ① 和 ② 的結果合併，網址相同的只保留一筆 | ② 新找到的網頁標記為「★ 新發現」 |
| ④ 重新排名 | 用搜尋詞＋隱藏關鍵詞的權重公式計分，分成 Tier 1～4 後排序 | 排名時仍使用使用者輸入的原詞（「富士」），隱藏關鍵詞透過詞表計分 |
| ⑤ 過濾 | 隱藏 Tier 4（沒有日本證據或明顯離題） | 若全部都是 Tier 4，則不過濾，避免畫面空白 |

畫面顯示：

- **Compass JP 排名**：④⑤ 的結果，並標示每筆相對原始搜尋「升／降幾名」或「新發現」
- **原始搜尋順序**：① 的結果，並標示每筆在 Compass JP 中的名次，或「已過濾」
- **並排比較**：兩者左右並排
- 可依 Tier 1～4 篩選結果

> 隱藏關鍵詞的雙重搜尋可在 `application.properties` 用 `compass.augmentQuery` 關閉（關閉後只搜原詞一次，較省 API 額度）。

---

## 2. 排名規則（`ranking/Ranker`、`ranking/KeywordDictionary`）

### 計分

**分數 = Σ（關鍵字權重 × 有效出現次數）**

- 有效出現次數：標題出現一次算 3 次、摘要算 2 次、內文最多算 5 次；單一關鍵字上限 10 次（避免關鍵字堆砌）
- 各類別總分上限：日本相關 15、自然旅遊 12、扣分 −12（使用者搜尋詞不設上限）

| 類別 | 權重 | 例子 |
| --- | --- | --- |
| 使用者搜尋詞（含中英同義詞） | +4 | 富士山 ↔ mount fuji、溫泉 ↔ onsen |
| 日本相關（隱藏關鍵詞） | +3 | 日本、japan、北海道、京都、沖繩… |
| 自然旅遊相關（隱藏關鍵詞） | +2 | 自然、風景、景點、國家公園、登山、湖… |
| 其他國家 | −3 | 台灣、法國、韓國、瑞士… |
| 其他類型 | −2 | 相機／fujifilm、博物館、遊樂園、歌詞、機票… |
| 影音平台（YouTube 等） | 輕微扣分 | 多半不是文字型景點介紹 |

- 使用者自己搜尋的詞不會被扣分（例如搜「滑雪場」時，「滑雪場」不扣分）

### Tier 分級

| Tier | 條件 |
| --- | --- |
| Tier 1 完全符合 | 符合全部搜尋詞、搜尋詞出現在標題或摘要，且有明確的日本證據與自然旅遊證據 |
| Tier 2 高度相關 | 有明確日本證據，且（有自然旅遊證據或符合搜尋詞） |
| Tier 3 部分相關 | 其他分數為正的結果；或扣分過多但標題／摘要可看出是日本 |
| Tier 4 不相關 | 其餘結果，或扣分過多且沒有日本證據 → 預設隱藏 |

「明確證據」是指出現在標題或摘要，或在內文中出現夠多次（日本 6 次、自然旅遊 4 次），避免網頁側欄的零星字詞造成誤判。

排序方式：先依 Tier，同 Tier 依分數高低，分數相同時依原始名次。

---

## 3. 延伸功能實作狀況

| 延伸功能 | 狀況 | 說明 |
| --- | --- | --- |
| 輸入防呆 | ✅ 已實作（前端） | `inputcheck.js` 會在按下搜尋時偵測：編碼亂碼、未選字的注音、在英文模式下打注音（如 `su3cl3`）、只有符號或數字、鍵盤亂打（如 `asdfg`、沒有母音的長字串）。偵測到時會顯示警告，使用者可以選擇修改、改搜建議詞，或「仍然搜尋」 |
| 關鍵字多語言 | 🟡 部分實作 | 詞表包含繁中、簡中、日文漢字與英文寫法，英文或日文網頁也能被正確計分；送給 API 的隱藏關鍵詞目前只有中文 |
| 子網頁遞迴爬取（Node 分支） | 🔲 已預留結構，尚未實作 | `Node` 已有 parent／children 與 `addChild()`，`Tree` 已支援深度優先走訪，`HtmlHandler.extractLinks()` 可擷取網頁連結；目前每筆搜尋結果都是一層的 root node |
| 權威度（是否為官方網站） | 🔲 未實作 | |
| 時效性（網頁新舊） | 🔲 未實作 | |

其他已實作的處理：

- 自動略過 RSS／Atom／XML 訂閱檔，只保留一般網頁
- 直接使用 Tavily 回傳的網頁內文（`raw_content`），去除 HTML 標籤與 script 後再分析

---

## 4. 執行方式

1. 到 https://tavily.com 申請 API Key
2. 設定環境變數（**不要把 Key 寫進程式碼或上傳到 GitHub**）
   - macOS / Linux：`export TAVILY_API_KEY=你的key`
   - Windows PowerShell：`$env:TAVILY_API_KEY="你的key"`
3. 進入 `2026DS_Group10-compass/Boogle/` 資料夾，執行：
   - macOS / Linux：`./mvnw spring-boot:run`
   - Windows：`mvnw.cmd spring-boot:run`
4. 開啟瀏覽器：http://localhost:8080

### 設定（`src/main/resources/application.properties`）

| 設定 | 預設 | 說明 |
| --- | --- | --- |
| `tavily.maxResults` | 15 | 每次向 Tavily 取回的結果數（上限 20） |
| `compass.augmentQuery` | true | 是否做第 ② 步「加上隱藏關鍵詞」的搜尋 |
| `compass.japanOnly` | true | 是否在 Compass JP 排名中隱藏 Tier 4 |

---

## 5. 專案結構（對應提案的 Class Diagram）

程式碼位於 `2026DS_Group10-compass/Boogle/src/main/java/com/example/boogle/`。

| 提案中的類別 | 實作位置 | 說明 |
| --- | --- | --- |
| UI / Mediator / ViewController | `static/`（index.html、script.js、style.css、inputcheck.js）＋ `controller/SearchController` | 提案原為 Swing，改為網頁；前端負責畫面與輸入防呆，Controller 接收請求、過濾 Tier 4 並回傳 JSON |
| Facade | `command/Facade` | Facade Pattern：依 signal 找到對應的 Command 並執行 |
| AbstractCommand / SearchKeywordCommand | `command/` | Command Pattern：串起雙重搜尋 → 合併 → Tree → 排名 |
| SearchAgent / External Search API | `service/SearchAgent` | 呼叫 Tavily，加上隱藏關鍵詞，把結果轉成 Node |
| HTMLHandler | `service/HtmlHandler` | 清理網頁文字、略過訂閱檔、擷取連結 |
| Node / Tree / Keyword / Tier | `model/` | 資料結構：Node 為樹節點，Tree 以 DFS 走訪 |
| Ranker | `ranking/Ranker` | 計分、分 Tier、排序 |
| 固定背景關鍵字（隱藏關鍵詞） | `ranking/KeywordDictionary` | 詞表與權重；要調整排名結果主要改這個檔案 |

---

## 6. 測試

在 `2026DS_Group10-compass/Boogle/` 執行 `./mvnw test`。

`RankerTest` 以提案中的混淆案例驗證排序：

- 日本自然景點的網頁會排在 Tier 1
- 其他國家、相機等混淆案例會被分到 Tier 4
- 名次依序編號
- 使用者自己搜尋的詞不會被扣分
